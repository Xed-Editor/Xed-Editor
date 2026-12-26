package com.rk.drawer

import com.rk.file.FileWrapper
import com.rk.file.child
import com.rk.resources.strings
import com.rk.utils.application
import com.rk.utils.logError
import com.rk.utils.readObject
import com.rk.utils.toast
import com.rk.utils.writeObject
import java.io.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Represents the persisted state of the drawer, containing the states of all drawer tabs and the currently selected
 * tab.
 */
data class DrawerState(val tabStates: List<DrawerTabState>, val currentTabIndex: Int) : Serializable

object DrawerPersistence {
    private val saveMutex = Mutex()

    private const val DRAWER_STATE = "drawerState"

    suspend fun saveState(viewModel: DrawerViewModel) {
        if (!viewModel.stateRestored) return

        saveMutex.withLock {
            val filesDir = application?.filesDir ?: return@withLock

            // Store (old tab index -> tab), to later convert old index to new index
            // after taking non-persistent tabs into account
            val indexedTabStates =
                viewModel.drawerTabs.value.mapIndexedNotNull { index, tab -> tab.getState()?.let { index to it } }

            val state =
                DrawerState(
                    tabStates = indexedTabStates.map { it.second },
                    currentTabIndex =
                        indexedTabStates.indexOfFirst { it.first == viewModel.currentDrawerTabIndex.value },
                )

            val file = FileWrapper(filesDir.child(DRAWER_STATE))
            file.writeObject(state)
        }
    }

    suspend fun restoreState(viewModel: DrawerViewModel) {
        if (viewModel.stateRestored) return

        saveMutex.withLock {
            val filesDir = application?.filesDir ?: return@withLock

            try {
                val state =
                    withContext(Dispatchers.IO) {
                        val file = FileWrapper(filesDir.child(DRAWER_STATE))

                        if (file.exists() && file.canRead()) {
                            file.readObject() as? DrawerState
                        } else null
                    }

                if (state != null) {
                    // Store (saved tab index -> tab), to later convert saved index to new index
                    // after taking non-restorable tabs into account
                    val indexedTabs =
                        state.tabStates.mapIndexedNotNull { index, tabState ->
                            try {
                                tabState.toDrawerTab(viewModel)?.let { tab -> index to tab }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                logError(e)
                                null
                            }
                        }
                    val loadedTabs = indexedTabs.map { it.second }
                    val selectedIndex = indexedTabs.indexOfFirst { it.first == state.currentTabIndex }.coerceAtLeast(0)

                    // Update the existing state list on Main thread
                    withContext(Dispatchers.Main) {
                        viewModel.forcePushDrawerTabs(loadedTabs)
                        viewModel.selectDrawerTab(selectedIndex)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logError(e)
                toast(strings.project_restore_failed)
            }

            viewModel.stateRestored = true
        }
    }
}
