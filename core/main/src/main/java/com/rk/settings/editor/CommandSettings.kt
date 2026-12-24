package com.rk.settings.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.commands.ActionContext
import com.rk.commands.Command
import com.rk.commands.CommandPalette
import com.rk.commands.CommandProvider
import com.rk.commands.safeChildCommands
import com.rk.commands.safeId
import com.rk.icons.Icon
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings

@Composable
fun CommandSelectionDialog(
    commandIds: SnapshotStateList<String>,
    saveOrder: (SnapshotStateList<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val dialogCommands =
        CommandProvider.commandList.collectAsStateWithLifecycle().value.map { command ->
            val existingCommands = command.safeChildCommands()
            val patchedChildCommands =
                if (existingCommands.isEmpty()) {
                    emptyList()
                } else {
                    buildAddActions(command, commandIds, existingCommands, saveOrder)
                }

            val hasChildCommands = patchedChildCommands.isNotEmpty()
            val commandId = command.safeId()
            command.copy(
                childCommands = patchedChildCommands,
                execute = {
                    commandIds.add(commandId)
                    saveOrder(commandIds)
                },
                isSupported = { true },
                isEnabled = { !commandIds.contains(commandId) || hasChildCommands },
            )
        }

    CommandPalette(progress = 1f, commands = dialogCommands, lastUsedCommand = null) { onDismiss() }
}

private fun buildAddActions(
    command: Command,
    commandIds: SnapshotStateList<String>,
    existingCommands: List<Command>,
    saveOrder: (SnapshotStateList<String>) -> Unit,
): List<Command> = buildList {
    add(
        object : Command() {
            override val id: String = command.safeId()

            override fun getLabel(): String = strings.add_parent_command.getString()

            override fun execute(context: ActionContext) {
                commandIds.add(id)
                saveOrder(commandIds)
            }

            override val sectionId: Int = 0

            override fun isEnabled(): Boolean = !commandIds.contains(id)

            override fun getIcon(): Icon = Icon.ResourceIcon(drawables.arrow_outward)
        }
    )
    addAll(
        existingCommands.map { child ->
            val childId = child.safeId()
            child.copy(
                execute = {
                    commandIds.add(childId)
                    saveOrder(commandIds)
                },
                isEnabled = { !commandIds.contains(childId) },
                isSupported = { true },
                sectionId = child.sectionId + 1,
            )
        }
    )
}
