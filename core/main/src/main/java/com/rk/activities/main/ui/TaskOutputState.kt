package com.rk.activities.main.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rk.extension.api.Task
import com.rk.extension.api.TaskRegistry
import com.rk.extension.api.safeIsRunning

object TaskOutputState {
    var expanded by mutableStateOf(false)
    var focusedTask by mutableStateOf<Task?>(null)

    val isActive: Boolean
        get() = TaskRegistry.tasks.value.isNotEmpty()

    fun updateActiveTask() {
        val task = focusedTask
        if (task == null || task !in TaskRegistry.tasks.value || !task.safeIsRunning()) {
            focusedTask =
                TaskRegistry.tasks.value.lastOrNull { it.safeIsRunning() } ?: TaskRegistry.tasks.value.lastOrNull()
        }
    }
}
