package com.rk.file

data class FileSnapshot(
    val absolutePath: String,
    val canonicalPath: String,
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
)

data class FileEntry(
    val file: FileObject,
    val snapshot: FileSnapshot,
)
