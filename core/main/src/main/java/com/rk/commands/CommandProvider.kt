package com.rk.commands

import com.rk.commands.editor.CopyCommand
import com.rk.commands.editor.CutCommand
import com.rk.commands.editor.DuplicateLineCommand
import com.rk.commands.editor.EmulateKeyCommand
import com.rk.commands.editor.JumpToLineCommand
import com.rk.commands.editor.LowerCaseCommand
import com.rk.commands.editor.PasteCommand
import com.rk.commands.editor.RedoCommand
import com.rk.commands.editor.RefreshCommand
import com.rk.commands.editor.ReplaceCommand
import com.rk.commands.editor.SaveAsCommand
import com.rk.commands.editor.SaveCommand
import com.rk.commands.editor.SearchCommand
import com.rk.commands.editor.SelectAllCommand
import com.rk.commands.editor.SelectWordCommand
import com.rk.commands.editor.ShareCommand
import com.rk.commands.editor.SortLinesAscendingCommand
import com.rk.commands.editor.SortLinesDescendingCommand
import com.rk.commands.editor.SyntaxHighlightingCommand
import com.rk.commands.editor.ToggleReadOnlyCommand
import com.rk.commands.editor.ToggleWordWrapCommand
import com.rk.commands.editor.UndoCommand
import com.rk.commands.editor.UpperCaseCommand
import com.rk.commands.global.BrowseProjectCommand
import com.rk.commands.global.CommandPaletteCommand
import com.rk.commands.global.DocumentationCommand
import com.rk.commands.global.NewFileCommand
import com.rk.commands.global.SaveAllCommand
import com.rk.commands.global.SearchCodeCommand
import com.rk.commands.global.SearchFileFolderCommand
import com.rk.commands.global.SettingsCommand
import com.rk.commands.lsp.FormatDocumentCommand
import com.rk.commands.lsp.FormatDocumentLspCommand
import com.rk.commands.lsp.FormatSelectionCommand
import com.rk.commands.lsp.GoToDefinitionCommand
import com.rk.commands.lsp.GoToReferencesCommand
import com.rk.commands.lsp.RenameSymbolCommand
import com.rk.extension.ExtensionCrashHandler
import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object CommandProvider {
    private val _commandList = MutableStateFlow<List<Command>>(emptyList())
    val commandList: StateFlow<List<Command>> = _commandList.asStateFlow()

    lateinit var DocumentationCommand: DocumentationCommand
    lateinit var BrowseProjectCommand: BrowseProjectCommand
    lateinit var SettingsCommand: SettingsCommand
    lateinit var NewFileCommand: NewFileCommand
    lateinit var CommandPaletteCommand: CommandPaletteCommand
    lateinit var SearchFileFolderCommand: SearchFileFolderCommand
    lateinit var SearchCodeCommand: SearchCodeCommand
    lateinit var CutCommand: CutCommand
    lateinit var CopyCommand: CopyCommand
    lateinit var PasteCommand: PasteCommand
    lateinit var SelectAllCommand: SelectAllCommand
    lateinit var SelectWordCommand: SelectWordCommand
    lateinit var DuplicateLineCommand: DuplicateLineCommand
    lateinit var LowerCaseCommand: LowerCaseCommand
    lateinit var UpperCaseCommand: UpperCaseCommand
    lateinit var SaveCommand: SaveCommand
    lateinit var SaveAsCommand: SaveAsCommand
    lateinit var SaveAllCommand: SaveAllCommand
    lateinit var UndoCommand: UndoCommand
    lateinit var RedoCommand: RedoCommand
    lateinit var ToggleReadOnlyCommand: ToggleReadOnlyCommand
    lateinit var SearchCommand: SearchCommand
    lateinit var ReplaceCommand: ReplaceCommand
    lateinit var RefreshCommand: RefreshCommand
    lateinit var SyntaxHighlightingCommand: SyntaxHighlightingCommand
    lateinit var ToggleWordWrapCommand: ToggleWordWrapCommand
    lateinit var JumpToLineCommand: JumpToLineCommand
    lateinit var SortLinesAscendingCommand: SortLinesAscendingCommand
    lateinit var SortLinesDescendingCommand: SortLinesDescendingCommand
    lateinit var ShareCommand: ShareCommand
    lateinit var EmulateKeyCommand: EmulateKeyCommand
    lateinit var GoToDefinitionCommand: GoToDefinitionCommand
    lateinit var GoToReferencesCommand: GoToReferencesCommand
    lateinit var RenameSymbolCommand: RenameSymbolCommand
    lateinit var FormatDocumentCommand: FormatDocumentCommand
    lateinit var FormatDocumentLspCommand: FormatDocumentLspCommand
    lateinit var FormatSelectionCommand: FormatSelectionCommand

    fun buildCommands() =
        synchronized(this) {
            val list = mutableListOf<Command>()
            fun <T : Command> addBuiltin(command: T, assign: (T) -> Unit) {
                assign(command)
                list.add(command)
            }

            addBuiltin(DocumentationCommand()) { DocumentationCommand = it }
            addBuiltin(BrowseProjectCommand()) { BrowseProjectCommand = it }
            addBuiltin(SettingsCommand()) { SettingsCommand = it }
            addBuiltin(NewFileCommand()) { NewFileCommand = it }
            addBuiltin(CommandPaletteCommand()) { CommandPaletteCommand = it }
            addBuiltin(SearchFileFolderCommand()) { SearchFileFolderCommand = it }
            addBuiltin(SearchCodeCommand()) { SearchCodeCommand = it }
            addBuiltin(CutCommand()) { CutCommand = it }
            addBuiltin(CopyCommand()) { CopyCommand = it }
            addBuiltin(PasteCommand()) { PasteCommand = it }
            addBuiltin(SelectAllCommand()) { SelectAllCommand = it }
            addBuiltin(SelectWordCommand()) { SelectWordCommand = it }
            addBuiltin(DuplicateLineCommand()) { DuplicateLineCommand = it }
            addBuiltin(LowerCaseCommand()) { LowerCaseCommand = it }
            addBuiltin(UpperCaseCommand()) { UpperCaseCommand = it }
            addBuiltin(SaveCommand()) { SaveCommand = it }
            addBuiltin(SaveAsCommand()) { SaveAsCommand = it }
            addBuiltin(SaveAllCommand()) { SaveAllCommand = it }
            addBuiltin(UndoCommand()) { UndoCommand = it }
            addBuiltin(RedoCommand()) { RedoCommand = it }
            addBuiltin(ToggleReadOnlyCommand()) { ToggleReadOnlyCommand = it }
            addBuiltin(SearchCommand()) { SearchCommand = it }
            addBuiltin(ReplaceCommand()) { ReplaceCommand = it }
            addBuiltin(RefreshCommand()) { RefreshCommand = it }
            addBuiltin(SyntaxHighlightingCommand()) { SyntaxHighlightingCommand = it }
            addBuiltin(ToggleWordWrapCommand()) { ToggleWordWrapCommand = it }
            addBuiltin(JumpToLineCommand()) { JumpToLineCommand = it }
            addBuiltin(SortLinesAscendingCommand()) { SortLinesAscendingCommand = it }
            addBuiltin(SortLinesDescendingCommand()) { SortLinesDescendingCommand = it }
            addBuiltin(ShareCommand()) { ShareCommand = it }
            addBuiltin(EmulateKeyCommand()) { EmulateKeyCommand = it }
            addBuiltin(GoToDefinitionCommand()) { GoToDefinitionCommand = it }
            addBuiltin(GoToReferencesCommand()) { GoToReferencesCommand = it }
            addBuiltin(RenameSymbolCommand()) { RenameSymbolCommand = it }
            addBuiltin(FormatDocumentCommand()) { FormatDocumentCommand = it }
            addBuiltin(FormatDocumentLspCommand()) { FormatDocumentLspCommand = it }
            addBuiltin(FormatSelectionCommand()) { FormatSelectionCommand = it }

            _commandList.update { current ->
                val newCommands = list.filterNot { current.contains(it) }
                if (newCommands.isEmpty()) current else current + newCommands
            }
            KeybindingsManager.invalidate()
        }

    @XedExtensionPoint
    fun registerCommand(command: Command) {
        ExtensionCrashHandler.associate(command)
        val index = _commandList.value.indexOf(command)
        if (index >= 0) {
            _commandList.update { list -> list.toMutableList().also { it[index] = command } }
        } else {
            _commandList.update { it + command }
        }
        KeybindingsManager.invalidate()
    }

    @XedExtensionPoint
    fun unregisterCommand(command: Command) {
        _commandList.update { it - command }
        ExtensionCrashHandler.disassociate(command)
        KeybindingsManager.invalidate()
    }

    private val disposer = Disposer<Command> { unregisterCommand(it) }

    @XedExtensionPoint
    fun registerCommand(command: Command, dm: DisposableManager) {
        registerCommand(command)
        dm.register(command, disposer)
    }

    @XedExtensionPoint
    fun unregisterCommand(command: Command, dm: DisposableManager) {
        unregisterCommand(command)
        dm.unregister(command, disposer)
    }

    fun getForId(id: String): Command? = findRecursive(id, commandList.value)

    fun getParentCommand(command: Command): Command? = findParent(command, commandList.value)

    private fun findParent(target: Command, commands: List<Command>): Command? {
        val targetId = target.safeId()
        for (parent in commands) {
            val children = parent.safeChildCommands()
            if (children.any { it.safeId() == targetId }) return parent

            val match = findParent(target, children)
            if (match != null) return match
        }
        return null
    }

    private fun findRecursive(id: String, commands: List<Command>): Command? {
        for (command in commands) {
            if (command.safeId() == id) return command
            val children = command.safeChildCommands()

            val match = findRecursive(id, children)
            if (match != null) return match
        }
        return null
    }
}
