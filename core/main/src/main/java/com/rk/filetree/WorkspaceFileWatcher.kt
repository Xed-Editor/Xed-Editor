package com.rk.filetree

import android.os.SystemClock
import com.rk.activities.main.MainViewModel
import com.rk.drawer.DrawerViewModel
import com.rk.events.DrawerEvent
import com.rk.events.EditorTabEvent
import com.rk.events.EventSubscription
import com.rk.events.Events
import com.rk.events.FileTreeEvent
import com.rk.file.FileWrapper
import com.rk.file.LocalFileWatcher
import com.rk.settings.Settings
import com.rk.tabs.editor.EditorTab
import com.rk.utils.logError
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Watches the opened project and the open editor tabs for local file system changes.
 *
 * Directories of loaded file tree nodes and parent directories of open editor tabs are watched with [LocalFileWatcher].
 * When something changes the affected file tree nodes are reloaded and open editor tabs are asked to reload or report a
 * conflict. Only [FileWrapper] paths are watched; other wrappers (e.g. SAF URIs) are skipped because they cannot be
 * watched with [android.os.FileObserver].
 */
class WorkspaceFileWatcher(
    private val mainViewModel: MainViewModel,
    private val drawerViewModel: DrawerViewModel,
    private val fileTreeViewModel: FileTreeViewModel,
) {
    private data class FileSystemEvent(val directory: String, val path: String?, val event: Int)

    companion object {
        private const val EVENT_DEBOUNCE_MS = 250L
        private const val EVENT_MAX_BATCH_DELAY_MS = 1_000L
        private const val WATCH_REFRESH_DEBOUNCE_MS = 100L
    }

    @Volatile private var active = false
    private var scope: CoroutineScope? = null
    private var localWatcher: LocalFileWatcher? = null
    private val subscriptions = mutableListOf<EventSubscription>()

    private val eventChannel = Channel<FileSystemEvent>(Channel.UNLIMITED)
    private val watchRefreshChannel = Channel<Unit>(Channel.CONFLATED)

    fun start() {
        if (active || !Settings.file_watching) return

        active = true
        drainChannels()
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope
        localWatcher = LocalFileWatcher(::onFileSystemEvent)

        subscribeEvents()
        newScope.launch { collectEvents() }
        newScope.launch { collectWatchRefreshes() }
        newScope.launch { fileTreeViewModel.fileListCache.collect { scheduleWatchRefresh() } }
        scheduleWatchRefresh()
    }

    fun stop() {
        if (!active) return

        active = false
        subscriptions.forEach { runCatching { it.unsubscribe() } }
        subscriptions.clear()
        scope?.cancel()
        scope = null
        localWatcher?.close()
        localWatcher = null
        drainChannels()
    }

    private fun drainChannels() {
        while (eventChannel.tryReceive().isSuccess) {
            // drain
        }
        while (watchRefreshChannel.tryReceive().isSuccess) {
            // drain
        }
    }

    private fun subscribeEvents() {
        subscriptions += Events.subscribe<DrawerEvent.TabAdded> { scheduleWatchRefresh() }
        subscriptions += Events.subscribe<DrawerEvent.TabRemoved> { scheduleWatchRefresh() }
        subscriptions += Events.subscribe<DrawerEvent.TabSelected> { scheduleWatchRefresh() }
        subscriptions += Events.subscribe<FileTreeEvent.Opened> { scheduleWatchRefresh() }
        subscriptions += Events.subscribe<FileTreeEvent.Closed> { scheduleWatchRefresh() }
        subscriptions += Events.subscribe<EditorTabEvent.Opened> { scheduleWatchRefresh() }
        subscriptions += Events.subscribe<EditorTabEvent.Closed> { scheduleWatchRefresh() }
        subscriptions += Events.subscribe<EditorTabEvent.Saved> { scheduleWatchRefresh() }
    }

    private fun onFileSystemEvent(directory: String, path: String?, event: Int) {
        if (!active) return
        eventChannel.trySend(FileSystemEvent(directory, path, event))
    }

    private fun scheduleWatchRefresh() {
        if (!active) return
        watchRefreshChannel.trySend(Unit)
    }

    private suspend fun collectWatchRefreshes() {
        for (ignored in watchRefreshChannel) {
            delay(WATCH_REFRESH_DEBOUNCE_MS)
            while (watchRefreshChannel.tryReceive().isSuccess) {
                // coalesce queued refresh requests
            }
            if (!active) return
            runCatching { updateWatches() }.onFailure { logError(it, "Failed to update file watchers") }
        }
    }

    private suspend fun collectEvents() {
        for (first in eventChannel) {
            if (!active) return

            val batch = mutableListOf(first)
            val deadline = SystemClock.uptimeMillis() + EVENT_MAX_BATCH_DELAY_MS
            while (true) {
                val remaining = minOf(EVENT_DEBOUNCE_MS, deadline - SystemClock.uptimeMillis())
                if (remaining <= 0) break
                val next = withTimeoutOrNull(remaining) { eventChannel.receive() } ?: break
                batch += next
            }

            if (!active) return
            runCatching { processBatch(batch) }.onFailure { logError(it, "Failed to process file system events") }
        }
    }

    private fun updateWatches() {
        val watcher = localWatcher ?: return
        watcher.setDirectories(computeWatchDirectories())
    }

    private fun computeWatchDirectories(): Set<String> {
        val directories = mutableSetOf<String>()

        val root = (drawerViewModel.currentDrawerTab as? FileTreeTab)?.root as? FileWrapper
        if (root != null && root.file.isDirectory) {
            val rootPath = root.file.absolutePath
            directories.add(rootPath)
            fileTreeViewModel.fileListCache.value.keys.forEach { key ->
                if (key is FileWrapper && key.file.isDirectory) {
                    val path = key.file.absolutePath
                    if (isPathWithin(path, rootPath)) {
                        directories.add(path)
                    }
                }
            }
        }

        mainViewModel.editorTabs.forEach { tab ->
            val file = tab.file as? FileWrapper ?: return@forEach
            val parent = file.file.parentFile ?: return@forEach
            if (parent.isDirectory) {
                directories.add(parent.absolutePath)
            }
        }

        return directories
    }

    private fun processBatch(events: List<FileSystemEvent>) {
        if (!Settings.file_watching) return
        val rootPath = ((drawerViewModel.currentDrawerTab as? FileTreeTab)?.root as? FileWrapper)?.file?.absolutePath
        val cachedDirectories = mutableMapOf<String, FileWrapper>()
        fileTreeViewModel.fileListCache.value.keys.forEach { key ->
            if (key is FileWrapper && key.file.isDirectory) {
                cachedDirectories[key.file.absolutePath] = key
            }
        }

        // Directory -> whether its cache should sync the search index (structural changes only).
        val treeDirsToRefresh = linkedMapOf<FileWrapper, Boolean>()
        val tabsToCheck = linkedSetOf<EditorTab>()
        val editorTabs = mainViewModel.editorTabs.toList()

        fun refreshTree(dir: FileWrapper, structural: Boolean) {
            treeDirsToRefresh[dir] = (treeDirsToRefresh[dir] ?: false) || structural
        }

        for (event in events) {
            val dirPath = event.directory
            val isSelf = event.event and LocalFileWatcher.SELF_EVENTS != 0
            val isStructural = event.event and LocalFileWatcher.STRUCTURAL_EVENTS != 0
            val isRemoval = event.event and LocalFileWatcher.REMOVED_EVENTS != 0
            val dirCached = cachedDirectories[dirPath]

            if (isSelf) {
                fileTreeViewModel.pruneCacheForPath(dirPath)
                val parentCached = File(dirPath).parent?.let { cachedDirectories[it] }
                if (parentCached != null) {
                    refreshTree(parentCached, structural = true)
                } else if (dirCached != null && dirPath == rootPath) {
                    refreshTree(dirCached, structural = true)
                }
            } else if (event.path != null) {
                val childPath = File(dirPath, event.path).absolutePath
                val hasCachedSubtree =
                    cachedDirectories.keys.any { it == childPath || it.startsWith(childPath + File.separator) }
                if (isStructural && hasCachedSubtree) {
                    fileTreeViewModel.pruneCacheForPath(childPath)
                }
                if (dirCached != null) {
                    refreshTree(dirCached, structural = isStructural)
                }
            } else if (dirCached != null) {
                refreshTree(dirCached, structural = false)
            }

            for (tab in editorTabs) {
                val file = tab.file as? FileWrapper ?: continue
                val filePath = file.file.absolutePath
                val parentPath = file.file.parentFile?.absolutePath
                val affected =
                    when {
                        parentPath == dirPath -> isSelf || event.path == null || event.path == file.file.name
                        event.path != null && isStructural && isRemoval ->
                            isPathWithin(filePath, File(dirPath, event.path).absolutePath)
                        else -> false
                    }
                if (affected) {
                    tabsToCheck.add(tab)
                }
            }
        }

        treeDirsToRefresh.forEach { (dir, structural) ->
            runCatching { fileTreeViewModel.updateCache(dir, syncSearchIndex = structural) }
                .onFailure { logError(it, "Failed to refresh file tree for ${dir.getAbsolutePath()}") }
        }

        val currentScope = scope
        if (currentScope != null) {
            tabsToCheck.forEach { tab ->
                currentScope.launch(Dispatchers.IO) {
                    runCatching { tab.refreshIfChangedOnDisk() }
                        .onFailure { logError(it, "Failed to refresh open file for ${tab.file?.getAbsolutePath()}") }
                }
            }
        }

        if (treeDirsToRefresh.isNotEmpty() || events.any { it.event and LocalFileWatcher.SELF_EVENTS != 0 }) {
            scheduleWatchRefresh()
        }
    }

    private fun isPathWithin(path: String, root: String): Boolean {
        if (path == root) return true
        val prefix = if (root.endsWith(File.separator)) root else root + File.separator
        return path.startsWith(prefix)
    }
}
