package com.rk.filetree

import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.file.FileSnapshot

data class FileTreeNode(
    val file: FileObject,
    val fileSnapshot: FileSnapshot,
    val isFile: Boolean,
    val isExpandable: Boolean,
    val name: String,
) {
    val fileEntry
        get() = FileEntry(file, fileSnapshot)
}
