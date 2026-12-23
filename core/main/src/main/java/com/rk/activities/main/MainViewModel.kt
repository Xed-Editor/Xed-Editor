package com.rk.activities.main

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rk.activities.main.session.EditorManager
import com.rk.activities.main.session.SessionManager
import com.rk.activities.main.session.TabManager
import com.rk.commands.Command
import com.rk.common.PackageManifest
import com.rk.events.DrawerEvent
import com.rk.events.Events
import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.filetree.FileTreeTab
import com.rk.settings.Settings
import com.rk.tabs.base.Tab
import com.rk.tabs.editor.EditorTab
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

fun List<Tab>.filterEditorTabs() = filterIsInstance<EditorTab>()

fun List<EditorTab>.filesByTab(): Map<EditorTab, FileObject> = mapNotNull { tab ->
    tab.file?.let { file -> tab to file }
}
    .toMap()

fun List<EditorTab>.fileEntriesByTab(): Map<EditorTab, FileEntry> = mapNotNull { tab ->
    tab.fileEntry?.let { entry -> tab to entry }
}
    .toMap()

fun List<EditorTab>.filterWithFiles(predicate: (EditorTab, FileObject) -> Boolean): List<EditorTab> {
    return filesByTab().filter { (tab, file) -> predicate(tab, file) }.map { it.key }
}

fun List<EditorTab>.filterWithFileEntries(predicate: (EditorTab, FileEntry) -> Boolean): List<EditorTab> {
    return fileEntriesByTab().filter { (tab, fileEntry) -> predicate(tab, fileEntry) }.map { it.key }
}

data class PendingPackageInstall(
    val manifest: PackageManifest,
    val packageFile: File,
    val icon: File?,
)

class MainViewModel : ViewModel() {
    val tabManager = TabManager(this)
    val editorManager = EditorManager(this)

    var currentProjectRoot by mutableStateOf<FileObject?>(null)
        private set

    private val lastActiveTabPerProject = mutableStateMapOf<FileObject?, Tab?>()

    val tabs
        get() = tabManager.tabs

    val visibleTabs: List<Tab>
        get() {
            return if (Settings.scoped_tabs) {
                tabs.filter { it.scopeRoot == currentProjectRoot }
            } else {
                tabs
            }
        }

    val currentTab
        get() = tabManager.currentTab

    /** Scoped tab variant of [currentTab] */
    val currentVisibleTab
        get() = visibleTabs.getOrNull(visibleCurrentTabIndex)

    /** Scoped tab variant of [currentTabIndex] */
    val visibleCurrentTabIndex: Int
        get() {
            val current = currentTab
            return current?.let { visibleTabs.indexOf(it).coerceAtLeast(0) } ?: 0
        }

    val currentTabIndex
        get() = tabManager.currentTabIndex

    val editorTabs
        get() = editorManager.tabs

    private val _showTopBar = MutableStateFlow(true)
    val showTopBar = _showTopBar.asStateFlow()

    private val _showCommandPalette = MutableStateFlow(false)
    val showCommandPalette = _showCommandPalette.asStateFlow()

    private val _isDraggingPalette = MutableStateFlow(false)
    val isDraggingPalette = _isDraggingPalette.asStateFlow()
    var draggingPaletteProgress = Animatable(0f)

    private val _commandPaletteInitialChildCommands = MutableStateFlow<List<Command>?>(null)
    val commandPaletteInitialChildCommands = _commandPaletteInitialChildCommands.asStateFlow()

    private val _commandPaletteInitialPlaceholder = MutableStateFlow<String?>(null)
    val commandPaletteInitialPlaceholder = _commandPaletteInitialPlaceholder.asStateFlow()

    private val _pendingPackageInstall = MutableStateFlow<PendingPackageInstall?>(null)

    val pendingPackageInstall: StateFlow<PendingPackageInstall?> = _pendingPackageInstall

    fun setShowTopBar(value: Boolean) {
        _showTopBar.value = value
    }

    fun setDraggingPalette(value: Boolean) {
        _isDraggingPalette.value = value
    }

    fun openPackageInstallDialog(manifest: PackageManifest, file: File, icon: File?) {
        _pendingPackageInstall.value = PendingPackageInstall(manifest, file, icon)
    }

    fun closePackageInstallDialog() {
        val pendingInstall = _pendingPackageInstall.value

        viewModelScope.launch(Dispatchers.Main) {
            _pendingPackageInstall.value = null

            withContext(Dispatchers.IO) {
                pendingInstall?.icon?.delete()
                pendingInstall?.packageFile?.delete()
            }
        }
    }

    fun showCommandPalette() {
        if (Settings.command_palette_open_count < 3) {
            Settings.command_palette_open_count++
        }
        _showCommandPalette.value = true
        _commandPaletteInitialChildCommands.value = null
        _commandPaletteInitialPlaceholder.value = null
    }

    fun showCommandPaletteWithChildren(placeholder: String? = null, childCommands: List<Command>) {
        _showCommandPalette.value = true
        _commandPaletteInitialChildCommands.value = childCommands
        _commandPaletteInitialPlaceholder.value = placeholder
    }

    suspend fun closeCommandPalette() {
        _isDraggingPalette.value = false
        draggingPaletteProgress.snapTo(0f)
        _showCommandPalette.value = false
        _commandPaletteInitialChildCommands.value = null
        _commandPaletteInitialPlaceholder.value = null
    }

    private val sessionRestored = CompletableDeferred<Unit>()

    init {
        restoreSessionsIfNeeded()
        setupEventListeners()
    }

    private fun setupEventListeners() {
        viewModelScope.launch {
            Events.subscribe<DrawerEvent.TabSelected> { event ->
                val newRoot = (event.tab as? FileTreeTab)?.root
                if (currentProjectRoot == newRoot) {
                    return@subscribe
                }

                lastActiveTabPerProject[currentProjectRoot] = currentTab
                currentProjectRoot = newRoot

                // Restore last active tab for the new project
                if (Settings.scoped_tabs) {
                    val lastTab = lastActiveTabPerProject[newRoot]
                    if (lastTab != null && tabs.contains(lastTab)) {
                        tabManager.setCurrentTab(tabs.indexOf(lastTab))
                    } else {
                        // If no last tab, pick the first one from visible tabs if any
                        val firstVisible = tabs.find { it.scopeRoot == newRoot }
                        if (firstVisible != null) {
                            tabManager.setCurrentTab(tabs.indexOf(firstVisible))
                        }
                    }
                }
            }
        }
    }

    suspend fun awaitSessionRestoration() {
        sessionRestored.await()
    }

    private fun restoreSessionsIfNeeded() {
        if (Settings.restore_sessions) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    restoreTabs()
                } finally {
                    sessionRestored.complete(Unit)
                }
            }
        } else {
            sessionRestored.complete(Unit)
        }
    }

    /**
     * Restores tabs from the previous session if session restoration is enabled. It loads the preloaded session state,
     * restores each tab, and sets the active tab index.
     */
    private suspend fun restoreTabs() {
        SessionManager.mutex.withLock {
            val session = SessionManager.preloadedSession ?: return

            // Store (saved tab index -> tab), to later convert saved index to new index
            // after taking non-restorable tabs into account
            val indexedRestoredTabs =
                session.tabStates.mapIndexedNotNull { index, tabState ->
                    tabState.toTab(this)?.let { tab -> index to tab }
                }
            val restoredTabs = indexedRestoredTabs.map { it.second }
            val selectedIndex =
                indexedRestoredTabs.indexOfFirst { it.first == session.currentTabIndex }.coerceAtLeast(0)

            withContext(Dispatchers.Main) {
                restoredTabs.forEach { tabManager.addTab(it, false) }
                tabManager.setCurrentTab(selectedIndex)
            }
        }
    }

    fun getNextUntitledTitle(): String {
        val titles = tabs.map { it.title }.toSet()
        var i = 1
        while (titles.contains("Untitled-$i")) {
            i++
        }
        return "Untitled-$i"
    }
}
