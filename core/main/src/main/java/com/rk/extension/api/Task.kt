package com.rk.extension.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.rk.activities.main.ui.TaskOutputState
import com.rk.extension.ExtensionCrashHandler
import com.rk.extension.runExtensionCatching
import com.rk.utils.AnsiTheme
import com.rk.utils.parseAnsiToAnnotatedString
import com.rk.utils.stripAnsi
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Interface for a task that can be shown in the floating output view. */
@XedExtensionPoint
abstract class Task {
    abstract val id: String
    abstract val label: String
    abstract val icon: @Composable () -> Unit
    abstract val isRunning: Boolean
    abstract val output: List<OutputLine>
    abstract val latestLine: String
    abstract val progress: Float? // null for indeterminate

    abstract fun stop()

    abstract fun dismiss()
}

/** Safely reads [Task.id], reporting extension failures instead of crashing the app. */
fun Task.safeId(): String = runExtensionCatching(target = this, onError = { UUID.randomUUID().toString() }) { id }

/** Safely reads [Task.label], reporting extension failures instead of crashing the app. */
fun Task.safeLabel(): String = runExtensionCatching(target = this, onError = { "" }) { label }

/** Safely reads [Task.isRunning], reporting extension failures instead of crashing the app. */
fun Task.safeIsRunning(): Boolean = runExtensionCatching(target = this, onError = { false }) { isRunning }

/** Safely reads [Task.output], reporting extension failures instead of crashing the app. */
fun Task.safeOutput(): List<OutputLine> = runExtensionCatching(target = this, onError = { emptyList() }) { output }

/** Safely reads [Task.latestLine], reporting extension failures instead of crashing the app. */
fun Task.safeLatestLine(): String = runExtensionCatching(target = this, onError = { "" }) { latestLine }

/** Safely reads [Task.progress], reporting extension failures instead of crashing the app. */
fun Task.safeProgress(): Float? = runExtensionCatching(target = this, onError = { null }) { progress }

/** Safely calls [Task.stop], reporting extension failures instead of crashing the app. */
fun Task.safeStop() {
    runExtensionCatching(target = this, onError = {}) { stop() }
}

/** Safely calls [Task.dismiss], reporting extension failures instead of crashing the app. */
fun Task.safeDismiss() {
    runExtensionCatching(target = this, onError = {}) { dismiss() }
}

interface OutputLine {
    fun toAnnotatedString(ansiTheme: AnsiTheme): AnnotatedString

    fun getUnformattedText(): String

    val columns: Int

    class Ansi(val raw: String) : OutputLine {
        override val columns by lazy { stripAnsi(raw).length }

        @Volatile private var cachedTheme: AnsiTheme? = null
        @Volatile private var cachedAnnotated: AnnotatedString? = null

        override fun toAnnotatedString(ansiTheme: AnsiTheme): AnnotatedString {
            if (cachedTheme === ansiTheme && cachedAnnotated != null) {
                return cachedAnnotated!!
            }
            val parsed = parseAnsiToAnnotatedString(raw, ansiTheme)
            cachedTheme = ansiTheme
            cachedAnnotated = parsed
            return parsed
        }

        override fun getUnformattedText(): String {
            return stripAnsi(raw)
        }

        override fun equals(other: Any?): Boolean = other is Ansi && other.raw == raw

        override fun hashCode(): Int = raw.hashCode()
    }

    class Plain(val text: String) : OutputLine {
        override val columns
            get() = text.length

        private val annotated by lazy { AnnotatedString(text) }

        override fun toAnnotatedString(ansiTheme: AnsiTheme): AnnotatedString = annotated

        override fun getUnformattedText() = text

        override fun equals(other: Any?): Boolean = other is Plain && other.text == text

        override fun hashCode(): Int = text.hashCode()
    }

    class Error(val text: String) : OutputLine {
        override val columns
            get() = text.length

        override fun toAnnotatedString(ansiTheme: AnsiTheme): AnnotatedString {
            return buildAnnotatedString { withStyle(style = SpanStyle(color = ansiTheme.palette[1])) { append(text) } }
        }

        override fun getUnformattedText() = text

        override fun equals(other: Any?): Boolean = other is Error && other.text == text

        override fun hashCode(): Int = text.hashCode()
    }

    class Warning(val text: String) : OutputLine {
        override val columns
            get() = text.length

        override fun toAnnotatedString(ansiTheme: AnsiTheme): AnnotatedString {
            return buildAnnotatedString { withStyle(style = SpanStyle(color = ansiTheme.palette[3])) { append(text) } }
        }

        override fun getUnformattedText() = text

        override fun equals(other: Any?): Boolean = other is Error && other.text == text

        override fun hashCode(): Int = text.hashCode()
    }

    class Styled(
        val text: String,
        val style: SpanStyle,
        val paragraphStyle: ParagraphStyle?,
    ) : OutputLine {
        override val columns
            get() = text.length

        private val annotated by lazy { AnnotatedString(text, spanStyle = style, paragraphStyle = paragraphStyle) }

        override fun toAnnotatedString(ansiTheme: AnsiTheme): AnnotatedString = annotated

        override fun getUnformattedText() = text

        override fun equals(other: Any?): Boolean =
            other is Styled && other.text == text && other.style == style && other.paragraphStyle == paragraphStyle

        override fun hashCode(): Int = 31 * text.hashCode() + style.hashCode()
    }
}

/** Base implementation of a Task. */
@XedExtensionPoint
open class BaseTask(
    override val id: String,
    override val label: String,
    override val icon: @Composable () -> Unit,
) : Task() {
    override var isRunning by mutableStateOf(true)
    override var output = mutableStateListOf<OutputLine>()
    override var latestLine by mutableStateOf("")
    override var progress by mutableStateOf<Float?>(null)

    override fun stop() {
        isRunning = false
    }

    /** Similar to [stop], but should be called when the task is finished. */
    fun finish() {
        isRunning = false
        latestLine = ""
    }

    override fun dismiss() {
        TaskRegistry.removeTask(this)
    }

    /** Appends a line of text to the output, parsing ANSI color escape sequences if enabled. */
    fun appendOutput(line: String, parseAnsi: Boolean = true) {
        if (parseAnsi) {
            appendOutput(OutputLine.Ansi(line))
        } else {
            appendOutput(OutputLine.Plain(line))
        }
    }

    /** Appends a line of text with a custom [SpanStyle] and [ParagraphStyle] to the output. */
    fun appendOutput(line: String, style: SpanStyle, paragraphStyle: ParagraphStyle? = null) {
        appendOutput(OutputLine.Styled(line, style, paragraphStyle))
    }

    /** Appends an [OutputLine] to the output. */
    fun appendOutput(outputLine: OutputLine) {
        if (output.size >= 5500) output.removeRange(0, 500)
        output.add(outputLine)
        latestLine = outputLine.getUnformattedText()
    }

    /** Appends an error line of text to the output. */
    fun appendErrorOutput(line: String) {
        appendOutput(OutputLine.Error(line))
    }

    /** Appends a warning line of text to the output. */
    fun appendWarningOutput(line: String) {
        appendOutput(OutputLine.Warning(line))
    }

    /** Clears output and latest line. */
    fun clearOutput() {
        output.clear()
        latestLine = ""
    }
}

/** Registry for tasks shown in the floating output view. */
@XedExtensionPoint
object TaskRegistry {
    private val _tasks = MutableStateFlow(listOf<Task>())
    val tasks: StateFlow<List<Task>>
        get() = _tasks.asStateFlow()

    fun addTask(task: Task) {
        val taskId = runExtensionCatching(target = task, onError = { null }) { task.id } ?: return
        ExtensionCrashHandler.associate(task)
        _tasks.update { tasks ->
            val existingTask = tasks.find { it.safeId() == taskId }

            if (existingTask?.safeIsRunning() == true) {
                return@update tasks
            }

            tasks.filterNot { it.safeId() == taskId } + task
        }
        TaskOutputState.updateActiveTask()
    }

    fun removeTask(task: Task) {
        _tasks.update { it - task }
        ExtensionCrashHandler.disassociate(task)
        TaskOutputState.updateActiveTask()
    }

    private val taskDisposer = Disposer<Task> { removeTask(it) }

    @XedExtensionPoint
    fun addTask(task: Task, dm: DisposableManager) {
        addTask(task)
        dm.register(task, taskDisposer)
    }

    @XedExtensionPoint
    fun removeTask(task: Task, dm: DisposableManager) {
        removeTask(task)
        dm.unregister(task, taskDisposer)
    }
}
