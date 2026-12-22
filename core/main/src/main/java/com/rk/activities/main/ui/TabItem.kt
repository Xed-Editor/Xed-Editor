package com.rk.activities.main.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.mohamedrejeb.compose.dnd.reorder.ReorderState
import com.mohamedrejeb.compose.dnd.reorder.ReorderableItem
import com.rk.activities.main.MainActivity
import com.rk.activities.main.MainViewModel
import com.rk.components.LeadingIconXedTab
import com.rk.components.XedDropdownMenuItem
import com.rk.components.XedTab
import com.rk.components.compose.utils.addIf
import com.rk.filetree.BaseFileAction
import com.rk.filetree.FileAction
import com.rk.filetree.FileActionContext
import com.rk.filetree.FileActionProvider
import com.rk.filetree.FileIcon
import com.rk.filetree.FileTreeViewModel
import com.rk.filetree.MultiFileAction
import com.rk.filetree.MultiFileActionContext
import com.rk.icons.XedIcon
import com.rk.resources.drawables
import com.rk.resources.strings
import com.rk.settings.Settings
import com.rk.tabs.base.Tab
import com.rk.tabs.editor.EditorTab
import com.rk.utils.drawErrorUnderline
import com.rk.utils.getFileColor
import com.rk.utils.getUnderlineColor
import kotlinx.coroutines.launch

@Composable
fun TabItem(
    mainViewModel: MainViewModel,
    fileTreeViewModel: FileTreeViewModel,
    reorderState: ReorderState<Tab>,
    tabState: Tab,
    index: Int,
    showIcon: Boolean,
    onCloseThis: () -> Unit,
    onCloseOthers: () -> Unit,
    onCloseAll: () -> Unit,
) {
    var calculatedTabWidth by
        remember(
            tabState,
            tabState.title,
            tabState is EditorTab && tabState.editorState.isDirty,
            tabState is EditorTab && tabState.editorState.editable,
            Settings.show_tab_icons,
        ) {
            mutableStateOf<Int?>(null)
        }

    ReorderableItem(
        state = reorderState,
        key = tabState,
        data = tabState,
        onDragEnter = { state ->
            val index = mainViewModel.tabs.indexOf(tabState)
            val oldIndex = mainViewModel.tabs.indexOf(state.data)

            mainViewModel.tabManager.moveTab(oldIndex, index)
        },
        draggableContent = {
            TabItemContent(
                mainViewModel = mainViewModel,
                fileTreeViewModel = fileTreeViewModel,
                index = index,
                calculatedTabWidth = calculatedTabWidth,
                tab = tabState,
                onCloseThis = onCloseThis,
                onCloseOthers = onCloseOthers,
                onCloseAll = onCloseAll,
                showIcon = showIcon,
                isDraggableContent = true,
            )
        },
        modifier = Modifier.fillMaxWidth().onSizeChanged { size -> calculatedTabWidth = size.width },
    ) {
        TabItemContent(
            mainViewModel = mainViewModel,
            fileTreeViewModel = fileTreeViewModel,
            index = index,
            calculatedTabWidth = calculatedTabWidth,
            tab = tabState,
            onCloseThis = onCloseThis,
            onCloseOthers = onCloseOthers,
            onCloseAll = onCloseAll,
            showIcon = showIcon,
        )
    }
}

@Composable
private fun TabItemContent(
    mainViewModel: MainViewModel,
    fileTreeViewModel: FileTreeViewModel,
    index: Int,
    calculatedTabWidth: Int?,
    tab: Tab,
    onCloseThis: () -> Unit,
    onCloseOthers: () -> Unit,
    onCloseAll: () -> Unit,
    showIcon: Boolean,
    isDraggableContent: Boolean = false,
) {
    var showTabMenu by remember { mutableStateOf(false) }
    var showFileActionMenu by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val density = LocalDensity.current

    val drawerViewModel = (context as MainActivity).drawerViewModel

    val isSelected = mainViewModel.visibleCurrentTabIndex == index
    val backgroundColor = MaterialTheme.colorScheme.surfaceVariant

    val tabWidthModifier = Modifier.let { modifier ->
        calculatedTabWidth?.let { width -> modifier.width(with(density) { width.toDp() }) } ?: modifier
    }

    val tabModifier =
        tabWidthModifier
            .let { if (isDraggableContent) it.background(backgroundColor.copy(alpha = 0.4f)) else it }
            .let {
                if (tab is EditorTab && !tab.editorState.editable)
                    it.background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f))
                else it
            }

    val onClick: () -> Unit = {
        if (isSelected) {
            showTabMenu = true
        } else {
            val globalIndex = mainViewModel.tabs.indexOf(tab)
            if (globalIndex != -1) {
                mainViewModel.tabManager.setCurrentTab(globalIndex)
            }
        }
    }

    val underlineColor = getUnderlineColor(context, fileTreeViewModel, tab.file)
    val tabText: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (tab is EditorTab && !tab.editorState.editable) {
                Icon(
                    painter = painterResource(drawables.lock),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp).padding(end = 4.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (tab is EditorTab && tab.editorState.isDirty) {
                Icon(
                    painter = painterResource(drawables.circle),
                    contentDescription = null,
                    modifier = Modifier.size(12.dp).padding(end = 4.dp),
                )
            }

            // Calculated to ensure subtitle is not longer than title
            var titleWidth by remember { mutableIntStateOf(0) }
            val titleWidthDp = with(density) { titleWidth.toDp() }.coerceAtLeast(96.dp)

            Column {
                Text(
                    text = tab.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result -> titleWidth = result.size.width },
                    modifier = Modifier.addIf(underlineColor != null) { drawErrorUnderline(underlineColor!!) },
                )

                tab.subtitle?.let { subtitle ->
                    Text(
                        modifier = Modifier.width(titleWidthDp),
                        text = subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        DropdownMenu(expanded = showTabMenu, onDismissRequest = { showTabMenu = false }) {
            XedDropdownMenuItem(
                text = { Text(stringResource(strings.close_this)) },
                onClick = {
                    showTabMenu = false
                    onCloseThis()
                },
            )
            XedDropdownMenuItem(
                text = { Text(stringResource(strings.close_others)) },
                onClick = {
                    showTabMenu = false
                    onCloseOthers()
                },
            )
            XedDropdownMenuItem(
                text = { Text(stringResource(strings.close_all)) },
                onClick = {
                    showTabMenu = false
                    onCloseAll()
                },
            )
            tab.file?.let {
                XedDropdownMenuItem(
                    text = { Text(stringResource(strings.file_actions)) },
                    trailingIcon = {
                        Icon(
                            painter = painterResource(drawables.chevron_right),
                            contentDescription = stringResource(strings.open),
                        )
                    },
                    onClick = {
                        showTabMenu = false
                        showFileActionMenu = true
                    },
                )
            }
        }

        tab.fileEntry?.let { fileEntry ->
            DropdownMenu(
                expanded = showFileActionMenu,
                onDismissRequest = { showFileActionMenu = false },
            ) {
                val root = (tab as? EditorTab)?.projectRoot
                val scope = rememberCoroutineScope()
                var actions by remember(fileEntry, root) { mutableStateOf<List<BaseFileAction>>(emptyList()) }
                var enabledActions by
                    remember(
                        fileEntry,
                        root,
                    ) {
                        mutableStateOf<Set<BaseFileAction>>(emptySet())
                    }

                LaunchedEffect(fileEntry, root) {
                    val rootEntry = root?.entry()
                    actions = FileActionProvider.getActions(fileEntry, rootEntry)
                    enabledActions =
                        actions
                            .filter { action ->
                                when (action) {
                                    is FileAction -> action.isEnabled(fileEntry, rootEntry)
                                    is MultiFileAction ->
                                        action.isEnabled(
                                            listOf(fileEntry),
                                            rootEntry,
                                        )

                                    else -> true
                                }
                            }
                            .toSet()
                }

                actions.forEach { action ->
                    when (action) {
                        is FileAction -> {
                            XedDropdownMenuItem(
                                text = { Text(action.title) },
                                leadingIcon = {
                                    XedIcon(
                                        action.icon,
                                        contentDescription = action.title,
                                    )
                                },
                                enabled = action in enabledActions,
                                onClick = {
                                    scope.launch {
                                        val actionContext =
                                            FileActionContext(
                                                fileEntry.file,
                                                root,
                                                fileTreeViewModel,
                                                drawerViewModel,
                                                context,
                                            )
                                        action.execute(actionContext)
                                    }
                                    showFileActionMenu = false
                                },
                            )
                        }

                        is MultiFileAction -> {
                            val files = listOf(fileEntry)
                            XedDropdownMenuItem(
                                text = { Text(action.title) },
                                leadingIcon = {
                                    XedIcon(
                                        action.icon,
                                        contentDescription = action.title,
                                    )
                                },
                                enabled = action in enabledActions,
                                onClick = {
                                    scope.launch {
                                        val actionContext =
                                            MultiFileActionContext(
                                                files.map { it.file },
                                                root,
                                                fileTreeViewModel,
                                                drawerViewModel,
                                                context,
                                            )
                                        action.execute(actionContext)
                                    }
                                    showFileActionMenu = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    val fileColor = getFileColor(tab.file)
    val fileSnapshot = tab.fileSnapshot
    val icon = tab.icon

    if (showIcon && fileSnapshot != null) {
        LeadingIconXedTab(
            modifier = tabModifier,
            selected = isSelected,
            onClick = onClick,
            icon = { FileIcon(snapshot = fileSnapshot, iconTint = LocalContentColor.current) },
            text = tabText,
            selectedContentColor = fileColor,
            unselectedContentColor = fileColor,
        )
    } else if (showIcon && icon != null) {
        LeadingIconXedTab(
            modifier = tabModifier,
            selected = isSelected,
            onClick = onClick,
            icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
            text = tabText,
            selectedContentColor = fileColor,
            unselectedContentColor = fileColor,
        )
    } else {
        XedTab(
            modifier = tabModifier,
            selected = isSelected,
            onClick = onClick,
            text = tabText,
            selectedContentColor = fileColor,
            unselectedContentColor = fileColor,
        )
    }
}
