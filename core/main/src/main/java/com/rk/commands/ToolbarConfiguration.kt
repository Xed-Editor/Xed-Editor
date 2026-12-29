package com.rk.commands

import com.rk.extension.ExtensionCrashHandler
import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint
import com.rk.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object ToolbarConfiguration {
    const val DEFAULT_EDITOR_TOOLBAR_COMMANDS =
        "editor.undo|editor.redo|editor.save|editor.run|global.new_file|editor.editable|editor.search|editor.refresh|global.terminal|global.settings"

    val editorCommands: List<Command>
        get() = Settings.action_items.split("|").mapNotNull { CommandProvider.getForId(it) }

    @XedExtensionPoint
    fun addEditorToolbarCommand(commandId: String, index: Int? = null) {
        val items = Settings.action_items.split("|").toMutableList()

        if (commandId in items) {
            if (index == null) return

            items.remove(commandId)
            items.add(index.coerceIn(0, items.size), commandId)
            Settings.action_items = items.joinToString("|")
            return
        }

        if (index != null) {
            items.add(index.coerceIn(0, items.size), commandId)
        } else {
            items.add(commandId)
        }

        Settings.action_items = items.joinToString("|")
    }

    @XedExtensionPoint
    fun addEditorToolbarCommand(command: Command, index: Int? = null) {
        ExtensionCrashHandler.associate(command)
        addEditorToolbarCommand(command.safeId(), index)
    }

    @XedExtensionPoint
    fun removeEditorToolbarCommand(commandId: String) {
        val items = Settings.action_items.split("|").toMutableList()

        if (!items.remove(commandId)) {
            return
        }

        Settings.action_items = items.joinToString("|")
    }

    @XedExtensionPoint
    fun removeEditorToolbarCommand(command: Command) {
        removeEditorToolbarCommand(command.safeId())
    }

    private val editorCommandIdDisposer = Disposer<String> { removeEditorToolbarCommand(it) }
    private val editorCommandDisposer = Disposer<Command> { removeEditorToolbarCommand(it) }

    @XedExtensionPoint
    fun addEditorToolbarCommand(commandId: String, index: Int? = null, dm: DisposableManager) {
        addEditorToolbarCommand(commandId, index)
        dm.register(commandId, editorCommandIdDisposer)
    }

    @XedExtensionPoint
    fun addEditorToolbarCommand(command: Command, index: Int? = null, dm: DisposableManager) {
        addEditorToolbarCommand(command, index)
        dm.register(command, editorCommandDisposer)
    }

    @XedExtensionPoint
    fun removeEditorToolbarCommand(commandId: String, dm: DisposableManager) {
        removeEditorToolbarCommand(commandId)
        dm.unregister(commandId, editorCommandIdDisposer)
    }

    @XedExtensionPoint
    fun removeEditorToolbarCommand(command: Command, dm: DisposableManager) {
        removeEditorToolbarCommand(command)
        dm.unregister(command, editorCommandDisposer)
    }

    private val _globalCommands =
        MutableStateFlow<List<Command>>(
            listOf(
                CommandProvider.NewFileCommand,
                CommandProvider.SettingsCommand,
            )
        )

    val globalCommands: StateFlow<List<Command>> = _globalCommands.asStateFlow()

    @XedExtensionPoint
    fun addGlobalToolbarCommand(command: Command, index: Int? = null) {
        ExtensionCrashHandler.associate(command)
        _globalCommands.update { current ->
            val existingIndex = current.indexOf(command)

            val list =
                if (existingIndex != -1) {
                    current.toMutableList().apply { removeAt(existingIndex) }
                } else {
                    current.toMutableList()
                }

            val insertIndex =
                when {
                    index != null -> index.coerceIn(0, list.size)
                    existingIndex != -1 -> existingIndex.coerceIn(0, list.size)
                    else -> list.size
                }

            list.add(insertIndex, command)
            list
        }
    }

    @XedExtensionPoint
    fun addGlobalToolbarCommand(commandId: String, index: Int? = null) {
        val command = CommandProvider.getForId(commandId) ?: return
        addGlobalToolbarCommand(command, index)
    }

    @XedExtensionPoint
    fun removeGlobalToolbarCommand(command: Command) {
        _globalCommands.update { it - command }
        ExtensionCrashHandler.disassociate(command)
    }

    @XedExtensionPoint
    fun removeGlobalToolbarCommand(commandId: String) {
        val command = CommandProvider.getForId(commandId) ?: return
        removeGlobalToolbarCommand(command)
    }

    private val globalCommandDisposer = Disposer<Command> { removeGlobalToolbarCommand(it) }
    private val globalCommandIdDisposer = Disposer<String> { removeGlobalToolbarCommand(it) }

    @XedExtensionPoint
    fun addGlobalToolbarCommand(command: Command, index: Int? = null, dm: DisposableManager) {
        addGlobalToolbarCommand(command, index)
        dm.register(command, globalCommandDisposer)
    }

    @XedExtensionPoint
    fun addGlobalToolbarCommand(commandId: String, index: Int? = null, dm: DisposableManager) {
        val command = CommandProvider.getForId(commandId) ?: return
        addGlobalToolbarCommand(command, index)
        dm.register(commandId, globalCommandIdDisposer)
    }

    @XedExtensionPoint
    fun removeGlobalToolbarCommand(command: Command, dm: DisposableManager) {
        removeGlobalToolbarCommand(command)
        dm.unregister(command, globalCommandDisposer)
    }

    @XedExtensionPoint
    fun removeGlobalToolbarCommand(commandId: String, dm: DisposableManager) {
        removeGlobalToolbarCommand(commandId)
        dm.unregister(commandId, globalCommandIdDisposer)
    }
}
