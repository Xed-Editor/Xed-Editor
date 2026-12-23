package com.rk.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.rk.app.AppFlavour
import com.rk.markdown.MarkdownText
import com.rk.resources.strings
import com.rk.utils.openInStore
import com.rk.utils.openUrl
import com.rk.utils.origin
import kotlinx.coroutines.launch

data class UpdateData(
    val latestVersion: String,
    val releaseNotes: String?,
    val releaseUrl: String,
    val releaseName: String,
)

private val fDroidOrigins =
    listOf(
        "org.fdroid.fdroid",
        "org.fdroid.basic",
        "com.looker.droidify",
        "com.machiav3lli.fdroid",
    )

@Composable
fun UpdateDialog(
    updateData: UpdateData,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        val origin = origin()
                        val packageId = context.packageName

                        val isPlayStore = AppFlavour.current.isPlayStore || origin == "com.android.vending"
                        val isFDroid = fDroidOrigins.contains(origin)

                        // Open in store if it was installed by FDroid/Google Play, otherwise open GitHub Releases page
                        if (isPlayStore || isFDroid) {
                            runCatching { openInStore(context, packageId) }
                                .onFailure { context.openUrl(updateData.releaseUrl) }
                        } else {
                            context.openUrl(updateData.releaseUrl)
                        }
                    }
                }
            ) {
                Text(stringResource(strings.update))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(strings.cancel)) } },
        title = { Text(updateData.releaseName) },
        text = {
            MarkdownText(
                updateData.releaseNotes ?: stringResource(strings.no_release_notes),
                scrollable = true,
                baseTextStyle = LocalTextStyle.current,
            )
        },
    )
}
