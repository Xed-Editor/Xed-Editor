package com.rk.settings.debugOptions

import com.rk.DefaultScope
import com.rk.events.AppEvent
import com.rk.events.Events
import com.rk.resources.strings
import com.rk.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
enum class LogLevel(val labelRes: Int, val value: Int) {
    ERROR(strings.error, 1),
    WARN(strings.warning, 2),
    INFO(strings.info, 3),
    DEBUG(strings.debug, 5),
}

@Serializable
data class LogEntry(
    val level: LogLevel,
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    val tag: String? = null,
)

object LogCollector {
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    fun reportDebug(message: String, tag: String? = null) {
        appendEntry(
            LogEntry(
                level = LogLevel.DEBUG,
                message = buildMessage(message, tag),
                tag = tag,
            ),
            tag = tag,
        )
    }

    fun reportInfo(message: String, tag: String? = null) {
        appendEntry(
            LogEntry(
                LogLevel.INFO,
                buildMessage(message, tag),
                tag = tag,
            ),
            tag,
        )
    }

    fun reportWarn(message: String, tag: String? = null) {
        appendEntry(
            LogEntry(
                LogLevel.WARN,
                buildMessage(message, tag),
                tag = tag,
            ),
            tag,
        )
    }

    fun reportError(message: String, tag: String? = null) {
        appendEntry(
            LogEntry(
                LogLevel.ERROR,
                buildMessage(message, tag),
                tag = tag,
            ),
            tag,
        )
    }

    private fun buildMessage(message: String, tag: String? = null): String {
        return tag?.let { "[${tag}] $message" } ?: message
    }

    private fun appendEntry(logEntry: LogEntry, tag: String? = null) {
        _logs.update { (it + logEntry).takeLast(Settings.app_log_limit) }
        DefaultScope.launch { Events.publish(AppEvent.LogEntryWritten(logEntry, tag)) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}
