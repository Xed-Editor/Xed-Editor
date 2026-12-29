package com.rk.tabs.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.activities.main.MainActivity
import com.rk.activities.main.MainViewModel
import com.rk.activities.main.session.DiskState
import com.rk.activities.main.session.DocumentState
import com.rk.activities.main.session.DocumentStateDatabase
import com.rk.activities.main.session.EditorTabState
import com.rk.activities.main.session.TabState
import com.rk.activities.main.ui.searchViewModel
import com.rk.color.ColorPicker
import com.rk.components.SingleInputDialog
import com.rk.editor.intelligent.IntelligentFeatureRegistry
import com.rk.events.EditorTabEvent
import com.rk.events.Events
import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint
import com.rk.file.FileObject
import com.rk.file.FileSnapshot
import com.rk.file.FileTypeManager
import com.rk.lsp.LspConnector
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.search.EditorSearchPanel
import com.rk.search.FindingsDialog
import com.rk.settings.Settings
import com.rk.settings.editor.refreshEditorSettings
import com.rk.settings.support.handleSupport
import com.rk.tabs.base.Tab
import com.rk.utils.errorDialog
import com.rk.utils.hasBinaryChars
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.text.ContentIO
import java.nio.charset.Charset
import java.nio.file.Paths
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.ec4j.core.Cache.Caches
import org.ec4j.core.EditorConfigLoader
import org.ec4j.core.Resource
import org.ec4j.core.ResourcePath
import org.ec4j.core.ResourceProperties
import org.ec4j.core.ResourcePropertiesService
import org.ec4j.core.model.PropertyType

@OptIn(DelicateCoroutinesApi::class)
open class EditorTab(
    file: FileObject?,
    fileSnapshot: FileSnapshot?,
    override var projectRoot: FileObject?,
    projectSnapshot: FileSnapshot?,
    override var scopeRoot: FileObject? = null,
    val viewModel: MainViewModel,
    isReadOnly: Boolean = false,
    private val customTitle: String? = null,
    val fallbackExtension: String = "txt",
    initialContent: Content? = null,
    @Volatile private var diskState: DiskState? = null,
) : Tab() {

    private var _currentFile: FileObject? = file
    private var fileSnapshotJob: Job? = null

    /** Assigning a new target file refreshes [fileSnapshot] for it. */
    override var file: FileObject?
        get() = _currentFile
        set(value) {
            _currentFile = value
            refreshFileSnapshotAsync()
        }

    init {
        this.fileSnapshot = fileSnapshot
        this.projectSnapshot = projectSnapshot
    }

    @Volatile private var lastNotifiedDiskState: DiskState? = null

    var isReadOnly: Boolean = isReadOnly
        private set

    val isTemp: Boolean
        get() = file == null && !isReadOnly

    private var autoSaveJob: Job? = null
    private var activeTasks = mutableStateSetOf<String>()

    private var charset = Charset.forName(Settings.encoding)
    var lspConnector: LspConnector? = null

    override val icon: ImageVector
        get() = Icons.Outlined.Edit

    override val name: String
        get() = strings.editor.getString()

    override val floatPadding: Dp
        get() {
            val extraKeysPadding = if (Settings.split_extra_keys) 88.dp else 48.dp
            return if (Settings.show_extra_keys) extraKeysPadding else 0.dp
        }

    val scope = CoroutineScope(Dispatchers.Default)

    private fun refreshFileSnapshotAsync() {
        fileSnapshotJob?.cancel()
        fileSnapshotJob = scope.launch { super.invalidateSnapshot() }
    }

    override suspend fun invalidateSnapshot() {
        fileSnapshotJob?.cancel()
        super.invalidateSnapshot()
    }

    override var title by mutableStateOf(customTitle ?: fileSnapshot?.name ?: strings.temp_file.getString())

    private var parentPath by mutableStateOf<String?>(null)

    override val subtitle by derivedStateOf {
        val titleAlreadyExists = viewModel.visibleTabs.any { it.title == title && it != this@EditorTab }
        if (titleAlreadyExists) parentPath else null
    }

    val editorState by mutableStateOf(CodeEditorState(initialContent))

    override fun onTabAdded() {
        scope.launch(Dispatchers.Main) { restoreDocumentState() }
    }

    override fun onTabRemoved() {
        saveDocumentState()
        autoSaveJob?.cancel()
        scope.cancel()
        editorState.content = null
        editorState.editor.get()?.apply {
            setText("")
            release()
        }
        GlobalScope.launch(Dispatchers.IO) { lspConnector?.disconnect() }
    }

    override fun onTabSelected() {
        editorState.editor.get()?.apply {
            requestFocus()
            requestFocusFromTouch()
        }
    }

    override fun onTabUnselected() {
        editorState.editor.get()?.clearFocus()
    }

    override fun onDuplicate(tab: Tab) {
        if (tab is EditorTab) {
            scope.launch(Dispatchers.Main) {
                tab.editorState.contentLoaded.await()

                val newContent = tab.editorState.content
                if (newContent != null && !editorState.isDirty && newContent != editorState.content) {
                    editorState.updateLock.withLock {
                        editorState.content = newContent
                        editorState.editor.get()?.setText(newContent)
                        editorState.updateUndoRedo()
                        editorState.isDirty = false
                    }
                }
            }
        }
    }

    init {
        scope.launch {
            if (file != null) {
                require(fileSnapshot != null) { "Please supply a valid file snapshot on tab creation." }
            }

            val file = file
            if (file == null) {
                editorState.contentLoaded.complete(Unit)
                editorState.editable = !isReadOnly
                editorState.textmateScope = FileTypeManager.fromExtension(fallbackExtension).textmateScope
                return@launch
            }

            val parent = file.getParentFile()
            parentPath = parent?.getAbsolutePath()

            if (!file.exists() || !file.canRead()) return@launch
            if (!file.canWrite()) {
                this@EditorTab.isReadOnly = true
            }

            if (projectRoot == null) {
                projectRoot = parent
                this@EditorTab.projectSnapshot = parent?.snapshot()
            }

            editorState.editable = !isReadOnly && !Settings.read_only_default
            if (editorState.textmateScope == null) {
                editorState.textmateScope = FileTypeManager.fromFileName(file.getName()).textmateScope
            }

            loadEditorConfig()

            if (diskState == null) {
                diskState = readDiskState(file)
            }

            if (editorState.content == null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        withTask {
                            editorState.content = file.getInputStream().use { ContentIO.createFrom(it, charset) }

                            if (Settings.detect_bin_files && hasBinaryChars(editorState.content.toString())) {
                                editorState.editable = false
                                showNotice(BINARY_NOTICE_KEY) { id -> BinaryNotice(id) }
                            }
                        }
                    }
                        .onFailure { errorDialog(throwable = it) }
                }
            }
            editorState.contentLoaded.complete(Unit)
        }
    }

    companion object {
        private const val BINARY_NOTICE_KEY = "binary_file"
        private const val EDITORCONFIG_NOTICE_KEY = "editorconfig_changed"

        const val FORMAT_DOCUMENT_TASK_ID = "format_document"
        const val LAYOUT_BUSY_TASK_ID = "layout_busy"
        const val LSP_CONNECTING_TASK_ID = "connecting_lsp"
    }

    @Composable
    private fun BinaryNotice(id: String) {
        EditorNotice(
            stringResource(strings.binary_file_notice),
            actionButton = {
                IconButton(onClick = { removeNotice(id) }) {
                    Icon(
                        painter = painterResource(drawables.close),
                        contentDescription = stringResource(strings.close),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
        )
    }

    @Composable
    private fun EditorConfigNotice(id: String) {
        EditorNotice(
            text = stringResource(strings.editorconfig_changed),
            actionButton = {
                TextButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            save()
                            refreshEditorSettings()
                            removeNotice(id)
                        }
                    }
                ) {
                    Text(stringResource(strings.apply))
                }
            },
        )
    }

    @XedExtensionPoint
    fun showNotice(id: String, notice: @Composable (String) -> Unit) {
        if (editorState.notices.value.containsKey(id)) return
        editorState.addNotice(id, notice)
    }

    @XedExtensionPoint
    fun removeNotice(id: String) {
        editorState.removeNotice(id)
    }

    private val noticeDisposer = Disposer<String> { removeNotice(it) }

    @XedExtensionPoint
    fun showNotice(id: String, notice: @Composable (String) -> Unit, dm: DisposableManager) {
        showNotice(id, notice)
        dm.register(id, noticeDisposer)
    }

    @XedExtensionPoint
    fun removeNotice(id: String, dm: DisposableManager) {
        removeNotice(id)
        dm.unregister(id, noticeDisposer)
    }

    /** Refresh all normal editor settings and EditorConfig settings and apply them to the editor */
    suspend fun reapplyEditorSettings() {
        val editor = editorState.editor.get()
        editor?.apply {
            applySettings()

            if (file != null) {
                loadEditorConfig()
                editorState.editorConfigLoaded?.await()?.let { applySettings(it) }
            }

            val isTxtFile = file?.getName()?.endsWith(".txt") ?: (fallbackExtension == "txt")
            if (Settings.word_wrap_text && isTxtFile) {
                setWordwrap(true, true, true)
            }
        }
    }

    suspend fun loadEditorConfig() {
        val file = file
        if (!Settings.enable_editorconfig || file == null) {
            editorState.editorConfigLoaded = null
            return
        }

        val deferred = CompletableDeferred<ResourceProperties>()
        editorState.editorConfigLoaded = deferred

        withContext(Dispatchers.IO) {
            val cache = Caches.permanent()
            val loader = EditorConfigLoader.default_()
            val propService =
                ResourcePropertiesService.builder()
                    .apply {
                        cache(cache)
                        loader(loader)
                        file.getParentFile()?.getAbsolutePath()?.let {
                            rootDirectory(ResourcePath.ResourcePaths.ofPath(Paths.get(it), charset))
                        }
                    }
                    .build()
            val props =
                propService.queryProperties(Resource.Resources.ofPath(Paths.get(file.getAbsolutePath()), charset))
            deferred.complete(props)

            val editorConfigCharset = props.getValue(PropertyType.charset, null, false)
            editorConfigCharset?.let { charset = Charset.forName(it) }
        }
    }

    fun refresh() {
        val file = file ?: return
        autoSaveJob?.cancel()
        scope.launch(Dispatchers.IO) { saveMutex.withLock { reloadFromDiskNow(file, force = true) } }
    }

    private suspend fun readContentAndDiskState(file: FileObject): Pair<Content, DiskState>? {
        return withContext(Dispatchers.IO) {
            repeat(3) {
                val before = readDiskState(file) ?: return@withContext null
                val content =
                    runCatching { file.getInputStream().use { ContentIO.createFrom(it, charset) } }.getOrNull()
                        ?: return@withContext null
                val after = readDiskState(file) ?: return@withContext null
                if (before == after) {
                    return@withContext content to after
                }
            }
            null
        }
    }

    /**
     * Reads [file] and applies it to the editor. When [force] is false the buffer is only replaced while it still has
     * no local edits, so text typed while the file is being read is never overwritten.
     */
    private suspend fun reloadFromDiskNow(file: FileObject, force: Boolean): Boolean {
        if (!file.exists() || !file.canRead()) return false
        val (newContent, newDiskState) = readContentAndDiskState(file) ?: return false
        var reloaded = false
        withContext(Dispatchers.Main) {
            editorState.updateLock.withLock {
                if (!force && (editorState.isDirty || autoSaveJob?.isActive == true)) {
                    return@withLock
                }
                editorState.content = newContent
                editorState.editor.get()?.setText(newContent)
                editorState.updateUndoRedo()
                editorState.isDirty = false
                diskState = newDiskState
                lastNotifiedDiskState = null
                reloaded = true
            }
        }
        return reloaded
    }

    private suspend fun readDiskState(file: FileObject): DiskState? {
        return runCatching {
            DiskState(file.getAbsolutePath(), file.lastModified(), file.length())
        }
            .getOrNull()
    }

    /**
     * Whether the file on disk no longer matches the recorded [diskState]. Returns `false` whenever the check can't be
     * made reliably (no record, no mtime available, file was moved or renamed), so saving is never blocked by it.
     */
    private suspend fun hasChangedOnDisk(file: FileObject): Boolean {
        if (!Settings.detect_external_changes) return false
        val recorded = diskState ?: return false
        if (recorded.path != file.getAbsolutePath()) return false
        val current = readDiskState(file) ?: return false
        return current != recorded
    }

    /** Marks the tab dirty and prompts the user about an external change, at most once per distinct disk state. */
    private suspend fun markDirtyDiskConflict(currentDiskState: DiskState?) {
        if (currentDiskState != null && lastNotifiedDiskState == currentDiskState) return
        lastNotifiedDiskState = currentDiskState
        autoSaveJob?.cancel()
        withContext(Dispatchers.Main) {
            editorState.isDirty = true
            editorState.showDiskConflictDialog = true
        }
    }

    /**
     * Reloads this tab from disk when the file changed externally. A tab with no local edits is reloaded silently; a
     * tab with unsaved edits is left untouched and the user is asked whether to reload or overwrite the file.
     */
    suspend fun refreshIfChangedOnDisk() {
        val file = file ?: return
        if (isTemp || editorState.showDiskConflictDialog || !Settings.detect_external_changes) return
        editorState.contentRendered.await()
        if (isTemp || editorState.showDiskConflictDialog || !Settings.detect_external_changes) return
        if (!hasChangedOnDisk(file)) {
            lastNotifiedDiskState = null
            return
        }

        var refreshed = false
        saveMutex.withLock {
            if (editorState.showDiskConflictDialog) return@withLock
            if (!hasChangedOnDisk(file)) {
                lastNotifiedDiskState = null
                return@withLock
            }

            if (!file.exists() || !file.canRead()) return@withLock
            val currentDiskState = readDiskState(file)
            if (editorState.isDirty || autoSaveJob?.isActive == true) {
                markDirtyDiskConflict(currentDiskState)
                return@withLock
            }

            val reloaded = reloadFromDiskNow(file, force = false)
            if (reloaded) {
                refreshed = true
            } else if (editorState.isDirty || autoSaveJob?.isActive == true) {
                // The user started editing while the file was being read.
                markDirtyDiskConflict(readDiskState(file))
            }
        }

        if (refreshed) {
            Events.publish(EditorTabEvent.Refreshed(this))
        }
    }

    private fun reloadFromDisk() {
        editorState.showDiskConflictDialog = false
        autoSaveJob?.cancel()
        val file = file ?: return
        scope.launch(Dispatchers.IO) {
            val reloaded = saveMutex.withLock { reloadFromDiskNow(file, force = true) }
            if (reloaded) {
                Events.publish(EditorTabEvent.Refreshed(this@EditorTab))
            }
        }
    }

    private fun overwriteDisk() {
        editorState.showDiskConflictDialog = false
        val file = file ?: return
        scope.launch(Dispatchers.IO) {
            saveMutex.withLock {
                if (!write(checkConflict = false)) return@withLock
                searchViewModel.get()?.syncIndex(file)
                Events.publish(EditorTabEvent.Saved(this@EditorTab, file, false))
            }
        }
    }

    private val saveMutex = Mutex()

    /**
     * Writes the editor's content to [file].
     *
     * When [checkConflict] is true and the file was changed on disk since it was loaded or last saved, nothing is
     * written: the tab is marked dirty and the user is asked whether to reload, overwrite or cancel.
     *
     * @return `true` if the file was written.
     */
    private suspend fun write(checkConflict: Boolean = true): Boolean {
        val file = file ?: return false
        return withContext(Dispatchers.IO) {
            runCatching {
                    if (!file.canWrite()) {
                        errorDialog(strings.cant_write)
                        return@withContext false
                    }

                    if (checkConflict && hasChangedOnDisk(file)) {
                        val currentDiskState = readDiskState(file)
                        lastNotifiedDiskState = currentDiskState
                        withContext(Dispatchers.Main) {
                            editorState.isDirty = true
                            editorState.showDiskConflictDialog = true
                        }
                        return@withContext false
                    }

                    val editor = editorState.editor.get() ?: return@runCatching false
                    val content = editor.text.toString()
                    val normalizedContent = editor.lineEnding.applyOn(content)
                    withContext(NonCancellable) {
                        file.writeText(normalizedContent, charset)
                        editorState.isDirty = false
                        diskState = readDiskState(file)
                        lastNotifiedDiskState = null
                    }
                    lspConnector?.notifySave()
                    true
                }
                .onFailure { errorDialog(throwable = it) }
                .getOrDefault(false)
        }
    }

    suspend fun quickSave() = saveMutex.withLock {
        if (isReadOnly) return@withLock
        if (isTemp) return@withLock
        val file = file ?: return@withLock

        if (!write()) return@withLock

        searchViewModel.get()?.syncIndex(file)
        Events.publish(EditorTabEvent.Saved(this, file, true))
    }

    fun saveAs() {
        val extension = FileTypeManager.fromScope(editorState.textmateScope).extensions.firstOrNull() ?: "txt"
        val defaultName = fileSnapshot?.name ?: "$title.$extension"

        MainActivity.instance?.apply {
            fileManager.createNewFile(mimeType = "*/*", title = defaultName) {
                if (it != null) {
                    this@EditorTab.file = it

                    scope.launch {
                        title = it.getName()
                        editorState.textmateScope = FileTypeManager.fromFileName(it.getName()).textmateScope

                        // The user explicitly picked this destination, so there is nothing to protect on it
                        if (!write(checkConflict = false)) return@launch
                        searchViewModel.get()?.syncIndex(it)
                        Events.publish(EditorTabEvent.Saved(this@EditorTab, it, false))
                    }
                }
            }
        }
    }

    suspend fun save() = saveMutex.withLock {
        if (isReadOnly) return@withLock
        val editor = editorState.editor.get()
        if (Settings.format_on_save && editor != null && !editor.isFormatting && editor.hasFormatter()) {
            val deferred = CompletableDeferred<Boolean>()
            editorState.formatDeferred = deferred

            registerTask(FORMAT_DOCUMENT_TASK_ID)
            editor.formatCodeAsync()
            withTimeoutOrNull(10.seconds) { deferred.await() }
            unregisterTask(FORMAT_DOCUMENT_TASK_ID)
        }

        if (isTemp) {
            withContext(Dispatchers.Main) { saveAs() }
            return@withLock
        }
        val file = file ?: return@withLock

        if (!write()) return@withLock

        searchViewModel.get()?.syncIndex(file)
        Events.publish(EditorTabEvent.Saved(this, file, false))

        Settings.saves += 1
        MainActivity.instance?.handleSupport()
    }

    @XedExtensionPoint
    suspend fun withTask(block: suspend () -> Unit) {
        val uniqueId = UUID.randomUUID().toString()

        registerTask(uniqueId)
        try {
            block()
        } finally {
            unregisterTask(uniqueId)
        }
    }

    @XedExtensionPoint
    fun registerTask(id: String) {
        activeTasks.add(id)
    }

    @XedExtensionPoint
    fun unregisterTask(id: String) {
        activeTasks.remove(id)
    }

    private val taskDisposer = Disposer<String> { unregisterTask(it) }

    @XedExtensionPoint
    fun registerTask(id: String, dm: DisposableManager) {
        registerTask(id)
        dm.register(id, taskDisposer)
    }

    @XedExtensionPoint
    fun unregisterTask(id: String, dm: DisposableManager) {
        unregisterTask(id)
        dm.unregister(id, taskDisposer)
    }

    fun isTaskInProcess() = activeTasks.isNotEmpty()

    @Composable
    override fun Content() {
        key(refreshKey) {
            LaunchedEffect(editorState.editable) { editorState.editor.get()?.editable = editorState.editable }

            Column {
                if (editorState.showDiskConflictDialog) {
                    DiskConflictDialog(
                        fileName = fileSnapshot?.name ?: title,
                        onReload = ::reloadFromDisk,
                        onOverwrite = ::overwriteDisk,
                        onCancel = { editorState.showDiskConflictDialog = false },
                    )
                }

                if (editorState.showFindingsDialog) {
                    FindingsDialog(
                        title = editorState.findingsTitle,
                        codeItems = editorState.findingsItems,
                        description = editorState.findingsDescription,
                        onFinish = { editorState.showFindingsDialog = false },
                    )
                }

                if (editorState.showRenameDialog) {
                    SingleInputDialog(
                        title = stringResource(strings.rename_symbol),
                        inputLabel = stringResource(strings.new_name),
                        inputValue = editorState.renameValue,
                        errorMessage = editorState.renameError,
                        confirmEnabled = editorState.renameValue.isNotBlank(),
                        onInputValueChange = {
                            editorState.renameValue = it
                            editorState.renameError = null
                            if (editorState.renameValue.isBlank()) {
                                editorState.renameError = strings.name_empty_err.getString()
                            }
                        },
                        onConfirm = { editorState.renameConfirm?.let { it(editorState.renameValue) } },
                        onFinish = {
                            editorState.renameValue = ""
                            editorState.renameError = null
                            editorState.renameConfirm = null
                            editorState.showRenameDialog = false
                        },
                    )
                }

                if (editorState.showJumpToLineDialog) {
                    SingleInputDialog(
                        title = stringResource(strings.jump_to_line),
                        inputLabel = stringResource(strings.line_number),
                        inputValue = editorState.jumpToLineValue,
                        errorMessage = editorState.jumpToLineError,
                        confirmEnabled = editorState.jumpToLineValue.isNotBlank(),
                        onInputValueChange = {
                            val editor = editorState.editor.get()
                            val lastLine = editor?.lineCount ?: 0

                            editorState.jumpToLineValue = it
                            editorState.jumpToLineError = null

                            val parts = it.split(":")

                            val line = parts.getOrNull(0)?.toIntOrNull()
                            val column = parts.getOrNull(1)?.toIntOrNull()

                            when {
                                line == null -> {
                                    editorState.jumpToLineError = strings.value_invalid.getString()
                                }

                                column == null && parts.size > 1 -> {
                                    editorState.jumpToLineError = strings.value_invalid.getString()
                                }

                                parts.size > 2 -> {
                                    editorState.jumpToLineError = strings.value_invalid.getString()
                                }

                                line < 0 -> {
                                    editorState.jumpToLineError = strings.value_invalid.getString()
                                }

                                column != null && column < 0 -> {
                                    editorState.jumpToLineError = strings.value_invalid.getString()
                                }
                            }
                        },
                        onConfirm = {
                            val editor = editorState.editor.get() ?: return@SingleInputDialog
                            val parts = editorState.jumpToLineValue.split(":")

                            val line =
                                parts.getOrNull(0)?.toIntOrNull()?.minus(1)?.coerceIn(0, editor.text.lineCount - 1) ?: 0
                            val maxColumn = editor.text.getColumnCount(line)
                            val column = parts.getOrNull(1)?.toIntOrNull()?.minus(1)?.coerceIn(0, maxColumn) ?: 0

                            editor.setSelection(line, column)
                        },
                        onFinish = {
                            editorState.jumpToLineValue = ""
                            editorState.jumpToLineError = null
                            editorState.showJumpToLineDialog = false
                        },
                    )
                }

                Column(modifier = Modifier.animateContentSize()) {
                    EditorSearchPanel(editorState = editorState)
                    if (editorState.isSearching) {
                        HorizontalDivider()
                    }

                    AnimatedVisibility(visible = isTaskInProcess()) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    editorState.notices.collectAsStateWithLifecycle().value.forEach { (id, notice) -> notice(id) }
                }

                val fileExtension = fileSnapshot?.extension ?: fallbackExtension
                val intelligentFeatures =
                    IntelligentFeatureRegistry.allFeatures.filter { feature ->
                        feature.supportedExtensions.contains(fileExtension) && feature.isEnabled()
                    }

                CodeEditor(
                    modifier = Modifier.weight(1f),
                    intelligentFeatures = intelligentFeatures,
                    onTextChange = {
                        if (Settings.auto_save && !isTemp && file != null) {
                            autoSaveJob?.cancel()
                            autoSaveJob =
                                scope.launch(Dispatchers.IO) {
                                    delay(Settings.auto_save_delay.milliseconds)
                                    quickSave()
                                }
                        } else {
                            editorState.isDirty = true
                        }

                        if (fileSnapshot?.name == ".editorconfig" && Settings.enable_editorconfig) {
                            showNotice(EDITORCONFIG_NOTICE_KEY) { id -> EditorConfigNotice(id) }
                        }
                    },
                )

                val showColorPicker = editorState.showColorPicker
                if (showColorPicker != null) {
                    ColorPicker(
                        initialColor = showColorPicker.first,
                        initialFormat = showColorPicker.second,
                        onApply = {
                            val textRange = editorState.colorPickerRange ?: return@ColorPicker
                            val editor = editorState.editor.get() ?: return@ColorPicker
                            editor.text.replace(
                                textRange.start.line,
                                textRange.start.column,
                                textRange.end.line,
                                textRange.end.column,
                                it,
                            )
                        },
                    ) {
                        editorState.showColorPicker = null
                    }
                }

                if (Settings.show_extra_keys) {
                    ExtraKeys(editorTab = this@EditorTab)
                }

                LaunchedEffect(
                    editorState.textmateScope,
                    refreshKey,
                    LocalConfiguration.current,
                    LocalContext.current,
                    MaterialTheme.colorScheme,
                ) {
                    applyHighlightingAndConnectLSP()
                }
            }
        }
    }

    override fun getState(): TabState? {
        saveDocumentState()
        val editor = editorState.editor.get() ?: return null
        return EditorTabState(
            fileObject = file,
            projectRoot = projectRoot,
            scopeRoot = scopeRoot,
            content =
                when {
                    file == null -> editor.text.toString()
                    editorState.isDirty -> editor.text.toString()
                    else -> null
                },
            isDirty = editorState.isDirty,
            isReadOnly = isReadOnly,
            customTitle = customTitle,
            fallbackExtension = fallbackExtension,
            diskState = diskState,
        )
    }

    private suspend fun restoreDocumentState() {
        val file = file ?: return
        editorState.contentRendered.await()
        val editor = editorState.editor.get() ?: return

        val db = DocumentStateDatabase.getDatabase(MainActivity.instance!!)
        val state = db.documentStateDao().getState(file.getAbsolutePath())
        if (state != null) {
            val maxLine = editor.text.lineCount - 1
            val lineLeft = state.cursorLineLeft.coerceAtMost(maxLine)
            val lineRight = state.cursorLineRight.coerceAtMost(maxLine)

            val maxColumnLeft = editor.text.getColumnCount(lineLeft)
            val maxColumnRight = editor.text.getColumnCount(lineRight)
            val columnLeft = state.cursorColumnLeft.coerceAtMost(maxColumnLeft)
            val columnRight = state.cursorColumnRight.coerceAtMost(maxColumnRight)

            editor.setSelectionRegion(lineLeft, columnLeft, lineRight, columnRight)
            editor.scroller.startScroll(state.scrollX, state.scrollY, 0, 0)
        }
    }

    private fun saveDocumentState() {
        val file = file ?: return
        val editor = editorState.editor.get() ?: return
        val path = file.getAbsolutePath()
        val cursor = editor.cursor
        val scrollX = editor.scrollX
        val scrollY = editor.scrollY

        val state =
            DocumentState(
                path = path,
                cursorLineLeft = cursor.leftLine,
                cursorColumnLeft = cursor.leftColumn,
                cursorLineRight = cursor.rightLine,
                cursorColumnRight = cursor.rightColumn,
                scrollX = scrollX,
                scrollY = scrollY,
                lastOpened = System.currentTimeMillis(),
            )

        GlobalScope.launch(Dispatchers.IO) {
            val db = DocumentStateDatabase.getDatabase(MainActivity.instance!!)
            db.documentStateDao().insertState(state)
        }
    }

    @Composable
    override fun RowScope.Actions() {
        EditorToolbarActions(viewModel = viewModel)
    }

    override val showGlobalActions: Boolean = false

    override fun hashCode(): Int {
        return file?.hashCode() ?: customTitle?.hashCode() ?: super.hashCode()
    }

    override fun equals(other: Any?): Boolean {
        if (other !is EditorTab) {
            return false
        }

        return if (file != null && other.file != null) {
            other.file == file
        } else if (file == null && other.file == null) {
            customTitle == other.customTitle
        } else {
            false
        }
    }

    override fun toString(): String {
        return "[EditorTab] ${file?.getAbsolutePath() ?: customTitle}"
    }
}
