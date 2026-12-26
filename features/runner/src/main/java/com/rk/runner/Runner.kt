package com.rk.runner

import android.app.Activity
import android.content.Context
import com.rk.extension.runExtensionCatching
import com.rk.extension.runExtensionCatchingSuspend
import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.icons.Icon
import com.rk.settings.Preference

abstract class Runner {
    abstract val id: String
    abstract val label: String
    open val description: String? = null

    open val hasSettings: Boolean = false

    open fun launchSettings(context: Context) {}

    abstract fun getIcon(context: Context): Icon?

    open suspend fun isRunning(): Boolean = false

    open suspend fun stop() {}

    fun isEnabled(): Boolean {
        return Preference.getBoolean("runner_$id", true)
    }

    fun setEnabled(enabled: Boolean) {
        Preference.setBoolean("runner_$id", enabled)
    }
}

abstract class FileRunner : Runner() {
    abstract fun matcher(fileEntry: FileEntry): Boolean

    abstract suspend fun run(activity: Activity, fileObject: FileObject)
}

abstract class ProjectRunner : Runner() {
    abstract fun matcher(projectEntry: FileEntry): Boolean

    abstract suspend fun run(activity: Activity, projectRoot: FileObject)
}

/** Safely reads [Runner.label], reporting extension failures instead of crashing the app. */
fun Runner.safeLabel(): String = runExtensionCatching(target = this, onError = { "?" }) { label }

/** Safely reads [Runner.description], reporting extension failures instead of crashing the app. */
fun Runner.safeDescription(): String? = runExtensionCatching(target = this, onError = { null }) { description }

/** Safely reads [Runner.hasSettings], reporting extension failures instead of crashing the app. */
fun Runner.safeHasSettings(): Boolean = runExtensionCatching(target = this, onError = { false }) { hasSettings }

/** Safely reads whether this runner is enabled, reporting extension failures instead of crashing the app. */
fun Runner.safeIsEnabled(): Boolean = runExtensionCatching(target = this, onError = { false }) { isEnabled() }

/** Safely calls [Runner.getIcon], reporting extension failures instead of crashing the app. */
fun Runner.safeGetIcon(context: Context): Icon? =
    runExtensionCatching(target = this, onError = { null }) { getIcon(context) }

/** Safely calls [Runner.launchSettings], reporting extension failures instead of crashing the app. */
fun Runner.safeLaunchSettings(context: Context) {
    runExtensionCatching(target = this, onError = {}) { launchSettings(context) }
}

/** Safely calls [FileRunner.matcher], reporting extension failures instead of crashing the app. */
fun FileRunner.safeMatcher(fileEntry: FileEntry): Boolean =
    runExtensionCatching(target = this, onError = { false }) { matcher(fileEntry) }

/** Safely calls [ProjectRunner.matcher], reporting extension failures instead of crashing the app. */
fun ProjectRunner.safeMatcher(projectEntry: FileEntry): Boolean =
    runExtensionCatching(target = this, onError = { false }) { matcher(projectEntry) }

/** Safely invokes [FileRunner.run], reporting extension failures instead of crashing the app. */
suspend fun FileRunner.safeRun(activity: Activity, fileObject: FileObject): Boolean =
    runExtensionCatchingSuspend(target = this, onError = { false }) {
        run(activity, fileObject)
        true
    }

/** Safely invokes [ProjectRunner.run], reporting extension failures instead of crashing the app. */
suspend fun ProjectRunner.safeRun(activity: Activity, projectRoot: FileObject): Boolean =
    runExtensionCatchingSuspend(target = this, onError = { false }) {
        run(activity, projectRoot)
        true
    }
