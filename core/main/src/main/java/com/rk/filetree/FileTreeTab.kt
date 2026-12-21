package com.rk.filetree

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.DefaultScope
import com.rk.activities.main.MainActivity
import com.rk.activities.main.ui.drawerStateRef
import com.rk.activities.main.ui.fileTreeViewModel
import com.rk.activities.main.ui.searchViewModel
import com.rk.components.AddDialogItem
import com.rk.components.GlobalDialogs
import com.rk.drawer.DrawerTab
import com.rk.drawer.DrawerTabState
import com.rk.drawer.FileTreeTabState
import com.rk.events.Events
import com.rk.events.FileTreeEvent
import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.file.FileSnapshot
import com.rk.file.FileWrapper
import com.rk.file.UriWrapper
import com.rk.file.getAppropriateName
import com.rk.file.sandboxHomeDir
import com.rk.icons.Icon
import com.rk.resources.drawables
import com.rk.resources.fillPlaceholders
import com.rk.resources.strings
import com.rk.settings.Preference
import com.rk.settings.Settings
import com.rk.utils.application
import com.rk.utils.formatFileSize
import com.rk.utils.rememberNumberFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FileTreeTab(override val root: FileObject, rootSnapshot: FileSnapshot) : DrawerTab() {

    init {
        this.rootSnapshot = rootSnapshot
    }

    val indexingPreferenceKey
        get() = "enable_indexing_${root.hashCode()}"

    override val rootEntry: FileEntry
        get() {
            val snapshot = rootSnapshot ?: error("Root snapshot missing")
            return FileEntry(root, snapshot)
        }

    suspend fun invalidateSnapshot() {
        withContext(Dispatchers.Main) { rootSnapshot = withContext(Dispatchers.IO) { root.snapshot() } }
    }

    @Composable
    override fun Content() {
        var searchDialog by remember { mutableStateOf(false) }
        var enableIndexing by remember {
            mutableStateOf(Preference.getBoolean(indexingPreferenceKey, Settings.always_index_projects))
        }

        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val mainViewModel = MainActivity.instance?.viewModel
        val drawerViewModel = MainActivity.instance?.drawerViewModel

        LaunchedEffect(root) { Events.publish(FileTreeEvent.Opened(root)) }

        LaunchedEffect(enableIndexing) {
            if (enableIndexing) {
                launch(Dispatchers.IO) { searchViewModel.get()?.index(context, root) }
            } else {
                launch(Dispatchers.IO) { searchViewModel.get()?.deleteIndex(context, root) }
            }
        }

        val rootNode = rootEntry.toFileTreeNode()
        rootNode.let { node ->
            val viewModel = fileTreeViewModel.get()!!

            FileTree(
                modifier = Modifier.fillMaxSize().systemBarsPadding(),
                rootNode = node,
                viewModel = viewModel,
                drawerViewModel = drawerViewModel!!,
                onFileClick = { clickedNode ->
                    scope.launch(Dispatchers.IO) {
                        mainViewModel?.editorManager?.openFile(clickedNode.file, projectRoot = root, switchToTab = true)

                        if (!Settings.keep_drawer_locked) {
                            drawerStateRef.get()?.close()
                        }
                    }
                },
                onSearchClick = { searchDialog = true },
            )
        }

        if (searchDialog) {
            SearchSheet(
                { searchDialog = false },
                enableIndexing,
                { newValue ->
                    enableIndexing = newValue
                    Preference.setBoolean(indexingPreferenceKey, newValue)
                },
            )
        }
    }

    @Composable
    @OptIn(ExperimentalMaterial3Api::class)
    private fun SearchSheet(onDismiss: () -> Unit, enableIndexing: Boolean, toggleIndexing: (Boolean) -> Unit) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val sheetState = rememberModalBottomSheetState()

        // Wait for the sheet's own hide animation to finish before opening the search dialog,
        // otherwise the two overlays fight for window focus and the IME flashes and closes.
        fun dismissThen(action: () -> Unit) {
            scope.launch {
                sheetState.hide()
                onDismiss()
                action()
            }
        }

        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
            Column(
                modifier =
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 0.dp)
                        .verticalScroll(rememberScrollState())
            ) {
                val surfaceColor by
                    animateColorAsState(
                        if (enableIndexing) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = surfaceColor,
                    modifier = Modifier.clickable(onClick = { toggleIndexing(!enableIndexing) }),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        val contentColor by
                            animateColorAsState(
                                if (enableIndexing) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )

                        androidx.compose.material3.Icon(
                            painter = painterResource(drawables.bolt),
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(24.dp),
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(strings.index_project),
                                style = MaterialTheme.typography.bodyLarge,
                                color = contentColor,
                            )

                            val numberFormatter = rememberNumberFormatter()
                            var totalFiles by remember { mutableStateOf("0") }
                            var databaseSize by remember { mutableStateOf(formatFileSize(0)) }

                            val searchVM = searchViewModel.get()
                            val isIndexing =
                                searchVM
                                    ?.isIndexing
                                    ?.collectAsStateWithLifecycle(initialValue = emptyMap())
                                    ?.value
                                    ?.get(root) == true
                            LaunchedEffect(isIndexing) {
                                if (enableIndexing) {
                                    val stats = searchViewModel.get()?.getStats(context, root)
                                    totalFiles = numberFormatter.format(stats?.totalFiles ?: 0)
                                    databaseSize = formatFileSize(stats?.databaseSize ?: 0)
                                }
                            }

                            val desc =
                                when {
                                    !enableIndexing -> stringResource(strings.index_project_desc)
                                    isIndexing -> stringResource(strings.indexing)
                                    else -> {
                                        stringResource(strings.indexing_stats)
                                            .fillPlaceholders(totalFiles, databaseSize)
                                    }
                                }

                            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = contentColor)
                        }

                        Switch(
                            modifier = Modifier.height(24.dp),
                            checked = enableIndexing,
                            onCheckedChange = toggleIndexing,
                            colors =
                                SwitchDefaults.colors()
                                    .copy(
                                        uncheckedThumbColor = MaterialTheme.colorScheme.background,
                                        uncheckedTrackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                        uncheckedBorderColor = Color.Transparent,
                                    ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                AddDialogItem(
                    icon = Icons.Outlined.Search,
                    title = stringResource(strings.search_file_folder),
                    onClick = { dismissThen { GlobalDialogs.fileSearchDialog.value = true } },
                )

                AddDialogItem(
                    icon = Icons.Outlined.Search,
                    title = stringResource(strings.search_code),
                    onClick = { dismissThen { GlobalDialogs.codeSearchDialog.value = true } },
                )
            }
        }
    }

    override fun getName(): String {
        return rootSnapshot!!.getAppropriateName()
    }

    override fun getState(): DrawerTabState =
        FileTreeTabState(
            root = root,
            expandedNodes = fileTreeViewModel.get()?.getExpandedNodes(root) ?: emptySet(),
        )

    override fun getIcon(): Icon {
        val iconId =
            if ((root is UriWrapper && root.isTermuxUri()) || (root is FileWrapper && root.file == sandboxHomeDir())) {
                drawables.terminal
            } else if (root.getAbsolutePath() == application?.filesDir?.parentFile?.absolutePath) {
                drawables.build
            } else {
                drawables.outline_folder
            }

        return Icon.ResourceIcon(iconId)
    }

    override fun equals(other: Any?): Boolean {
        return other is FileTreeTab && other.root == root
    }

    override fun hashCode(): Int {
        return root.hashCode()
    }

    override fun isSupported(): Boolean {
        DefaultScope.launch(Dispatchers.IO) {
            if (!root.isDirectory() || !root.exists()) {
                val drawerViewModel = MainActivity.instance?.drawerViewModel
                drawerViewModel?.removeDrawerTab(this@FileTreeTab, true)
            }
        }
        return true
    }

    override fun onRemoved() {
        Preference.removeKey(indexingPreferenceKey)
        searchViewModel.get()?.deleteIndex(MainActivity.instance!!, root)
        DefaultScope.launch { Events.publish(FileTreeEvent.Closed(root)) }
    }
}
