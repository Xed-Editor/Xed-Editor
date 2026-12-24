package com.rk.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.activities.main.MainActivity
import com.rk.activities.main.MainViewModel
import com.rk.commands.ToolbarConfiguration
import com.rk.commands.safeIsSupported
import com.rk.tabs.editor.ToolbarAction

@Composable
fun GlobalToolbarActions(viewModel: MainViewModel) {
    val commands by ToolbarConfiguration.globalCommands.collectAsStateWithLifecycle()
    val currentTab = viewModel.currentTab
    val drawerViewModel = MainActivity.instance?.drawerViewModel
    val currentDrawerTabIndex by
        drawerViewModel?.currentDrawerTabIndex?.collectAsStateWithLifecycle() ?: remember { mutableIntStateOf(0) }

    val visibleCommands =
        remember(
            commands,
            currentTab,
            currentDrawerTabIndex,
        ) {
            commands.filter { it.safeIsSupported() }
        }

    if (viewModel.visibleTabs.isEmpty() || viewModel.currentVisibleTab?.showGlobalActions == true) {
        for (command in visibleCommands) {
            ToolbarAction(command)
        }
    }
}
