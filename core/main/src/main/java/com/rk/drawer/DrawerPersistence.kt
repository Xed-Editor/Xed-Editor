package com.rk.drawer

import com.rk.activities.main.ui.fileTreeViewModel
import com.rk.file.FileObject
import com.rk.file.FileWrapper
import com.rk.file.child
import com.rk.resources.strings
import com.rk.utils.application
import com.rk.utils.logError
import com.rk.utils.readObject
import com.rk.utils.toast
import com.rk.utils.writeObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object DrawerPersistence {
    private val saveMutex = Mutex()

    private const val DRAWER_TABS = "drawerTabs"
    private const val CURRENT_DRAWER_TAB = "currentDrawerTab"
    private const val EXPANDED_FILE_TREE_NODES = "expandedFileTree"

    var stateRestored = false

    suspend fun saveState(viewModel: DrawerViewModel) {
        if (!stateRestored) return

        saveMutex.withLock {
            val filesDir = application?.filesDir ?: return@withLock
            val serializableList = ArrayList(viewModel.drawerTabs.value)
            val currentTab = viewModel.currentDrawerTab
            val expandedNodes = fileTreeViewModel.get()?.getExpandedNodes()

            withContext(Dispatchers.IO) {
                val file = FileWrapper(filesDir.child(DRAWER_TABS))
                file.writeObject(serializableList)

                val currentTabFile = FileWrapper(filesDir.child(CURRENT_DRAWER_TAB))
                if (currentTab != null) {
                    currentTabFile.writeObject(currentTab)
                } else {
                    currentTabFile.delete()
                }

                val expandedNodeFile = FileWrapper(filesDir.child(EXPANDED_FILE_TREE_NODES))
                expandedNodes?.let { expandedNodeFile.writeObject(it) }
            }
        }
    }

    suspend fun restoreState(viewModel: DrawerViewModel) {
        if (stateRestored) return

        saveMutex.withLock {
            val filesDir = application?.filesDir ?: return@withLock

            runCatching {
                val restored =
                    withContext(Dispatchers.IO) {
                        val file = FileWrapper(filesDir.child(DRAWER_TABS))
                        val loadedTabs =
                            if (file.exists() && file.canRead()) {
                                file.readObject() as? ArrayList<DrawerTab> ?: emptyList()
                            } else {
                                emptyList()
                            }

                        val currentTabFile = FileWrapper(filesDir.child(CURRENT_DRAWER_TAB))
                        val selectedTab =
                            if (currentTabFile.exists() && currentTabFile.canRead()) {
                                currentTabFile.readObject() as? DrawerTab
                            } else {
                                null
                            }

                        val expandedNodeFile = FileWrapper(filesDir.child(EXPANDED_FILE_TREE_NODES))
                        val expandedNodes =
                            if (expandedNodeFile.exists() && expandedNodeFile.canRead()) {
                                expandedNodeFile.readObject() as? Map<FileObject, Set<FileObject>>
                            } else {
                                null
                            }
                        Triple(loadedTabs, selectedTab, expandedNodes)
                    }

                // Update the existing state list on Main thread
                withContext(Dispatchers.Main) {
                    viewModel.forcePushDrawerTabs(restored.first)
                    restored.second?.let { viewModel.selectDrawerTab(it) }
                    restored.third?.let { fileTreeViewModel.get()?.setExpandedNodes(it) }
                }
            }
                .onFailure {
                    logError(it)
                    toast(strings.project_restore_failed)
                }

            stateRestored = true
        }
    }
}
