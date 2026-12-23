package com.rk.activities.main.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohamedrejeb.compose.dnd.reorder.ReorderContainer
import com.mohamedrejeb.compose.dnd.reorder.rememberReorderState
import com.rk.activities.main.MainViewModel
import com.rk.commands.CommandPalette
import com.rk.commands.CommandProvider
import com.rk.drawer.DrawerViewModel
import com.rk.editor.preloadSelectionColor
import com.rk.filetree.FileActionDialogs
import com.rk.filetree.FileTreeViewModel
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.Settings
import com.rk.tabs.base.Tab
import com.rk.tabs.editor.EditorTab
import com.rk.utils.dialogRes
import kotlinx.coroutines.launch

@Composable
fun MainContent(
    innerPadding: PaddingValues,
    mainViewModel: MainViewModel,
    drawerViewModel: DrawerViewModel,
    fileTreeViewModel: FileTreeViewModel,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    preloadSelectionColor()

    FileActionDialogs(drawerViewModel, fileTreeViewModel, scope, context)

    val isDraggingPalette by mainViewModel.isDraggingPalette.collectAsStateWithLifecycle()
    val showCommandPalette by mainViewModel.showCommandPalette.collectAsStateWithLifecycle()
    val initialChildCommands by mainViewModel.commandPaletteInitialChildCommands.collectAsStateWithLifecycle()
    val initialPlaceholder by mainViewModel.commandPaletteInitialPlaceholder.collectAsStateWithLifecycle()

    if (isDraggingPalette || showCommandPalette) {
        val lastUsedCommand = CommandProvider.getForId(Settings.last_used_command)
        val commands by CommandProvider.commandList.collectAsStateWithLifecycle()

        CommandPalette(
            progress = if (showCommandPalette) 1f else mainViewModel.draggingPaletteProgress.value,
            commands = commands,
            lastUsedCommand = lastUsedCommand,
            initialChildCommands = initialChildCommands,
            initialPlaceholder = initialPlaceholder,
            onDismissRequest = { scope.launch { mainViewModel.closeCommandPalette() } },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            if (mainViewModel.visibleTabs.isEmpty()) {
                WelcomeScreen(drawerViewModel)
            } else {
                val pagerState = rememberPagerState(pageCount = { mainViewModel.visibleTabs.size })

                LaunchedEffect(mainViewModel.visibleCurrentTabIndex) {
                    if (
                        mainViewModel.visibleTabs.isNotEmpty() &&
                            mainViewModel.visibleCurrentTabIndex < mainViewModel.visibleTabs.size &&
                            pagerState.currentPage != mainViewModel.visibleCurrentTabIndex
                    ) {
                        if (Settings.smooth_tabs) {
                            pagerState.animateScrollToPage(mainViewModel.visibleCurrentTabIndex)
                        } else {
                            pagerState.scrollToPage(mainViewModel.visibleCurrentTabIndex)
                        }
                    }
                }

                val reorderState = rememberReorderState<Tab>(dragAfterLongPress = true)

                ReorderContainer(state = reorderState) {
                    PrimaryScrollableTabRow(
                        selectedTabIndex =
                            if (mainViewModel.visibleCurrentTabIndex < mainViewModel.visibleTabs.size)
                                mainViewModel.visibleCurrentTabIndex
                            else 0,
                        modifier = Modifier.fillMaxWidth(),
                        edgePadding = 0.dp,
                        divider = {},
                    ) {
                        mainViewModel.visibleTabs.forEachIndexed { index, tabState ->
                            key(tabState.id) {
                                TabItem(
                                    mainViewModel = mainViewModel,
                                    fileTreeViewModel = fileTreeViewModel,
                                    reorderState = reorderState,
                                    tabState = tabState,
                                    index = index,
                                    showIcon = Settings.show_tab_icons,
                                    onCloseThis = {
                                        val tabIndex = mainViewModel.tabs.indexOf(tabState)
                                        if (tabIndex == -1) return@TabItem

                                        if (tabState is EditorTab && tabState.editorState.isDirty) {
                                            dialogRes(
                                                title = strings.file_unsaved.getString(),
                                                msg = strings.ask_unsaved.getString(),
                                                onOk = { mainViewModel.tabManager.removeTab(tabIndex) },
                                                onCancel = {},
                                                okRes = strings.discard,
                                            )
                                        } else {
                                            mainViewModel.tabManager.removeTab(tabIndex)
                                        }
                                    },
                                    onCloseOthers = {
                                        val tabIndex = mainViewModel.tabs.indexOf(tabState)
                                        if (tabIndex == -1) return@TabItem
                                        mainViewModel.tabManager.setCurrentTab(tabIndex)

                                        val visibleTabs = mainViewModel.visibleTabs
                                        val unsavedOtherTabs = visibleTabs.filter { tab ->
                                            tab != tabState && (tab as? EditorTab)?.editorState?.isDirty == true
                                        }
                                        if (unsavedOtherTabs.isNotEmpty()) {
                                            dialogRes(
                                                title = strings.files_unsaved.getString(),
                                                msg = strings.ask_multiple_unsaved.getString(),
                                                onOk = {
                                                    mainViewModel.tabManager.removeOtherTabs(tabState, visibleTabs)
                                                },
                                                onCancel = {},
                                                okRes = strings.discard,
                                            )
                                        } else {
                                            mainViewModel.tabManager.removeOtherTabs(tabState, visibleTabs)
                                        }
                                    },
                                    onCloseAll = {
                                        val visibleTabs = mainViewModel.visibleTabs
                                        val unsavedTabs = visibleTabs.filter { tab ->
                                            (tab as? EditorTab)?.editorState?.isDirty == true
                                        }
                                        if (unsavedTabs.isNotEmpty()) {
                                            dialogRes(
                                                title = strings.files_unsaved.getString(),
                                                msg = strings.ask_multiple_unsaved.getString(),
                                                onOk = { mainViewModel.tabManager.removeAllTabs(visibleTabs) },
                                                onCancel = {},
                                                okRes = strings.discard,
                                            )
                                        } else {
                                            mainViewModel.tabManager.removeAllTabs(visibleTabs)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    beyondViewportPageCount = mainViewModel.visibleTabs.size.coerceAtLeast(1),
                    userScrollEnabled = false,
                    key = { page -> mainViewModel.visibleTabs.getOrNull(page)?.id ?: "" },
                ) { page ->
                    if (page < mainViewModel.visibleTabs.size) {
                        mainViewModel.visibleTabs[page].Content()
                    }
                }
            }
        }

        TaskOutputView(modifier = Modifier.align(Alignment.BottomCenter))
    }
}
