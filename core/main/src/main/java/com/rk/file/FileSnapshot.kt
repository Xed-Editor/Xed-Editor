package com.rk.file

import java.io.Serializable

data class FileSnapshot(
    val absolutePath: String,
    val name: String,
    val extension: String,
    val isFile: Boolean,
    val isDirectory: Boolean,
    val isSymlink: Boolean,
    val canRead: Boolean,
    val canWrite: Boolean,
    val canExecute: Boolean,
    val length: Long,
    val lastModified: Long?,
    val mimeType: String?,
) : Serializable {
    companion object {
        @JvmStatic private val serialVersionUID = 1L
    }
}

data class FileEntry(
    val file: FileObject,
    val snapshot: FileSnapshot,
) : Serializable {
    companion object {
        @JvmStatic private val serialVersionUID = 1L
    }
}
