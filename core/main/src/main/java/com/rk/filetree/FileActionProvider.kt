package com.rk.filetree

import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint
import com.rk.file.FileEntry
import com.rk.project.NewProjectAction

object FileActionProvider {
    private val _fileActions =
        mutableListOf(
            CloseAction,
            RefreshAction,
            CreateNewFileAction,
            CreateNewFolderAction,
            NewProjectAction,
            RenameAction,
            DeleteAction,
            CopyAction,
            CutAction,
            PasteAction,
            OpenWithAction,
            SaveAsAction,
            AddFileAction,
            OpenAsProjectAction,
            PropertiesAction,
            UnzipAction,
            InstallPackageAction,
        )

    val fileActions: List<BaseFileAction>
        get() = _fileActions.toList()

    @XedExtensionPoint
    fun registerAction(action: BaseFileAction) {
        if (!_fileActions.contains(action)) {
            _fileActions.add(action)
        }
    }

    @XedExtensionPoint
    fun unregisterAction(action: BaseFileAction) {
        _fileActions.remove(action)
    }

    private val actionDisposer = Disposer<BaseFileAction> { unregisterAction(it) }

    @XedExtensionPoint
    fun registerAction(action: BaseFileAction, dm: DisposableManager) {
        registerAction(action)
        dm.register(action, actionDisposer)
    }

    @XedExtensionPoint
    fun unregisterAction(action: BaseFileAction, dm: DisposableManager) {
        unregisterAction(action)
        dm.unregister(action, actionDisposer)
    }

    fun getActions(fileEntry: FileEntry, rootEntry: FileEntry?) = getActions(listOf(fileEntry), rootEntry)

    fun getActions(files: List<FileEntry>, root: FileEntry?): List<BaseFileAction> {
        if (files.isEmpty()) return emptyList()

        val suitableActions = mutableListOf<BaseFileAction>()

        fileActions.forEach { action ->
            val isBulkAction = files.size > 1

            if (action is MultiFileAction) {
                val isSupported = action.isSupported(files, root)
                if (!isSupported) return@forEach

                val hasFolders = files.any { it.snapshot.isDirectory }
                val hasFiles = files.any { it.snapshot.isFile }
                val hasRoot = files.any { it.file == root?.file }

                val folderValid = if (!hasFolders) true else action.type.folder
                val fileValid = if (!hasFiles) true else action.type.file
                val rootValid = if (!hasRoot) true else action.type.rootFolder

                if (folderValid && fileValid && rootValid) {
                    suitableActions.add(action)
                }
            } else if (!isBulkAction) {
                val fileEntry = files.first()
                val action = action as FileAction

                val isSupported = action.isSupported(fileEntry, root)
                if (!isSupported) return@forEach

                val isRootAction = fileEntry.file == root?.file && action.type.rootFolder
                val isFileAction = fileEntry.snapshot.isFile && action.type.file
                val isFolderAction = fileEntry.snapshot.isDirectory && action.type.folder

                if (isRootAction || isFileAction || isFolderAction) {
                    suitableActions.add(action)
                }
            }
        }

        return suitableActions
    }
}
