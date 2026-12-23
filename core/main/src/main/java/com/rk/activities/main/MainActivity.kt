package com.rk.activities.main

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rk.App.Companion.themeManager
import com.rk.UpdateChecker
import com.rk.account.AccountManager
import com.rk.activities.main.navigation.MainRouteRegistry
import com.rk.activities.main.navigation.MainRoutes
import com.rk.activities.main.session.DocumentStateDatabase
import com.rk.activities.main.session.SessionManager
import com.rk.activities.main.ui.DisclaimerScreen
import com.rk.activities.main.ui.MainContentHost
import com.rk.activities.main.ui.fileTreeViewModel
import com.rk.activities.settings.SettingsActivity
import com.rk.activities.settings.SettingsRoutes
import com.rk.commands.KeybindingsManager
import com.rk.drawer.DrawerPersistence
import com.rk.drawer.DrawerViewModel
import com.rk.extension.api.IntentHandleRegistry
import com.rk.file.FileManager
import com.rk.file.FilePermission
import com.rk.file.toFileObject
import com.rk.lsp.LspRegistry
import com.rk.resources.getFilledString
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.Settings
import com.rk.settings.debugOptions.LogcatService
import com.rk.settings.debugOptions.startThemeFlipperIfNotRunning
import com.rk.settings.support.handleSupport
import com.rk.tabs.editor.applyHighlightingAndConnectLSP
import com.rk.utils.LoadingPopup
import com.rk.utils.errorDialog
import com.rk.utils.toast
import java.lang.ref.WeakReference
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

var mainNavController = WeakReference<NavController?>(null)

class MainActivity : AppCompatActivity() {
    lateinit var viewModel: MainViewModel
        private set

    lateinit var drawerViewModel: DrawerViewModel
        private set

    val fileManager = FileManager(this)

    companion object {
        var isPaused = false
        private var activityRef = WeakReference<MainActivity?>(null)
        var instance: MainActivity?
            get() = activityRef.get()
            private set(value) {
                activityRef = WeakReference(value)
            }
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onPause() {
        isPaused = true
        GlobalScope.launch(Dispatchers.IO) {
            SessionManager.saveSession(viewModel.tabs, viewModel.currentTabIndex)
            DrawerPersistence.saveState(drawerViewModel)

            LspRegistry.updateConfiguration(this@MainActivity)
        }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        isPaused = false
        instance = this
        lifecycleScope.launch(Dispatchers.IO) {
            handleIntent(intent)
            fileTreeViewModel.get()?.refreshEverything()

            viewModel.editorTabs.forEach { tab -> runCatching { tab.refreshIfChangedOnDisk() } }

            val lspConfigChanges = LspRegistry.getConfigurationChanges(this@MainActivity)
            if (lspConfigChanges.isNotEmpty()) {
                val affectedExtensions = lspConfigChanges.flatMap { it.supportedExtensions }
                viewModel.editorTabs
                    .filterWithFileEntries { _, entry -> affectedExtensions.contains(entry.snapshot.extension) }
                    .forEach { it.applyHighlightingAndConnectLSP() }
            }

            delay(1000.milliseconds)
            handleSupport()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        val uri = intent.data
        if (uri != null && handleSignInRedirect(uri)) {
            lifecycleScope.launch(Dispatchers.IO) { completeSignIn(uri) }
        }
    }

    private fun handleSignInRedirect(uri: Uri): Boolean {
        if (!AccountManager.isSignInRedirect(uri)) return false
        intent = Intent()
        return true
    }

    private suspend fun completeSignIn(uri: Uri) {
        val loadingPopup = LoadingPopup(this)
        loadingPopup.setMessage(strings.connecting.getString(this))
        loadingPopup.show()
        AccountManager.completeSignIn(uri)
            .onSuccess { user ->
                toast(strings.account_signed_in_as.getFilledString(user.name?.takeIf { it.isNotBlank() } ?: user.email))
                runOnUiThread {
                    startActivity(
                        Intent(this, SettingsActivity::class.java).putExtra("route", SettingsRoutes.Account.route)
                    )
                }
            }
            .onFailure { errorDialog(it) }
        loadingPopup.hide()
    }

    suspend fun handleIntent(intent: Intent) {
        if (Intent.ACTION_VIEW == intent.action || Intent.ACTION_EDIT == intent.action) {
            if (intent.data == null) {
                errorDialog(msg = strings.invalid_intent.getFilledString(intent.toString()))
                return
            }

            val uri = intent.data!!

            if (handleSignInRedirect(uri)) {
                completeSignIn(uri)
                return
            }

            if (uri.toString().startsWith("content://telephony")) {
                toast(strings.unsupported_content)
                return
            }

            val file = uri.toFileObject(expectedIsFile = true)

            if (IntentHandleRegistry.handleIntent(file)) {
                setIntent(Intent())
                return
            }

            viewModel.awaitSessionRestoration()
            viewModel.editorManager.openFile(file, projectRoot = null, switchToTab = true)
            setIntent(Intent())
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handledEvent = KeybindingsManager.handleGlobalEvent(event, this)
        if (handledEvent) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        AppCompatDelegate.setDefaultNightMode(themeManager.calculateEffectiveNightMode())
        super.onCreate(savedInstanceState)
        instance = this

        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        drawerViewModel = ViewModelProvider(this)[DrawerViewModel::class.java]

        var startupComplete = false
        splash.setKeepOnScreenCondition { !themeManager.activeThemeReady || !startupComplete }

        lifecycleScope.launch {
            coroutineScope {
                launch(Dispatchers.IO) {
                    drawerViewModel.setLoading(true)
                    DrawerPersistence.restoreState(drawerViewModel)
                    drawerViewModel.setLoading(false)
                }
                launch { viewModel.awaitSessionRestoration() }
            }
            startupComplete = true
        }

        lifecycleScope.launch(Dispatchers.IO) {
            val db = DocumentStateDatabase.getDatabase(applicationContext)
            db.documentStateDao().deleteOldestRecords(1000)
        }

        lifecycleScope.launch(Dispatchers.IO) { UpdateChecker.notifyAvailableUpdate(applicationContext) }

        lifecycleScope.launch(Dispatchers.Default) {
            // Debug options
            startThemeFlipperIfNotRunning()
            if (Settings.enable_logcat) {
                LogcatService.start(this@MainActivity)
            }
        }

        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        setContent {
            val navController = rememberNavController()
            mainNavController = WeakReference(navController)
            val startDestination = remember {
                if (Settings.shown_disclaimer) {
                    MainRoutes.Main.route
                } else {
                    MainRoutes.Disclaimer.route
                }
            }
            NavHost(
                navController = navController,
                startDestination = startDestination,
            ) {
                composable(MainRoutes.Main.route) {
                    MainContentHost()
                    LaunchedEffect(Unit) { FilePermission.verifyStoragePermission(this@MainActivity) }
                }
                composable(MainRoutes.Disclaimer.route) { DisclaimerScreen(navController) { finishAffinity() } }

                MainRouteRegistry.routes.value.forEach { customRoute ->
                    composable(customRoute.route, arguments = customRoute.arguments) { backStackEntry ->
                        customRoute.content(navController, backStackEntry)
                    }
                }
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        FilePermission.onRequestPermissionsResult(requestCode, grantResults, lifecycleScope, this)
    }
}
