package com.rk

import android.content.Context
import androidx.compose.material3.SnackbarDuration
import com.rk.components.GlobalDialogs
import com.rk.components.UpdateData
import com.rk.resources.getFilledString
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.Settings
import com.rk.utils.logError
import com.rk.utils.logWarn
import com.rk.utils.okHttpClient
import com.rk.utils.showSnackbar
import com.rk.xededitor.BuildConfig
import io.github.z4kn4fein.semver.Version
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

object UpdateChecker {
    suspend fun notifyAvailableUpdate(context: Context) {
        withContext(Dispatchers.IO) {
            if (!Settings.check_for_update) {
                return@withContext
            }

            // Update checking is disabled for debug flavor because debug version has different package ID
            if (BuildConfig.DEBUG) {
                return@withContext
            }

            val lastUpdate = Settings.last_update_check_timestamp
            val timeDifferenceInMillis = System.currentTimeMillis() - lastUpdate

            val dayInMillis = 24 * 60 * 60 * 1000
            val hasDayPassed = timeDifferenceInMillis >= dayInMillis

            if (!hasDayPassed) {
                return@withContext
            }

            try {
                val url = "https://api.github.com/repos/Xed-Editor/Xed-Editor/releases/latest"
                val client = okHttpClient

                val request = Request.Builder().url(url).build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        logWarn("Could not check for updates: Code ${response.code}")
                        return@withContext
                    }

                    val jsonResponse = response.body.string()
                    parseJson(context, jsonResponse)
                }

                Settings.last_update_check_timestamp = System.currentTimeMillis()
            } catch (e: Exception) {
                logError(e)
            }
        }
    }

    private suspend inline fun parseJson(context: Context, jsonString: String) {
        val json = JSONObject(jsonString)
        val latestVersion = json.optString("tag_name")
        val releaseName = json.optString("name")
        val releaseNotes = json.optString("body").ifBlank { null }
        val releaseUrl = json.optString("html_url")

        if (latestVersion.isBlank() || releaseUrl.isBlank()) return

        val pm = context.packageManager
        val packageInfo = pm.getPackageInfo(context.packageName, 0)
        val currentVersion = packageInfo.versionName ?: return

        val parsedCurrentVersion = Version.parse(currentVersion, strict = false)
        val parsedLatestVersion = Version.parse(latestVersion, strict = false)

        if (parsedCurrentVersion <= parsedLatestVersion) {
            showUpdatePrompt(latestVersion, releaseNotes, releaseUrl, releaseName)
        }
    }

    private suspend fun showUpdatePrompt(
        latestVersion: String,
        releaseNotes: String?,
        releaseUrl: String,
        releaseName: String,
    ) {
        withContext(Dispatchers.Main) {
            showSnackbar(
                message = strings.update_version_msg.getFilledString(latestVersion),
                actionLabel = strings.view.getString(),
                withDismissAction = true,
                duration = SnackbarDuration.Long,
                onAction = { showUpdateDialog(latestVersion, releaseNotes, releaseUrl, releaseName) },
            )
        }
    }

    private fun showUpdateDialog(
        latestVersion: String,
        releaseNotes: String?,
        releaseUrl: String,
        releaseName: String,
    ) {
        val updateData =
            UpdateData(
                latestVersion,
                releaseNotes,
                releaseUrl,
                releaseName,
            )
        GlobalDialogs.updateDialog.value = updateData
    }
}
