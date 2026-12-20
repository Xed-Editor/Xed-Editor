package com.rk.filetree

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.lifecycle.viewModelScope
import com.rk.activities.main.MainActivity
import com.rk.drawer.DrawerViewModel
import com.rk.extension.api.IntentHandleRegistry
import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.file.FileOperations
import com.rk.file.FileWrapper
import com.rk.file.UriWrapper
import com.rk.file.isXedPackage
import com.rk.file.isZip
import com.rk.file.unzipTo
import com.rk.icons.CreateNewFile
import com.rk.icons.CreateNewFolder
import com.rk.icons.Icon
import com.rk.icons.XedIcons
import com.rk.resources.drawables
import com.rk.resources.getFilledString
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.tabs.editor.EditorTab
import com.rk.utils.logError
import com.rk.utils.toast
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class FileActionContext(
    val fileEntry: FileEntry,
    val rootEntry: FileEntry?,
    val viewModel: FileTreeViewModel,
    val drawerViewModel: DrawerViewModel,
    val context: Context,
)

data class MultiFileActionContext(
    val fileEntries: List<FileEntry>,
    val rootEntry: FileEntry?,
    val viewModel: FileTreeViewModel,
    val drawerViewModel: DrawerViewModel,
    val context: Context,
)

data class FileActionType(val file: Boolean, val folder: Boolean, val rootFolder: Boolean) {
    companion object {
        val All = FileActionType(file = true, folder = true, rootFolder = true)
    }
}

interface BaseFileAction {
    val icon: Icon
    val title: String
    val type: FileActionType
    val importance: Int
}

abstract class FileAction : BaseFileAction {
    abstract override val icon: Icon
    abstract override val title: String

    abstract suspend fun execute(context: FileActionContext)

    open fun isSupported(
        fileEntry: FileEntry,
        rootEntry: FileEntry?,
    ): Boolean = true

    open fun isEnabled(
        fileEntry: FileEntry,
        rootEntry: FileEntry?,
    ): Boolean = true

    abstract override val type: FileActionType
    override val importance = 0
}

abstract class MultiFileAction : BaseFileAction {
    abstract override val icon: Icon
    abstract override val title: String

    abstract suspend fun execute(context: MultiFileActionContext)

    open suspend fun isSupported(
        files: List<FileObject>,
        root: FileObject?,
    ): Boolean = true

    open suspend fun isEnabled(
        files: List<FileObject>,
        root: FileObject?,
    ): Boolean = true

    abstract override val type: FileActionType
    override val importance = 0
}

object CloseAction : FileAction() {
    override val icon = Icon.VectorIcon(Icons.Outlined.Close)
    override val title = strings.close.getString()

    override suspend fun execute(context: FileActionContext) =
        context.viewModel.showCloseProjectConfirmation(context.fileEntry.file)

    override val type = FileActionType(file = false, folder = false, rootFolder = true)
}

object RefreshAction : MultiFileAction() {
    override val icon = Icon.VectorIcon(Icons.Outlined.Refresh)
    override val title = strings.refresh.getString()

    override suspend fun execute(context: MultiFileActionContext) {
        context.fileEntries.forEach { context.viewModel.updateCache(it.file) }
    }

    override val type = FileActionType(file = false, folder = true, rootFolder = true)
}

object CreateNewFileAction : FileAction() {
    override val icon = Icon.VectorIcon(XedIcons.CreateNewFile)
    override val title = strings.new_file.getString()

    override suspend fun execute(context: FileActionContext) {
        context.viewModel.showCreateDialog(true, context.fileEntry.file, context.rootEntry?.file)
    }

    override val type = FileActionType(file = false, folder = true, rootFolder = true)
}

object CreateNewFolderAction : FileAction() {
    override val icon = Icon.VectorIcon(XedIcons.CreateNewFolder)
    override val title = strings.new_folder.getString()

    override suspend fun execute(context: FileActionContext) {
        context.viewModel.showCreateDialog(false, context.fileEntry.file, context.rootEntry?.file)
    }

    override val type = FileActionType(file = false, folder = true, rootFolder = true)
}

object RenameAction : FileAction() {
    override val icon = Icon.VectorIcon(Icons.Outlined.Edit)
    override val title = strings.rename.getString()

    override suspend fun execute(context: FileActionContext) {
        context.viewModel.showRenameDialog(context.fileEntry)
    }

    override val type = FileActionType.All
}

object DeleteAction : MultiFileAction() {
    override val icon = Icon.VectorIcon(Icons.Outlined.Delete)
    override val title = strings.delete.getString()
    override val type = FileActionType.All
    override val importance = 3

    override suspend fun execute(context: MultiFileActionContext) {
        context.viewModel.showDeleteConfirmation(context.fileEntries.map { it.file }, context.rootEntry?.file)
    }

    /*
     * Prevent total stupidity
     * Some idiots delete their whole storage
     * In this function we determine if the directory is protected or not (e.g. root of the internal storage or sdcard)
     * */
    private suspend fun FileObject.isProtected(): Boolean {
        return when (this) {
            is FileWrapper -> {
                val path = runCatching { getCanonicalPath() }.getOrNull()
                path in protectedPaths
            }
            is UriWrapper -> isProtectedUri(toUri())
            else -> false
        }
    }

    private fun isProtectedUri(uri: Uri): Boolean {
        return uri.toString() in protectedUris
    }

    override suspend fun isEnabled(files: List<FileObject>, root: FileObject?): Boolean {
        return files.none { it.isProtected() }
    }

    private val protectedPaths: Set<String>
        @SuppressLint("SdCardPath")
        get() = buildSet {
            add("/storage/emulated/0")
            add("/sdcard")
        }

    private val protectedUris = setOf("content://com.android.externalstorage.documents/tree/primary%3A")
}

object CopyAction : MultiFileAction() {
    override val icon = Icon.ResourceIcon(drawables.copy)
    override val title = strings.copy.getString()

    override suspend fun execute(context: MultiFileActionContext) {
        FileOperations.copyToClipboard(context.fileEntries.map { it.file })
        toast(context.context.getString(strings.copied))
    }

    override val type = FileActionType.All
    override val importance = 2
}

object CutAction : MultiFileAction() {
    override val icon = Icon.ResourceIcon(drawables.cut)
    override val title = strings.cut.getString()

    override suspend fun execute(context: MultiFileActionContext) {
        FileOperations.copyToClipboard(context.fileEntries.map { it.file }, isCut = true)
        context.fileEntries.forEach { context.viewModel.markNodeAsCut(it.file) }
    }

    override val type = FileActionType.All
    override val importance = 1
}

object PasteAction : FileAction() {
    override val icon = Icon.ResourceIcon(drawables.paste)
    override val title = strings.paste.getString()

    override suspend fun execute(context: FileActionContext) {
        val isCut = FileOperations.isCut
        val clipboardFiles = FileOperations.clipboard

        context.viewModel.viewModelScope.launch {
            context.viewModel.withFileOperation {
                for (clipboardFile in clipboardFiles) {
                    FileOperations.pasteFile(
                            context = context.context,
                            sourceFile = clipboardFile,
                            destinationFolder = context.fileEntry.file,
                            isCut = isCut,
                        )
                        .onFailure { toast(it.message ?: strings.paste_failed.getString()) }
                        .onSuccess {
                            if (isCut) {
                                MainActivity.instance?.apply {
                                    val targetTab =
                                        viewModel.tabs.find { it is EditorTab && it.file == clipboardFile }
                                            as? EditorTab
                                    val newFile = context.fileEntry.file.getChild(clipboardFile.getName())
                                    targetTab?.file = newFile
                                }
                            }
                            clipboardFile.getParentFile()?.let { context.viewModel.updateCache(it) }
                            context.viewModel.unmarkNodeAsCut(clipboardFile)
                        }
                }

                context.viewModel.updateCache(context.fileEntry.file)
                if (isCut) {
                    FileOperations.clearClipboard()
                }
            }
        }
    }

    override fun isEnabled(fileEntry: FileEntry, rootEntry: FileEntry?): Boolean {
        return FileOperations.clipboard.isNotEmpty()
    }

    override val type = FileActionType(file = false, folder = true, rootFolder = true)
    override val importance: Int
        get() = if (FileOperations.clipboard.isEmpty()) super.importance else 2
}

object OpenWithAction : FileAction() {
    override val icon = Icon.ResourceIcon(drawables.open_in_new)
    override val title = strings.open_with.getString()

    override suspend fun execute(context: FileActionContext) {
        context.viewModel.viewModelScope.launch {
            FileOperations.openWithExternalApp(context.context, context.fileEntry.file)
        }
    }

    override val type = FileActionType.All
}

object SaveAsAction : FileAction() {
    override val icon = Icon.ResourceIcon(drawables.file_symlink)
    override val title = strings.save_as.getString()

    override suspend fun execute(context: FileActionContext) {
        FileOperations.saveAs(context.fileEntry.file)
    }

    override val type = FileActionType.All
}

object AddFileAction : FileAction() {
    override val icon = Icon.ResourceIcon(drawables.arrow_downward)
    override val title = strings.add_file.getString()

    override suspend fun execute(context: FileActionContext) {
        FileOperations.addFile(context.fileEntry.file)
    }

    override val type = FileActionType(file = false, folder = true, rootFolder = true)
}

object OpenAsProjectAction : FileAction() {
    override val icon = Icon.ResourceIcon(drawables.folder_code)
    override val title = strings.open_as_project.getString()

    override suspend fun execute(context: FileActionContext) {
        context.drawerViewModel.addFileTreeTab(context.fileEntry.file, true)
    }

    override fun isEnabled(fileEntry: FileEntry, rootEntry: FileEntry?): Boolean {
        val drawerViewModel = MainActivity.instance?.drawerViewModel ?: return false
        return drawerViewModel.drawerTabs.value.none { it is FileTreeTab && it.root == fileEntry.file }
    }

    override val type = FileActionType(file = false, folder = true, rootFolder = true)
}

object PropertiesAction : FileAction() {
    override val icon = Icon.VectorIcon(Icons.Outlined.Info)
    override val title = strings.properties.getString()

    override suspend fun execute(context: FileActionContext) {
        context.viewModel.showPropertiesDialog(context.fileEntry.file)
    }

    override val type = FileActionType.All
}

object UnzipAction : FileAction() {
    override val icon = Icon.ResourceIcon(drawables.archive)
    override val title = strings.unzip.getString()

    override suspend fun execute(context: FileActionContext) {
        context.viewModel.viewModelScope.launch(Dispatchers.IO) {
            val zipFile = File(context.fileEntry.file.getAbsolutePath())
            val targetDir = File(zipFile.parentFile, zipFile.nameWithoutExtension).apply { mkdirs() }

            runCatching {
                context.viewModel.withFileOperation { zipFile.unzipTo(targetDir) }
            }
                .onSuccess {
                    val parent = context.fileEntry.file.getParentFile()
                    parent?.let { context.viewModel.updateCache(it) }
                    toast(strings.unzip_success.getString())
                }
                .onFailure { e ->
                    logError(e)
                    toast(strings.unzip_failed.getFilledString(e.message))
                }
        }
    }

    override fun isSupported(fileEntry: FileEntry, rootEntry: FileEntry?): Boolean =
        fileEntry.snapshot.isZip() || fileEntry.snapshot.isXedPackage()

    override val type = FileActionType(file = true, folder = false, rootFolder = false)
}

object InstallPackageAction : FileAction() {
    override val icon = Icon.ResourceIcon(drawables.download)
    override val title = strings.install.getString()

    override suspend fun execute(context: FileActionContext) {
        context.viewModel.viewModelScope.launch { IntentHandleRegistry.handleIntent(context.fileEntry.file) }
    }

    override fun isSupported(fileEntry: FileEntry, rootEntry: FileEntry?): Boolean = fileEntry.snapshot.isXedPackage()

    override val type = FileActionType(file = true, folder = false, rootFolder = false)
}
