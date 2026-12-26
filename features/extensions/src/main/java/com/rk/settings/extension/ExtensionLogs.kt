package com.rk.settings.extension

import android.content.Context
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.DefaultScope
import com.rk.extension.extensionManager
import com.rk.extension.manager.extensionDir
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.debugOptions.LogCollector
import com.rk.settings.debugOptions.LogEntry
import com.rk.settings.debugOptions.LogLevel
import com.rk.settings.debugOptions.LogLevelDropdown
import com.rk.settings.debugOptions.LogScreen
import com.rk.utils.toast
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

fun getCrashedExtensionLogsFile(context: Context, extensionId: String): File {
    val extensionDir = context.extensionDir.resolve(extensionId)
    return extensionDir.resolve("latest-crash.json")
}

suspend fun storeCrashedExtensionLogs(context: Context, extensionId: String) {
    val logs = LogCollector.logs.value.filter { it.tag == extensionId }
    withContext(Dispatchers.IO) {
        if (logs.isNotEmpty()) {
            runCatching {
                val file = getCrashedExtensionLogsFile(context, extensionId)
                val jsonStr = Json.encodeToString(logs)
                file.writeText(jsonStr)
            }
        }
    }
}

suspend fun clearCrashedExtensionLogs(context: Context, extensionId: String) =
    withContext(Dispatchers.IO) { runCatching { getCrashedExtensionLogsFile(context, extensionId).delete() } }

suspend fun getCrashedExtensionLogs(context: Context, extensionId: String) =
    withContext(Dispatchers.IO) {
        val file = getCrashedExtensionLogsFile(context, extensionId)
        runCatching {
                if (file.exists()) {
                    val jsonStr = file.readText()
                    Json.decodeFromString<List<LogEntry>>(jsonStr)
                } else null
            }
            .getOrDefault(null)
    }

/** Shows the protocol/log messages reported by a single extension and lets the user restart it. */
@Composable
fun ExtensionLogs(extensionId: String?) {
    val id = extensionId.orEmpty()
    val extension = remember(id) { extensionManager.getExtension(id) }

    val context = LocalContext.current

    var logLevel by remember { mutableStateOf(LogLevel.INFO) }
    val liveLogs by LogCollector.logs.collectAsStateWithLifecycle()

    val extensionLogs = remember(liveLogs, id) { liveLogs.filter { it.tag == id } }

    val persistedLogs by
        produceState<List<LogEntry>?>(initialValue = null, extensionLogs, id) {
            value =
                if (extensionLogs.isEmpty()) {
                    getCrashedExtensionLogs(context, id)
                } else null
        }

    val emptyLogsLabel = stringResource(strings.no_logs)
    val logText =
        remember(extensionLogs, persistedLogs, emptyLogsLabel, logLevel) {
            val usePersistedLogs = persistedLogs != null && extensionLogs.isEmpty()
            val usedLogs =
                if (usePersistedLogs) {
                    persistedLogs
                } else extensionLogs.ifEmpty { null }

            val formattedLogs =
                usedLogs
                    ?.filter { it.level.ordinal <= logLevel.ordinal }
                    ?.joinToString("\n") { "[${it.level.name.uppercase()}] ${it.message}" } ?: emptyLogsLabel

            if (usePersistedLogs) {
                "# --- ${strings.persisted_logs_header.getString()} ---\n" + formattedLogs
            } else formattedLogs
        }
    val crashedExtensions by extensionManager.crashedExtensions.collectAsStateWithLifecycle()
    val isInstalled = extension != null && extensionManager.isInstalled(id)

    val restartingExtensions by extensionManager.restartingExtensions.collectAsStateWithLifecycle()
    val isRestarting = restartingExtensions.contains(id)

    LogScreen(
        logText = logText,
        issueTitle = "Extension Error Report",
        copyLabel = "extension_logs",
        reportRepository = extension?.repository,
    ) {
        LogLevelDropdown(logLevel) { logLevel = it }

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
            modifier = Modifier.weight(1f),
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
