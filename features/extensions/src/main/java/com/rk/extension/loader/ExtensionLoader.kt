package com.rk.extension.loader

import android.app.Activity
import android.app.Application
import androidx.core.content.pm.PackageInfoCompat
import com.rk.DefaultScope
import com.rk.events.Events
import com.rk.extension.Extension
import com.rk.extension.ExtensionAPI
import com.rk.extension.ExtensionContext
import com.rk.extension.ExtensionCrashHandler
import com.rk.extension.ExtensionEvent
import com.rk.extension.InstallResult
import com.rk.extension.LocalExtension
import com.rk.extension.api.logInfo
import com.rk.extension.api.logWarn
import com.rk.extension.extensionManager
import com.rk.extension.manager.ExtensionManager
import com.rk.extension.manager.LoadedExtension
import com.rk.extension.toCrashInfo
import com.rk.utils.application
import com.rk.utils.isMainThread
import java.io.File
import java.lang.reflect.InvocationTargetException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LoadScenario {
    INSTALL,
    UPDATE,
    NONE,
}

/**
 * Loads a locally installed extension.
 *
 * This function performs compatibility checks, instantiates the extension's main class, initializes the extension
 * lifecycle, and caches the result.
 *
 * @param application The main Android [Application] instance.
 * @param loadScenario The reason why the extension is being loaded. Determines whether installation or update lifecycle
 *   callbacks are invoked before the extension is marked as loaded.
 * @return A [Result] enclosing the loaded [com.rk.extension.ExtensionAPI] instance, or a failure exception.
 */
suspend fun LocalExtension.load(
    application: Application,
    loadScenario: LoadScenario,
): Result<ExtensionAPI> {
    id.logInfo("Loading extension (scenario $loadScenario)...")

    if (isMainThread()) {
        return Result.failure(
            IllegalStateException(
                "Attempted to load extension '${manifest.name}' on the main thread. Extension loading must be performed on a background thread."
            )
        )
    }

    return runCatching {
        verifyCompatibility(application)

        val classLoader = createClassLoader(application)
        val mainClass = loadMainClass(classLoader)

        val crashInfo = toCrashInfo()
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            ExtensionCrashHandler.handleCrash(crashInfo, throwable)
        }
        val scope =
            CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("Extension: $id") + exceptionHandler)
        val instance = instantiateAPI(mainClass, application, scope)

        if (loadScenario == LoadScenario.INSTALL) {
            instance.onInstalled()
            extensionManager.invalidateSize(this)
        } else if (loadScenario == LoadScenario.UPDATE) {
            instance.afterUpdate()
            extensionManager.invalidateSize(this)
        }

        if (manifest.debug) {
            // Mimic a double mount (like React Strict Mode) so extension developers notice components or listeners
            // that were not unregistered in onDispose: the first load registers them, onDispose should clean them up,
            // and the real load registers them again.
            id.logInfo("Debug extension: running initial load/dispose cycle before real load")
            instance.onExtensionLoaded()
            instance.onDispose()
        }

        instance.onExtensionLoaded()

        extensionManager.registerLoadedExtension(this, LoadedExtension(instance, scope))

        DefaultScope.launch { Events.publish(ExtensionEvent.Loaded(this@load)) }

        instance
    }
}

suspend fun LocalExtension.loadAfterInstall(result: InstallResult.Success, activity: Activity?): Result<ExtensionAPI> {
    extensionManager.setExtensionCrashed(this, false)
    val loadScenario = if (result.performedUpdate) LoadScenario.UPDATE else LoadScenario.INSTALL
    return load(activity?.application ?: application!!, loadScenario).onExtensionFailure(this)
}

suspend inline fun <T> Result<T>.onExtensionFailure(
    extension: Extension,
    crossinline action: (Throwable) -> Unit = {},
): Result<T> {
    return onFailure { throwable ->
        withContext(Dispatchers.Main) {
            action(throwable)
            ExtensionCrashHandler.handleCrash(extension.toCrashInfo(), throwable)
        }
    }
}

/**
 * Verifies if the extension is compatible with the running version of the editor. Throws an [IllegalStateException] if
 * the app version does not satisfy the extension's requirements.
 */
private fun LocalExtension.verifyCompatibility(application: Application) {
    val xedVersionCode =
        PackageInfoCompat.getLongVersionCode(application.packageManager.getPackageInfo(application.packageName, 0))

    val minAppVersion = manifest.minAppVersion
    if (minAppVersion != null && xedVersionCode < minAppVersion) {
        throw IllegalStateException(
            "Extension '${manifest.name}' (${manifest.version}) is not compatible with this version of Xed-Editor (min: $minAppVersion, current: $xedVersionCode)"
        )
    }
}

/**
 * Creates a class loader specifically configured for this extension's APK/package file. Uses a child-first delegation
 * strategy so extension-specific libraries take precedence.
 */
private fun LocalExtension.createClassLoader(application: Application): ClassLoader {
    return try {
        ExtensionClassLoader(extension = this, parent = application.classLoader)
    } catch (err: Exception) {
        throw IllegalStateException(
            "Failed to create ClassLoader for extension '${manifest.name}'. Details: ${err.message}",
            err,
        )
    }
}

/** Loads the main entry point class of the extension and asserts that it implements [ExtensionAPI]. */
private fun LocalExtension.loadMainClass(classLoader: ClassLoader): Class<*> {
    val mainClass =
        try {
            classLoader.loadClass(manifest.mainClass)
        } catch (err: Throwable) {
            throw err
        }

    if (!ExtensionAPI::class.java.isAssignableFrom(mainClass)) {
        throw IllegalStateException(
            "The main class '${manifest.mainClass}' of extension '${manifest.name}' does not implement the ExtensionAPI interface. Please ensure the main class correctly implements this interface."
        )
    }

    return mainClass
}

/**
 * Instantiates the extension's main [ExtensionAPI] class by calling its public constructor that accepts an
 * [com.rk.extension.ExtensionContext].
 */
private fun LocalExtension.instantiateAPI(
    mainClassInstance: Class<*>,
    application: Application,
    scope: CoroutineScope,
): ExtensionAPI {
    val extContext = ExtensionContext(extension = this, appContext = application, scope = scope)
    return try {
        val constructor = mainClassInstance.getDeclaredConstructor(ExtensionContext::class.java)
        (constructor.newInstance(extContext) as? ExtensionAPI)
            ?: throw IllegalStateException(
                "Failed to instantiate main class '${mainClassInstance.name}' for extension '${manifest.name}'. Ensure the class implements the ExtensionAPI interface and declares a public constructor accepting ExtensionContext."
            )
    } catch (err: Throwable) {
        // Unpack Java reflection wrapping to show the real root exception if available
        val realError = if (err is InvocationTargetException) err.cause ?: err else err
        throw realError
    }
}

/**
 * Scans all local extensions and loads any that are not disabled. If an extension fails to load, it is marked as
 * disabled and an error message is shown.
 */
suspend fun ExtensionManager.loadAllExtensions() =
    withContext(Dispatchers.IO) {
        for ((_, extension) in installedExtensions.value) {
            if (isExtensionCrashed(extension)) {
                continue
            }
            // The directory may have been removed outside the app (or a previous uninstall did not finish). Treat the
            // extension as no longer installed instead of failing to load and showing a crash screen.
            if (!File(extension.installPath).isDirectory) {
                extension.id.logWarn("Extension directory not found, removing stale entry: ${extension.installPath}")
                forgetExtension(extension.id)
                continue
            }
            launch(Dispatchers.IO) { extension.load(application!!, LoadScenario.NONE).onExtensionFailure(extension) }
        }
    }

/**
 * Unloads all currently active extensions.
 *
 * This function iterates through all loaded extensions, invokes their respective shutdown lifecycle callbacks, cancels
 * their associated coroutine scopes, and clears them from the [extensionManager].
 */
fun ExtensionManager.unloadAllExtensions() {
    loadedExtensions.value.entries.forEach { (extension, loaded) ->
        runCatching {
            loaded?.api?.onDispose()
            loaded?.scope?.cancel()
        }
        ExtensionCrashHandler.unregisterExtension(extension.id)
    }
    clearLoadedExtensions()
    cancel()
}
