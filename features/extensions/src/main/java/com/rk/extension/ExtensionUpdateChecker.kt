package com.rk.extension

import android.content.Context
import android.content.Intent
import androidx.compose.material3.SnackbarDuration
import com.rk.activities.main.MainActivity
import com.rk.activities.settings.SettingsActivity
import com.rk.activities.settings.SettingsRoutes
import com.rk.activities.settings.StoreCategories
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.Settings
import com.rk.utils.showSnackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Notifies the user when installed extensions have updates available in the store. */
object ExtensionUpdateChecker {
    suspend fun notifyAvailableUpdates(context: Context) {
        if (!Settings.check_for_extension_update) return

        val outdatedExtensions =
            extensionManager.getSyncedExtensions().filterIsInstance<UpdatableExtension>().filter { it.hasUpdate() }

        if (outdatedExtensions.isEmpty()) return

        withContext(Dispatchers.Main) {
            showSnackbar(
                message = strings.extensions_update_available.getString(),
                actionLabel = strings.view.getString(),
                withDismissAction = true,
                duration = SnackbarDuration.Long,
                onAction = { openStore(context) },
            )
        }
    }

    private fun openStore(context: Context) {
        val activity = MainActivity.instance
        val launchContext = activity ?: context
        val intent =
            Intent(launchContext, SettingsActivity::class.java).apply {
                putExtra(
                    "route",
                    "${SettingsRoutes.Store.route}?category=${StoreCategories.EXTENSIONS}",
                )
                if (activity == null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        launchContext.startActivity(intent)
    }
}
