package com.rk.settings.extension

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.DefaultScope
import com.rk.extension.extensionManager
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.debugOptions.LogCollector
import com.rk.settings.debugOptions.LogScreen
import com.rk.utils.toast
import kotlinx.coroutines.launch

/** Shows the protocol/log messages reported by a single extension and lets the user restart it. */
@Composable
fun ExtensionLogs(extensionId: String?) {
    val id = extensionId.orEmpty()
    val extension = remember(id) { extensionManager.getExtension(id) }

    val logs by LogCollector.logs.collectAsStateWithLifecycle()
    val extensionLogs = remember(logs, id) { logs.filter { it.tag == id } }
    val emptyLogsLabel = stringResource(strings.no_logs)
    val logText =
        remember(extensionLogs, emptyLogsLabel) {
            if (extensionLogs.isEmpty()) {
                emptyLogsLabel
            } else {
                extensionLogs.joinToString("\n") { "[${it.level.name.uppercase()}] ${it.message}" }
            }
        }
    val crashedExtensions by extensionManager.crashedExtensions.collectAsStateWithLifecycle()
    val isInstalled = extension != null && extensionManager.isInstalled(id)
    val isRestarting = extensionManager.isRestarting

    LogScreen(
        logText = logText,
        issueTitle = "Extension Logs: ${extension?.name ?: id}",
        copyLabel = "extension_logs",
    ) {
        val textColor =
            if (id in crashedExtensions) {
                MaterialTheme.colorScheme.error
            } else {
                LocalContentColor.current
            }
        TextButton(
            enabled = isInstalled && !isRestarting,
            onClick = {
                DefaultScope.launch {
                    val result = extensionManager.respawnExtension(id)
                    result.fold(
                        onSuccess = { toast(strings.extension_restarted) },
                        onFailure = { toast(it.message ?: strings.unknown_error.getString()) },
                    )
                }
            },
            colors = ButtonDefaults.textButtonColors().copy(contentColor = textColor),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(drawables.restart),
                    contentDescription = stringResource(strings.restart),
                )

                Spacer(Modifier.width(8.dp))

                Text(stringResource(strings.respawn_ext))
            }
        }
    }
}
