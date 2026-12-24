package com.rk.extension.manager

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.rk.DefaultScope
import com.rk.extension.ExtensionAPI
import com.rk.extension.extensionManager
import com.rk.extension.runExtensionCatching
import com.rk.extension.toCrashInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

object ExtensionAPIManager : Application.ActivityLifecycleCallbacks, CoroutineScope by DefaultScope {

    private fun runForAll(block: ExtensionAPI.() -> Unit) {
        val loaded = extensionManager.loadedExtensions.value.entries.toList()
        for ((extension, loadedExtension) in loaded) {
            val api = loadedExtension?.api ?: continue
            runExtensionCatching(owner = extension.toCrashInfo(), onError = {}) { api.block() }
        }
    }

    private fun runForAllAsync(block: ExtensionAPI.() -> Unit) {
        launch { runForAll(block) }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        runForAllAsync { onActivityCreated(activity, savedInstanceState) }
    }

    override fun onActivityStarted(activity: Activity) {
        runForAllAsync { onActivityStarted(activity) }
    }

    override fun onActivityResumed(activity: Activity) {
        runForAllAsync { onActivityResumed(activity) }
    }

    override fun onActivityPaused(activity: Activity) {
        runForAllAsync { onActivityPaused(activity) }
    }

    override fun onActivityStopped(activity: Activity) {
        runForAllAsync { onActivityStopped(activity) }
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {
        runForAllAsync { onActivitySaveInstanceState(activity, outState) }
    }

    override fun onActivityDestroyed(activity: Activity) {
        runForAllAsync { onActivityDestroyed(activity) }
    }
}
