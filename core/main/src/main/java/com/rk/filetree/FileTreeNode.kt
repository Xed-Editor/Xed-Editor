package com.rk.filetree

import com.rk.file.FileObject
import com.rk.file.FileSnapshot

data class FileTreeNode(
    val file: FileObject,
    val isFile: Boolean,
    val isExpandable: Boolean,
    val name: String,
    val snapshot: FileSnapshot,
)
