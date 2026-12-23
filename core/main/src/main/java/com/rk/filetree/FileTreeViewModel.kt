package com.rk.filetree

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rk.activities.main.MainActivity
import com.rk.activities.main.ui.searchViewModel
import com.rk.events.Events
import com.rk.events.FileTreeEvent
import com.rk.extension.api.XedExtensionPoint
import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.file.FileWrapper
import com.rk.file.ZipFileObject
import com.rk.file.getAppropriateName
import com.rk.file.isZip
import com.rk.search.utils.GlobExcluder
import com.rk.settings.Settings
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Turns a [FileObject] into its file tree node representation. */
suspend fun FileObject.toFileTreeNode(): FileTreeNode {
    return FileTreeNode(
        file = this,
        fileSnapshot = this.snapshot(),
        isFile = isFile(),
        isExpandable = isDirectory() || isZip(),
        name = getAppropriateName(),
    )
}

/** Turns a [FileEntry] into its file tree node representation. */
fun FileEntry.toFileTreeNode(): FileTreeNode {
    return FileTreeNode(
        file = file,
        fileSnapshot = snapshot,
        isFile = snapshot.isFile,
        isExpandable = snapshot.isDirectory || snapshot.isZip(),
        name = snapshot.getAppropriateName(),
    )
}

class FileTreeViewModel : ViewModel() {
    // File option dialogs
    private val _showRenameDialog = MutableStateFlow(false)
    val showRenameDialog = _showRenameDialog.asStateFlow()

    private val _renameFileEntry = MutableStateFlow<FileEntry?>(null)
    val renameFileEntry = _renameFileEntry.asStateFlow()

    private val _renameValue = MutableStateFlow("")
    val renameValue = _renameValue.asStateFlow()

    private val _renameError = MutableStateFlow<String?>(null)
    val renameError = _renameError.asStateFlow()

    private val _showDeleteConfirmation = MutableStateFlow(false)
    val showDeleteConfirmation = _showDeleteConfirmation.asStateFlow()

    private val _deleteFiles = MutableStateFlow<List<FileEntry>?>(null)
    val deleteFiles = _deleteFiles.asStateFlow()

    private val _deleteRoot = MutableStateFlow<FileEntry?>(null)
    val deleteRoot = _deleteRoot.asStateFlow()

    private val _showPropertiesDialog = MutableStateFlow(false)
    val showPropertiesDialog = _showPropertiesDialog.asStateFlow()

    private val _propertyFile = MutableStateFlow<FileEntry?>(null)
    val propertyFile = _propertyFile.asStateFlow()

    private val _isCreateFile = MutableStateFlow(true)
    val isCreateFile = _isCreateFile.asStateFlow()

    private val _createValue = MutableStateFlow("")
    val createValue = _createValue.asStateFlow()

    private val _createError = MutableStateFlow<String?>(null)
    val createError = _createError.asStateFlow()

    private val _showCreateDialog = MutableStateFlow(false)
    val showCreateDialog = _showCreateDialog.asStateFlow()

    private val _createParentFile = MutableStateFlow<FileEntry?>(null)
    val createParentFile = _createParentFile.asStateFlow()

    private val _createRoot = MutableStateFlow<FileEntry?>(null)
    val createRoot = _createRoot.asStateFlow()

    private val _showCloseProjectConfirmation = MutableStateFlow(false)
    val showCloseProjectConfirmation = _showCloseProjectConfirmation.asStateFlow()

    private val _projectConfirmationRoot = MutableStateFlow<FileEntry?>(null)
    val projectConfirmationRoot = _projectConfirmationRoot.asStateFlow()

    fun setRenameValue(value: String) {
        _renameValue.value = value
    }

    fun setRenameError(value: String?) {
        _renameError.value = value
    }

    fun setCreateValue(value: String) {
        _createValue.value = value
    }

    fun setCreateError(value: String?) {
        _createError.value = value
    }

    fun setSortMode(value: SortMode) {
        _sortMode.value = value
    }

    fun showRenameDialog(fileEntry: FileEntry) {
        _showRenameDialog.value = true
        _renameValue.value = fileEntry.snapshot.name
        _renameFileEntry.value = fileEntry
    }

    fun closeRenameDialog() {
        _showRenameDialog.value = false
        _renameValue.value = ""
        _renameError.value = null
        _renameFileEntry.value = null
    }

    fun showDeleteConfirmation(files: List<FileEntry>, root: FileEntry?) {
        _showDeleteConfirmation.value = true
        _deleteFiles.value = files
        _deleteRoot.value = root
    }

    fun closeDeleteConfirmation() {
        _showDeleteConfirmation.value = false
        _deleteFiles.value = null
        _deleteRoot.value = null
    }

    fun showPropertiesDialog(fileEntry: FileEntry) {
        _showPropertiesDialog.value = true
        _propertyFile.value = fileEntry
    }

    fun closePropertiesDialog() {
        _showPropertiesDialog.value = false
        _propertyFile.value = null
    }

    fun showCreateDialog(isCreateFile: Boolean, parentEntry: FileEntry, rootEntry: FileEntry?) {
        _isCreateFile.value = isCreateFile
        _showCreateDialog.value = true
        _createParentFile.value = parentEntry
        _createRoot.value = rootEntry
    }

    fun closeCreateDialog() {
        _showCreateDialog.value = false
        _createError.value = null
        _createParentFile.value = null
        _createRoot.value = null
    }

    fun showCloseProjectConfirmation(rootEntry: FileEntry) {
        _showCloseProjectConfirmation.value = true
        _projectConfirmationRoot.value = rootEntry
    }

    fun closeCloseProjectConfirmation() {
        _showCloseProjectConfirmation.value = false
        _projectConfirmationRoot.value = null
    }

    // File tree
    private val _sortMode = MutableStateFlow(SortMode.entries[Settings.sort_mode])
    val sortMode = _sortMode.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    private val _selectedFiles = MutableStateFlow<Map<FileObject, List<FileEntry>>>(emptyMap())
    val selectedFiles = _selectedFiles.asStateFlow()

    private val _focusedFile = MutableStateFlow<Map<FileObject, FileEntry>>(emptyMap())
    val focusedFile = _focusedFile.asStateFlow()

    private val _fileListCache = MutableStateFlow<Map<FileObject, List<FileTreeNode>>>(emptyMap())
    val fileListCache = _fileListCache.asStateFlow()

    private val _expandedNodes = MutableStateFlow<Map<FileObject, Set<FileObject>>>(emptyMap())
    val expandedNodes = _expandedNodes.asStateFlow()

    private val _collapsedNameCache = MutableStateFlow<Map<FileObject, String>>(emptyMap())
    val collapsedNameCache = _collapsedNameCache.asStateFlow()

    private val _fileOperationsCount = MutableStateFlow(0)
    val fileOperationsCount = _fileOperationsCount.asStateFlow()

    private val excluder: GlobExcluder
        get() = GlobExcluder(Settings.excluded_files_drawer)

    fun getExpandedNodes(projectRoot: FileObject): Set<FileObject> {
        return _expandedNodes.value[projectRoot] ?: emptySet()
    }

    fun setExpandedNodes(projectRoot: FileObject, expandedNodes: Set<FileObject>) {
        if (expandedNodes.isEmpty()) return
        _expandedNodes.update { current ->
            current + (projectRoot to (current[projectRoot]?.plus(expandedNodes) ?: expandedNodes))
        }
    }

    fun toggleSelection(projectRoot: FileObject, fileEntry: FileEntry) {
        if (isFileSelected(projectRoot, fileEntry)) {
            unselectFile(projectRoot, fileEntry)
        } else {
            selectFile(projectRoot, fileEntry)
        }
        viewModelScope.launch {
            Events.publish(FileTreeEvent.SelectionChanged(projectRoot, getSelectedFiles(projectRoot).map { it.file }))
        }
    }

    fun selectFile(projectRoot: FileObject, fileEntry: FileEntry) {
        _selectedFiles.update { map ->
            val current = map[projectRoot] ?: emptyList()
            if (current.any { it.file == fileEntry.file }) {
                map
            } else {
                map + (projectRoot to current + fileEntry)
            }
        }
    }

    fun unselectFile(projectRoot: FileObject, fileEntry: FileEntry) {
        _selectedFiles.update { map ->
            val newList = (map[projectRoot] ?: emptyList()).filterNot { it.file == fileEntry.file }
            if (newList.isEmpty()) map - projectRoot else map + (projectRoot to newList)
        }
    }

    fun unselectAllFiles(projectRoot: FileObject) {
        _selectedFiles.update { it - projectRoot }
        viewModelScope.launch { Events.publish(FileTreeEvent.SelectionChanged(projectRoot, emptyList())) }
    }

    fun isFileSelected(projectRoot: FileObject, fileEntry: FileEntry): Boolean {
        return _selectedFiles.value[projectRoot]?.any { it.file == fileEntry.file } == true
    }

    fun isAnyFileSelected(projectRoot: FileObject): Boolean {
        return _selectedFiles.value[projectRoot]?.isNotEmpty() == true
    }

    fun getSelectionCount(projectRoot: FileObject): Int {
        return _selectedFiles.value[projectRoot]?.size ?: 0
    }

    fun getSelectedFiles(projectRoot: FileObject): List<FileEntry> {
        return _selectedFiles.value[projectRoot] ?: emptyList()
    }

    @XedExtensionPoint
    suspend fun withFileOperation(block: suspend () -> Unit) {
        registerFileOperation()
        try {
            block()
        } finally {
            unregisterFileOperation()
        }
    }

    private fun registerFileOperation() {
        _fileOperationsCount.update { it + 1 }
    }

    private fun unregisterFileOperation() {
        _fileOperationsCount.update { if (it > 0) it - 1 else it }
    }

    fun isFileOperationInProgress(): Boolean {
        return _fileOperationsCount.value > 0
    }

    private val _cutNodes = MutableStateFlow<List<FileEntry>>(emptyList())
    val cutNodes = _cutNodes.asStateFlow()

    // File -> Error severity (see DiagnosticRegion.java)
    private val _diagnosedNodes = MutableStateFlow<Map<FileObject, Int>>(emptyMap())
    val diagnosedNodes = _diagnosedNodes.asStateFlow()

    // Track loading states to avoid showing spinners incorrectly
    private val _loadingStates = MutableStateFlow<Map<FileObject, Boolean>>(emptyMap())
    val loadingStates = _loadingStates.asStateFlow()

    fun isNodeExpanded(projectRoot: FileObject, fileObject: FileObject): Boolean =
        _expandedNodes.value[projectRoot]?.contains(fileObject) ?: false

    fun isNodeLoading(fileObject: FileObject): Boolean = _loadingStates.value[fileObject] == true

    fun isNodeCut(fileObject: FileObject): Boolean = _cutNodes.value.any { it.file == fileObject }

    fun isNodeCut(fileEntry: FileEntry): Boolean = isNodeCut(fileEntry.file)

    fun markNodeAsCut(fileEntry: FileEntry) {
        _cutNodes.update { nodes -> if (nodes.any { it.file == fileEntry.file }) nodes else nodes + fileEntry }
    }

    fun unmarkNodeAsCut(fileObject: FileObject) {
        _cutNodes.update { nodes -> nodes.filterNot { it.file == fileObject } }
    }

    fun unmarkNodeAsCut(fileEntry: FileEntry) = unmarkNodeAsCut(fileEntry.file)

    fun diagnoseNode(fileObject: FileObject, severity: Int) {
        _diagnosedNodes.update { it + (fileObject to severity) }
    }

    fun undiagnoseNode(fileObject: FileObject) {
        _diagnosedNodes.update { it - fileObject }
    }

    fun getNodeSeverity(fileObject: FileObject): Int {
        return _diagnosedNodes.value[fileObject] ?: -1
    }

    fun toggleNodeExpansion(projectRoot: FileObject, fileObject: FileObject) {
        val wasExpanded = isNodeExpanded(projectRoot, fileObject)
        if (wasExpanded) {
            collapseFile(projectRoot, fileObject)
        } else {
            expandFile(projectRoot, fileObject)
        }
    }

    private fun collapseFile(projectRoot: FileObject, fileObject: FileObject) {
        _expandedNodes.update { map ->
            val newSet = (map[projectRoot] ?: emptySet()) - fileObject
            if (newSet.isEmpty()) map - projectRoot else map + (projectRoot to newSet)
        }
        viewModelScope.launch { Events.publish(FileTreeEvent.NodeCollapsed(projectRoot, fileObject)) }
    }

    private fun expandFile(projectRoot: FileObject, fileObject: FileObject) {
        _expandedNodes.update { map -> map + (projectRoot to ((map[projectRoot] ?: emptySet()) + fileObject)) }

        // If we're expanding and haven't loaded yet, trigger a load
        if (!_fileListCache.value.containsKey(fileObject)) {
            _loadingStates.update { it + (fileObject to true) }
        }
        viewModelScope.launch { Events.publish(FileTreeEvent.NodeExpanded(projectRoot, fileObject)) }
    }

    fun getCollapsedName(node: FileTreeNode): String {
        return _collapsedNameCache.value[node.file] ?: node.name
    }

    suspend fun collapseNode(projectFile: FileObject, node: FileTreeNode): FileTreeNode {
        var currentNode = node
        var collapsedName = node.name
        while (true) {
            expandFile(projectFile, currentNode.file)
            loadChildrenForNodeSynchronous(currentNode)
            val children = getNodeChildren(currentNode)
            if (children.size != 1) {
                break
            }
            val child = children.first()
            if (!child.isExpandable) {
                break
            }
            collapsedName += "/${child.name}"
            currentNode = child
        }
        _collapsedNameCache.update { it + (node.file to collapsedName) }
        return currentNode
    }

    fun updateCache(parent: FileObject, syncSearchIndex: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!parent.isDirectory() && !parent.isZip()) {
                return@launch
            }
            if (syncSearchIndex) {
                searchViewModel.get()?.syncIndex(parent)
            }

            withContext(Dispatchers.Main) {
                Events.publish(FileTreeEvent.TreeSynchronized(parent))
                MainActivity.instance
                    ?.drawerViewModel
                    ?.drawerTabs
                    ?.value
                    ?.filterIsInstance<FileTreeTab>()
                    ?.find { it.root == parent }
                    ?.let { tab -> launch { tab.invalidateSnapshot() } }
            }

            _collapsedNameCache.update { it - parent }
            _loadingStates.update { it + (parent to true) } // Mark as loading
            loadAndCacheChildren(parent)
        }
    }

    /**
     * Drops cached tree state for [path] and everything below it. Used when the file system reports that a directory
     * was deleted or moved away, so a directory later recreated at the same path is loaded fresh instead of showing
     * stale children.
     */
    fun pruneCacheForPath(path: String) {
        val prefix = if (path.endsWith(File.separator)) path else path + File.separator
        fun affects(file: FileObject?): Boolean =
            file is FileWrapper && file.getAbsolutePath().let { it == path || it.startsWith(prefix) }

        _fileListCache.update { cache -> cache.filterKeys { !affects(it) } }
        _collapsedNameCache.update { cache -> cache.filterKeys { !affects(it) } }
        _loadingStates.update { states -> states.filterKeys { !affects(it) } }
        _diagnosedNodes.update { nodes -> nodes.filterKeys { !affects(it) } }
        _cutNodes.update { nodes -> nodes.filterNot { affects(it.file) } }
        _selectedFiles.update { selections ->
            selections.mapValues { (_, files) -> files.filterNot { affects(it.file) } }.filterValues { it.isNotEmpty() }
        }
        _expandedNodes.update { expanded ->
            expanded.mapValues { (_, nodes) -> nodes.filterNot { affects(it) }.toSet() }
        }
    }

    fun isFileFocused(projectFile: FileEntry, fileEntry: FileEntry) =
        _focusedFile.value[projectFile.file]?.file == fileEntry.file

    suspend fun goToFolder(projectFile: FileEntry, fileEntry: FileEntry) {
        _focusedFile.update { it + (projectFile.file to fileEntry) }
        viewModelScope.launch {
            Events.publish(FileTreeEvent.Focused(projectFile.file, fileEntry.file))
            delay(1000.milliseconds)
            _focusedFile.update { it - projectFile.file }
        }

        var currentFile: FileObject? = fileEntry.file
        while (currentFile != null && currentFile != projectFile.file) {
            expandFile(projectFile.file, currentFile)

            // If we're expanding and haven't loaded yet, trigger a load
            if (!_fileListCache.value.containsKey(currentFile)) {
                _loadingStates.update { it + (currentFile to true) }
            }

            currentFile = currentFile.getParentFile()
        }

        expandFile(projectFile.file, projectFile.file)
    }

    suspend fun refreshEverything(wasPulled: Boolean = false) =
        withContext(Dispatchers.IO) {
            if (wasPulled) _isRefreshing.value = true
            _fileListCache.value.keys.toList().forEach { updateCache(it) }
            withContext(Dispatchers.Main) {
                MainActivity.instance?.drawerViewModel?.drawerTabs?.value?.filterIsInstance<FileTreeTab>()?.forEach {
                    tab ->
                    launch { tab.invalidateSnapshot() }
                }
            }
            _isRefreshing.value = false
        }

    fun getNodeChildren(node: FileTreeNode): List<FileTreeNode> {
        return _fileListCache.value[node.file] ?: emptyList()
    }

    fun loadChildrenForNode(node: FileTreeNode) {
        // If already in cache, don't reload
        val file = node.file
        if (_fileListCache.value.containsKey(file)) {
            _loadingStates.update { it + (file to false) }
            return
        }

        // Set loading state
        _loadingStates.update { it + (file to true) }

        viewModelScope.launch(Dispatchers.IO) { loadAndCacheChildren(file) }
    }

    suspend fun loadChildrenForNodeSynchronous(node: FileTreeNode) {
        // If already in cache, don't reload
        val file = node.file
        if (_fileListCache.value.containsKey(file)) {
            _loadingStates.update { it + (file to false) }
            return
        }

        // Set loading state
        _loadingStates.update { it + (file to true) }

        loadAndCacheChildren(file)
    }

    private suspend fun loadAndCacheChildren(file: FileObject) {
        try {
            // Safely access file listing
            val fileList =
                try {
                    val effectiveFile = toZipAwareFile(file)
                    effectiveFile.listFiles()
                } catch (_: Exception) {
                    _loadingStates.update { it + (file to false) }
                    return
                }

            // Process files
            val sortedFiles = sortAndFilterFiles(fileList)

            _fileListCache.update { it + (file to sortedFiles) }
            viewModelScope.launch { clearLoadingState(file) }
        } catch (_: Exception) {
            _loadingStates.update { it + (file to false) }
        }
    }

    private suspend fun toZipAwareFile(file: FileObject): FileObject {
        val effectiveFile =
            if (file !is ZipFileObject && file.isZip()) {
                ZipFileObject(file, "")
            } else {
                file
            }
        return effectiveFile
    }

    private suspend fun clearLoadingState(file: FileObject) {
        // Use delay to avoid flickering
        delay(300.milliseconds)
        _loadingStates.update { it + (file to false) }
    }

    private suspend fun calculateFileSizes(fileObjects: List<FileObject>): Map<FileObject, Long> {
        val fileSizes = mutableMapOf<FileObject, Long>()
        if (sortMode.value != SortMode.SORT_BY_SIZE) return fileSizes

        fileObjects.forEach { file ->
            if (!file.isDirectory()) {
                fileSizes[file] = file.length()
            }
        }
        return fileSizes
    }

    private suspend fun calculateLastModifiedDates(fileObjects: List<FileObject>): Map<FileObject, Long> {
        if (sortMode.value != SortMode.SORT_BY_DATE) return emptyMap()

        return fileObjects.associateWith { it.lastModified() ?: 0L }
    }

    private suspend fun sortAndFilterFiles(fileObjects: List<FileObject>): List<FileTreeNode> {
        val fileSizes = calculateFileSizes(fileObjects)
        val lastModifiedDates = calculateLastModifiedDates(fileObjects)
        val nameMap = fileObjects.associateWith { it.getName().lowercase() }
        val isDirMap = fileObjects.associateWith { it.isDirectory() }

        return fileObjects
            .sortedWith(
                compareBy<FileObject> { !(isDirMap[it] ?: false) }
                    .thenComparator { f1, f2 ->
                        when (sortMode.value) {
                            SortMode.SORT_BY_NAME -> (nameMap[f1] ?: "").compareTo(nameMap[f2] ?: "") // A -> Z
                            SortMode.SORT_BY_SIZE ->
                                (fileSizes[f2] ?: 0L).compareTo(fileSizes[f1] ?: 0L) // Biggest first
                            SortMode.SORT_BY_DATE ->
                                (lastModifiedDates[f2] ?: 0L).compareTo(lastModifiedDates[f1] ?: 0L) // Newest first
                        }
                    }
            )
            .filter { !excluder.isExcluded(it.getAbsolutePath()) }
            .mapNotNull { runCatching { it.toFileTreeNode() }.getOrNull() }
    }
}
