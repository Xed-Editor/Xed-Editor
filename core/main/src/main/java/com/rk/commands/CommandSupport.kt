package com.rk.commands

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Returns whether [command] is currently supported. Commands that need I/O implement [SuspendSupportCommand] and are
 * checked asynchronously on the IO dispatcher, while all other commands keep their synchronous check.
 */
@Composable
fun rememberCommandSupported(command: Command, keys: List<Any?> = emptyList()): Boolean {
    if (command !is SuspendSupportCommand) return command.isSupported()
    val supported by
        produceState<Boolean?>(initialValue = null, command, keys) {
            value = withContext(Dispatchers.IO) { runCatching { command.checkSupported() }.getOrDefault(false) }
        }
    return supported == true
}

/** Filters [commands] by support, resolving [SuspendSupportCommand]s asynchronously. */
@Composable
fun rememberSupportedCommands(commands: List<Command>, vararg keys: Any?): List<Command> {
    val keyList = keys.toList()
    val result = mutableListOf<Command>()
    for (command in commands) {
        if (rememberCommandSupported(command, keyList)) {
            result.add(command)
        }
    }
    return result
}
