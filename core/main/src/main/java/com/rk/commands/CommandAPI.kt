package com.rk.commands

import android.app.Activity
import com.rk.activities.main.MainActivity
import com.rk.activities.main.MainViewModel
import com.rk.drawer.DrawerViewModel
import com.rk.editor.Editor
import com.rk.extension.ExtensionCrashHandler
import com.rk.extension.runExtensionCatching
import com.rk.file.FileObject
import com.rk.file.FileSnapshot
import com.rk.icons.Icon
import com.rk.lsp.LspConnector
import com.rk.tabs.editor.EditorTab
import java.util.UUID

data class CommandContext(
    private val mainViewModelProvider: () -> MainViewModel,
    private val drawerViewModelProvider: () -> DrawerViewModel,
) {
    val mainViewModel: MainViewModel
        get() = mainViewModelProvider()

    val drawerViewModel: DrawerViewModel
        get() = drawerViewModelProvider()
}

open class ActionContext(open val currentActivity: Activity)

open class EditorActionContext(
    override val currentActivity: Activity,
    open val editorTab: EditorTab,
    open val editor: Editor,
) : ActionContext(currentActivity)

open class EditorNonActionContext(open val editorTab: EditorTab)

data class EditorFileActionContext(
    override val currentActivity: Activity,
    override val editorTab: EditorTab,
    override val editor: Editor,
    val file: FileObject,
    val fileSnapshot: FileSnapshot? = null,
) :
    EditorActionContext(
        currentActivity,
        editorTab,
        editor,
    )

data class EditorFileNonActionContext(
    override val editorTab: EditorTab,
    val file: FileObject,
    val fileSnapshot: FileSnapshot? = null,
) : EditorNonActionContext(editorTab)

data class LspActionContext(
    override val currentActivity: Activity,
    override val editorTab: EditorTab,
    override val editor: Editor,
    val lspConnector: LspConnector,
) :
    EditorActionContext(
        currentActivity,
        editorTab,
        editor,
    )

data class LspNonActionContext(
    override val editorTab: EditorTab,
    val lspConnector: LspConnector,
) : EditorNonActionContext(editorTab)

abstract class Command {
    protected val commandContext =
        CommandContext(
            mainViewModelProvider = { MainActivity.instance!!.viewModel },
            drawerViewModelProvider = { MainActivity.instance!!.drawerViewModel },
        )
    abstract val id: String
    open val prefix: String? = null

    abstract fun getLabel(): String

    abstract fun getIcon(): Icon

    abstract fun execute(context: ActionContext)

    open fun isEnabled(): Boolean = true

    open fun isSupported(): Boolean = true

    open val preferText: Boolean = false

    open val childCommands: List<Command> = emptyList()

    open fun getChildSearchPlaceholder(): String? = null

    open val sectionId: Int = 0
    open val defaultKeybinds: KeyCombination? = null

    open val repeatOnHold: Boolean = false

    open fun onLongClick(context: ActionContext): Boolean = false

    /** Executes this command's action, or opens a submenu if [childCommands] are present. */
    fun perform(context: ActionContext) {
        runExtensionCatching(
            target = this,
            onError = {},
        ) {
            if (childCommands.isNotEmpty()) {
                commandContext.mainViewModel.showCommandPaletteWithChildren(
                    getChildSearchPlaceholder(),
                    childCommands,
                )
            } else {
                execute(context)
            }
        }
    }

    fun copy(
        id: String = this.id,
        prefix: String? = this.prefix,
        label: () -> String = { this.getLabel() },
        execute: (ActionContext) -> Unit = { ctx -> this.execute(ctx) },
        isEnabled: () -> Boolean = { this.isEnabled() },
        isSupported: () -> Boolean = { this.isSupported() },
        icon: () -> Icon = { this.getIcon() },
        preferText: Boolean = this.preferText,
        childCommands: List<Command> = this.childCommands,
        childSearchPlaceholder: () -> String? = { this.getChildSearchPlaceholder() },
        sectionId: Int = this.sectionId,
        defaultKeybinds: KeyCombination? = this.defaultKeybinds,
        repeatOnHold: Boolean = this.repeatOnHold,
        onLongClick: (ActionContext) -> Boolean = { ctx -> this.onLongClick(ctx) },
    ): Command {
        val command =
            object : Command() {
                override val id: String = id

                override val prefix: String? = prefix

                override fun getLabel(): String = label()

                override fun execute(context: ActionContext) = execute(context)

                override fun isEnabled(): Boolean = isEnabled()

                override fun isSupported(): Boolean = isSupported()

                override fun getIcon(): Icon = icon()

                override val preferText: Boolean = preferText

                override val childCommands: List<Command> = childCommands

                override fun getChildSearchPlaceholder(): String? = childSearchPlaceholder()

                override val sectionId: Int = sectionId

                override val defaultKeybinds: KeyCombination? = defaultKeybinds

                override val repeatOnHold: Boolean = repeatOnHold

                override fun onLongClick(context: ActionContext): Boolean = onLongClick(context)
            }
        ExtensionCrashHandler.associate(command, ExtensionCrashHandler.resolveOwner(this))
        return command
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Command
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

/** Safely reads [Command.id], reporting extension failures instead of crashing the app. */
fun Command.safeId(): String = runExtensionCatching(target = this, onError = { UUID.randomUUID().toString() }) { id }

/** Safely calls [Command.getLabel], reporting extension failures instead of crashing the app. */
fun Command.safeGetLabel(): String = runExtensionCatching(target = this, onError = { "" }) { getLabel() }

/** Safely calls [Command.getIcon], reporting extension failures instead of crashing the app. */
fun Command.safeGetIcon(): Icon = runExtensionCatching(target = this, onError = { Icon.TextIcon("?") }) { getIcon() }

/** Safely calls [Command.isEnabled], reporting extension failures instead of crashing the app. */
fun Command.safeIsEnabled(): Boolean = runExtensionCatching(target = this, onError = { false }) { isEnabled() }

/** Safely calls [Command.isSupported], reporting extension failures instead of crashing the app. */
fun Command.safeIsSupported(): Boolean = runExtensionCatching(target = this, onError = { false }) { isSupported() }

/** Safely reads [Command.childCommands], reporting extension failures instead of crashing the app. */
fun Command.safeChildCommands(): List<Command> =
    runExtensionCatching(target = this, onError = { emptyList() }) { childCommands }

/** Safely calls [Command.getChildSearchPlaceholder], reporting extension failures instead of crashing the app. */
fun Command.safeGetChildSearchPlaceholder(): String? =
    runExtensionCatching(target = this, onError = { null }) { getChildSearchPlaceholder() }

/** Safely calls [Command.onLongClick], reporting extension failures instead of crashing the app. */
fun Command.safeOnLongClick(context: ActionContext): Boolean =
    runExtensionCatching(target = this, onError = { false }) { onLongClick(context) }

/** Safely invokes [Command.execute], reporting extension failures instead of crashing the app. */
fun Command.safeExecute(context: ActionContext) {
    runExtensionCatching(target = this, onError = {}) { execute(context) }
}

interface ToggleableCommand {
    fun isOn(): Boolean
}

/** Safely calls a toggleable command's state getter, reporting extension failures instead of crashing the app. */
fun ToggleableCommand.safeIsOn(): Boolean = runExtensionCatching(target = this, onError = { false }) { isOn() }

abstract class GlobalCommand : Command()

abstract class EditorCommand : Command() {
    final override fun execute(context: ActionContext) {
        val currentTab = commandContext.mainViewModel.currentVisibleTab
        val editor = (currentTab as? EditorTab)?.editorState?.editor?.get() ?: return
        execute(EditorActionContext(context.currentActivity, currentTab, editor))
    }

    abstract fun execute(context: EditorActionContext)

    final override fun onLongClick(context: ActionContext): Boolean {
        val currentTab = commandContext.mainViewModel.currentVisibleTab
        val editor = (currentTab as? EditorTab)?.editorState?.editor?.get() ?: return false
        return onLongClick(EditorActionContext(context.currentActivity, currentTab, editor))
    }

    open fun onLongClick(context: EditorActionContext): Boolean = false

    final override fun isSupported(): Boolean {
        val currentTab = commandContext.mainViewModel.currentVisibleTab
        if (currentTab !is EditorTab) return false
        return isSupported(EditorNonActionContext(currentTab))
    }

    final override fun isEnabled(): Boolean {
        val currentTab = commandContext.mainViewModel.currentVisibleTab
        if (currentTab !is EditorTab) return false
        return isEnabled(EditorNonActionContext(currentTab))
    }

    open fun isSupported(context: EditorNonActionContext): Boolean = true

    open fun isEnabled(context: EditorNonActionContext): Boolean = true
}

abstract class EditorFileCommand : EditorCommand() {
    final override fun execute(context: EditorActionContext) {
        val currentTab = context.editorTab
        val editor = context.editor
        val file = currentTab.file ?: return
        val snapshot = currentTab.fileSnapshot
        execute(EditorFileActionContext(context.currentActivity, currentTab, editor, file, snapshot))
    }

    abstract fun execute(context: EditorFileActionContext)

    final override fun onLongClick(context: EditorActionContext): Boolean {
        val currentTab = context.editorTab
        val editor = context.editor
        val file = currentTab.file ?: return false
        val snapshot = currentTab.fileSnapshot
        return onLongClick(EditorFileActionContext(context.currentActivity, currentTab, editor, file, snapshot))
    }

    open fun onLongClick(context: EditorFileActionContext): Boolean = false

    final override fun isSupported(context: EditorNonActionContext): Boolean {
        val currentTab = context.editorTab
        val file = currentTab.file ?: return false
        val snapshot = currentTab.fileSnapshot
        return isSupported(EditorFileNonActionContext(currentTab, file, snapshot))
    }

    final override fun isEnabled(context: EditorNonActionContext): Boolean {
        val currentTab = context.editorTab
        val file = currentTab.file ?: return false
        val snapshot = currentTab.fileSnapshot
        return isEnabled(EditorFileNonActionContext(currentTab, file, snapshot))
    }

    open fun isSupported(context: EditorFileNonActionContext): Boolean = true

    open fun isEnabled(context: EditorFileNonActionContext): Boolean = true
}

abstract class LspCommand : EditorCommand() {
    final override fun execute(context: EditorActionContext) {
        val currentTab = context.editorTab
        val editor = context.editor
        val baseLspConnector = currentTab.lspConnector ?: return
        execute(LspActionContext(context.currentActivity, currentTab, editor, baseLspConnector))
    }

    abstract fun execute(context: LspActionContext)

    final override fun onLongClick(context: EditorActionContext): Boolean {
        val currentTab = context.editorTab
        val editor = context.editor
        val baseLspConnector = currentTab.lspConnector ?: return false
        return onLongClick(LspActionContext(context.currentActivity, currentTab, editor, baseLspConnector))
    }

    open fun onLongClick(context: LspActionContext): Boolean = false

    final override fun isSupported(context: EditorNonActionContext): Boolean {
        val currentTab = context.editorTab
        val baseLspConnector = currentTab.lspConnector ?: return false
        return isSupported(LspNonActionContext(currentTab, baseLspConnector))
    }

    final override fun isEnabled(context: EditorNonActionContext): Boolean {
        val currentTab = context.editorTab
        val baseLspConnector = currentTab.lspConnector ?: return false
        return isEnabled(LspNonActionContext(currentTab, baseLspConnector))
    }

    open fun isSupported(context: LspNonActionContext): Boolean = true

    open fun isEnabled(context: LspNonActionContext): Boolean = true
}
