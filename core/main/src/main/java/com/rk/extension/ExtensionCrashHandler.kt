package com.rk.extension

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.rk.activities.settings.SettingsActivity
import com.rk.activities.settings.SettingsRoutes
import com.rk.crashhandler.CrashActivity
import com.rk.extension.api.RestrictedAPI
import com.rk.extension.api.logError
import com.rk.extension.model.ExtensionId
import com.rk.resources.getFilledString
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.utils.application
import com.rk.utils.showErrorSnackbar
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException

/** Metadata about the extension that owns a piece of code or a registered object. */
@RestrictedAPI
data class ExtensionCrashInfo(
    val id: ExtensionId,
    val name: String,
    val version: String,
    val author: String,
    val repository: String?,
)

/**
 * Implemented by the class loader used to load an extension's APK.
 *
 * This lets the app determine which extension an arbitrary object or class belongs to, even when an error (such as
 * [AbstractMethodError]) is thrown at the app's call site and the stack trace no longer contains an extension frame.
 */
interface ExtensionClassLoaderMarker {
    val extensionCrashInfo: ExtensionCrashInfo

    /** Checks whether this class loader has loaded the class with binary name [name]. */
    fun hasLoadedClass(name: String): Boolean = false
}

/**
 * Central place for attributing runtime failures to extensions and reporting them as extension crashes instead of
 * application crashes.
 *
 * Extension code is not trusted and may crash at any point (commands, runners, event listeners, lifecycle callbacks,
 * coroutines, ...). Whenever an extension-owned call fails, the error is routed here so the extension can be disabled
 * and an error message can be shown.
 */
object ExtensionCrashHandler {

    private val reportedCrashes = ConcurrentHashMap.newKeySet<String>()

    /** Active extension class loaders indexed by loader instance using weak keys. */
    private val classLoaders =
        Collections.synchronizedMap(WeakHashMap<ExtensionClassLoaderMarker, ExtensionCrashInfo>())

    /** Extension classes indexed by Class object using weak keys. */
    private val classOwners = Collections.synchronizedMap(WeakHashMap<Class<*>, ExtensionCrashInfo>())

    /** Explicitly associated objects (e.g. commands created via `Command.copy`). */
    private val objectOwners = Collections.synchronizedMap(WeakHashMap<Any, ExtensionCrashInfo>())

    /**
     * Invoked when an extension is detected as crashed. The extensions feature uses this to persist the disabled state
     * and dispose the extension.
     *
     * It serves as the bridge between the `feature/extension` and `core/main` module.
     */
    @Volatile var onExtensionCrash: ((ExtensionCrashInfo) -> Unit)? = null

    /** Records that [clazz] was loaded from [info]'s extension APK. */
    fun registerClass(clazz: Class<*>, info: ExtensionCrashInfo) {
        (clazz.classLoader as? ExtensionClassLoaderMarker)?.let { classLoaders[it] = info }
        classOwners[clazz] = info
    }

    /** Records that [loader] belongs to [info]'s extension APK. */
    fun registerClassLoader(loader: ExtensionClassLoaderMarker, info: ExtensionCrashInfo) {
        classLoaders[loader] = info
    }

    /** Unregisters all class loaders, classes and object owners for [extensionId]. */
    fun unregisterExtension(extensionId: String) {
        synchronized(classLoaders) { classLoaders.entries.removeIf { it.value.id == extensionId } }
        synchronized(classOwners) { classOwners.entries.removeIf { it.value.id == extensionId } }
        synchronized(objectOwners) { objectOwners.entries.removeIf { it.value.id == extensionId } }
    }

    /** Associates a registered object with [owner], or the extension currently creating [target] if omitted. */
    fun associate(target: Any, owner: ExtensionCrashInfo? = resolveOwner(target)) {
        if (owner != null) {
            objectOwners[target] = owner
        } else {
            objectOwners.remove(target)
        }
    }

    fun disassociate(target: Any) {
        objectOwners.remove(target)
    }

    /** Returns the extension that owns [target], if any. */
    private fun ownerOf(target: Any?): ExtensionCrashInfo? {
        if (target == null) return null

        val clazz = target as? Class<*> ?: target.javaClass
        val classLoader = clazz.classLoader
        if (classLoader is ExtensionClassLoaderMarker) {
            return classLoader.extensionCrashInfo
        }

        return objectOwners[target] ?: classOwners[clazz]
    }

    /** Returns the first extension owning a frame in [elements], if any. */
    private fun ownerFromStack(elements: Array<StackTraceElement>): ExtensionCrashInfo? {
        val loaders = synchronized(classLoaders) { classLoaders.toMap() }
        val owners = synchronized(classOwners) { classOwners.toMap() }

        return elements.firstNotNullOfOrNull { element ->
            loaders.entries
                .filter { (loader, _) -> loader.hasLoadedClass(element.className) }
                .map { it.value }
                .singleOrNull()
        }
            ?: elements.firstNotNullOfOrNull { element ->
                owners.entries.filter { (clazz, _) -> clazz.name == element.className }.map { it.value }.singleOrNull()
            }
    }

    /** Returns the extension currently executing on this thread, if any. */
    private fun currentOwner(): ExtensionCrashInfo? = ownerFromStack(Thread.currentThread().stackTrace)

    /**
     * Resolves the extension for [target], falling back to the current call stack. This matters for wrapper objects
     * created by the app on behalf of an extension (for example [com.rk.commands.Command.copy]).
     */
    fun resolveOwner(target: Any? = null): ExtensionCrashInfo? {
        return ownerOf(target) ?: currentOwner()
    }

    /** Finds the extension responsible for [error], checking exception classes, stack frames and causes. */
    fun findOwner(error: Throwable): ExtensionCrashInfo? {
        val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        var current: Throwable? = error
        while (current != null && seen.add(current)) {
            ownerOf(current)?.let {
                return it
            }
            ownerFromStack(current.stackTrace)?.let {
                return it
            }
            for (suppressed in current.suppressed) {
                findOwner(suppressed)?.let {
                    return it
                }
            }
            current = current.cause
        }
        return null
    }

    /** Reports [error] as an extension crash if it can be attributed to an extension. */
    @RestrictedAPI
    fun handleFatalCrash(context: Context, error: Throwable): Boolean {
        val owner = findOwner(error) ?: return false

        owner.id.logError(error, "Extension fatally crashed")
        onExtensionCrash?.invoke(owner)

        CrashActivity.start(
            context = context,
            extensionId = owner.id,
            extensionName = owner.name,
            extensionVersion = owner.version,
            extensionAuthor = owner.author,
            repository = owner.repository,
            error = error,
        )

        return true
    }

    /**
     * Reports [error] as a crash of [owner], disables the owning extension and shows an error snackbar that can open
     * the extension's detail screen.
     */
    @RestrictedAPI
    fun handleCrash(owner: ExtensionCrashInfo, error: Throwable) {
        if (!reportedCrashes.add(owner.id)) {
            // Subsequent errors produced while the extension is being torn down are still swallowed instead of
            // becoming application crashes.
            return
        }

        owner.id.logError(error, "Extension crashed")
        onExtensionCrash?.invoke(owner)

        showErrorSnackbar(
            message = strings.extension_crashed.getFilledString(owner.name),
            actionLabel = strings.view.getString(),
            withDismissAction = true,
            onAction = { openExtensionDetails(owner.id) },
        )
    }

    private fun openExtensionDetails(extensionId: String) {
        val context = ActivityProvider.currentActivity ?: application ?: return
        val intent =
            Intent(context, SettingsActivity::class.java).apply {
                putExtra("route", "${SettingsRoutes.ExtensionDetail.route}/$extensionId")
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        runCatching { context.startActivity(intent) }.onFailure { extensionId.logError(it, "Failed to open details") }
    }

    /** Clears the reported state so a re-enabled/reloaded extension can crash again and be reported. */
    fun clearCrashState(extensionId: String) {
        reportedCrashes.remove(extensionId)
    }
}

/**
 * Runs [block], attributing failures that originate from an extension to that extension.
 *
 * Non-extension failures are rethrown unchanged. When [target] is an extension-owned object (or [owner] is provided),
 * failures inside app code invoked on behalf of that extension are attributed correctly.
 */
fun <T> runExtensionCatching(
    target: Any? = null,
    owner: ExtensionCrashInfo? = null,
    onError: () -> T,
    block: () -> T,
): T {
    return try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        val resolved = owner ?: ExtensionCrashHandler.resolveOwner(target) ?: throw e
        ExtensionCrashHandler.handleCrash(resolved, e)
        onError()
    }
}

/** Suspending variant of [runExtensionCatching]. */
suspend fun <T> runExtensionCatchingSuspend(
    target: Any? = null,
    owner: ExtensionCrashInfo? = null,
    onError: () -> T,
    block: suspend () -> T,
): T {
    return try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        val resolved = owner ?: ExtensionCrashHandler.resolveOwner(target) ?: throw e
        ExtensionCrashHandler.handleCrash(resolved, e)
        onError()
    }
}
