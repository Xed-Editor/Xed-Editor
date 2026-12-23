package com.rk.drawer

import com.rk.activities.main.ui.fileTreeViewModel
import com.rk.file.FileObject
import com.rk.filetree.FileTreeTab
import java.io.Serializable

/** Serializable state of a [DrawerTab], used to persist and restore drawer tabs. */
sealed interface DrawerTabState : Serializable {
    suspend fun toDrawerTab(viewModel: DrawerViewModel): DrawerTab?
}

data class FileTreeTabState(
    val root: FileObject,
    val expandedNodes: Set<FileObject> = emptySet(),
) : DrawerTabState {
    override suspend fun toDrawerTab(viewModel: DrawerViewModel): DrawerTab? {
        if (!root.exists() && !root.canRead()) return null

        val snapshot = root.snapshot()
        if (!snapshot.isDirectory) return null
        fileTreeViewModel.get()?.setExpandedNodes(root, expandedNodes)
        return FileTreeTab(root, snapshot)
    }
}
