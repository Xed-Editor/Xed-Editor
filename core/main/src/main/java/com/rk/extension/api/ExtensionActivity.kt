package com.rk.extension.api

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.rk.extension.runExtensionCatching

class ExtensionActivity : ComponentActivity() {
    private var screen: ExtensionScreen? = null

    private inline fun withScreen(crossinline block: ExtensionScreen.() -> Unit) {
        val screen = screen ?: return
        runExtensionCatching(target = screen, onError = {}) { screen.block() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val id = intent.getStringExtra(EXTRA_SCREEN_ID)
        val screen = id?.let { ExtensionActivityRegistry.getScreen(it) }
        this.screen = screen

        if (screen == null) {
            finish()
            return
        }

        screen.host = this
        withScreen { onCreate(savedInstanceState) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        this.intent = intent
        withScreen { onNewIntent(intent) }
    }

    override fun onStart() {
        super.onStart()
        withScreen { onStart() }
    }

    override fun onResume() {
        super.onResume()
        withScreen { onResume() }
    }

    override fun onPause() {
        withScreen { onPause() }
        super.onPause()
    }

    override fun onStop() {
        withScreen { onStop() }
        super.onStop()
    }

    override fun onRestart() {
        super.onRestart()
        withScreen { onRestart() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        withScreen { onSaveInstanceState(outState) }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        withScreen { onRestoreInstanceState(savedInstanceState) }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        withScreen { onConfigurationChanged(newConfig) }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        withScreen { onLowMemory() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        withScreen { onTrimMemory(level) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        withScreen { onWindowFocusChanged(hasFocus) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        withScreen { onUserLeaveHint() }
    }

    override fun onDestroy() {
        withScreen { onDestroy() }
        intent.getStringExtra(EXTRA_SCREEN_ID)?.let(ExtensionActivityRegistry::unregister)
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_SCREEN_ID = "extension_screen_id"

        fun start(context: Context, screen: ExtensionScreen) {
            val id = ExtensionActivityRegistry.register(screen)
            val intent = Intent(context, ExtensionActivity::class.java).putExtra(EXTRA_SCREEN_ID, id)
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
