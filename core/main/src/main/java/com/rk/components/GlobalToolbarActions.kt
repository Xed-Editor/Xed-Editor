package com.rk.components

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.rk.activities.main.MainActivity
import com.rk.activities.main.MainViewModel
import com.rk.activities.main.ui.drawerStateRef
import com.rk.activities.main.ui.fileTreeViewModel
import com.rk.activities.main.ui.searchViewModel
import com.rk.commands.ToolbarConfiguration
import com.rk.drawer.DrawerViewModel
import com.rk.file.toFileObject
import com.rk.filetree.FileTreeTab
import com.rk.icons.CreateNewFile
import com.rk.icons.XedIcons
import com.rk.resources.drawables
import com.rk.resources.strings
import com.rk.search.CodeSearchDialog
import com.rk.search.FileSearchDialog
import com.rk.tabs.editor.ToolbarAction
import com.rk.utils.application
import com.rk.utils.errorDialog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

object GlobalDialogs {
    val addDialog = MutableStateFlow(false)

    val fileSearchDialog = MutableStateFlow(false)

    val codeSearchDialog = MutableStateFlow(false)
}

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
            commands.filter { it.isSupported() }
        }

    if (viewModel.visibleTabs.isEmpty() || viewModel.currentVisibleTab?.showGlobalActions == true) {
        for (command in visibleCommands) {
            ToolbarAction(command)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalDialogHost(viewModel: MainViewModel, drawerViewModel: DrawerViewModel) {
    val scope = rememberCoroutineScope()

    val drawerTabs by drawerViewModel.drawerTabs.collectAsStateWithLifecycle()
    val currentDrawerTabIndex by drawerViewModel.currentDrawerTabIndex.collectAsStateWithLifecycle()
    val currentDrawerTab = drawerTabs.getOrNull(currentDrawerTabIndex)

    val addDialog by GlobalDialogs.addDialog.collectAsStateWithLifecycle()
    val fileSearchDialog by GlobalDialogs.fileSearchDialog.collectAsStateWithLifecycle()
    val codeSearchDialog by GlobalDialogs.codeSearchDialog.collectAsStateWithLifecycle()
    val currentRootEntry = currentDrawerTab?.rootEntry

    if (fileSearchDialog && currentDrawerTab is FileTreeTab && currentRootEntry != null) {
        FileSearchDialog(
            mainViewModel = viewModel,
            searchViewModel = searchViewModel.get()!!,
            projectFileEntry = currentRootEntry,
            onFinish = { GlobalDialogs.fileSearchDialog.value = false },
            onSelect = { projectFileEntry, fileEntry ->
                scope.launch {
                    if (fileEntry.snapshot.isFile) {
                        viewModel.editorManager.openFile(
                            fileObject = fileEntry.file,
                            projectRoot = projectFileEntry.file,
                            checkDuplicate = true,
                            switchToTab = true,
                        )
                        drawerStateRef.get()?.close()
                    } else {
                        fileTreeViewModel.get()?.goToFolder(projectFileEntry, fileEntry)
                        drawerStateRef.get()?.open()
                    }
                }
            },
        )
    }

    if (codeSearchDialog && currentDrawerTab is FileTreeTab && currentRootEntry != null) {
        CodeSearchDialog(
            mainViewModel = viewModel,
            searchViewModel = searchViewModel.get()!!,
            projectFileEntry = currentRootEntry,
            onFinish = { GlobalDialogs.codeSearchDialog.value = false },
        )
    }

    if (addDialog) {
        ModalBottomSheet(onDismissRequest = { GlobalDialogs.addDialog.value = false }) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 0.dp)) {
                AddDialogItem(resId = drawables.file, title = stringResource(strings.temp_file)) {
                    GlobalDialogs.addDialog.value = false

                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    intent.addCategory(Intent.CATEGORY_OPENABLE)
                    intent.type = "application/octet-stream"
                    intent.putExtra(Intent.EXTRA_TITLE, "newfile.txt")

                    val activities =
                        application!!.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)

                    if (activities.isEmpty()) {
                        errorDialog(strings.unsupported_feature)
                        return@AddDialogItem
                    }

                    val title = viewModel.getNextUntitledTitle()
                    viewModel.editorManager.addEditorTab(file = null, customTitle = title)
                }

                AddDialogItem(icon = XedIcons.CreateNewFile, title = stringResource(strings.new_file)) {
                    GlobalDialogs.addDialog.value = false
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    intent.addCategory(Intent.CATEGORY_OPENABLE)
                    intent.type = "application/octet-stream"
                    intent.putExtra(Intent.EXTRA_TITLE, "newfile.txt")

                    val activities =
                        application!!.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                    if (activities.isEmpty()) {
                        errorDialog(strings.unsupported_feature)
                    } else {
                        MainActivity.instance?.apply {
                            fileManager.createNewFile(mimeType = "*/*", title = "newfile.txt") {
                                if (it != null) {
                                    lifecycleScope.launch {
                                        viewModel.editorManager.openFile(
                                            fileObject = it,
                                            projectRoot = null,
                                            checkDuplicate = true,
                                            switchToTab = true,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AddDialogItem(resId = drawables.file_symlink, title = stringResource(strings.open_file)) {
                    GlobalDialogs.addDialog.value = false
                    MainActivity.instance?.apply {
                        fileManager.requestOpenFile(mimeType = "*/*") {
                            if (it != null) {
                                lifecycleScope.launch {
                                    viewModel.editorManager.openFile(
                                        fileObject = it.toFileObject(expectedIsFile = true),
                                        checkDuplicate = true,
                                        projectRoot = null,
                                        switchToTab = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
