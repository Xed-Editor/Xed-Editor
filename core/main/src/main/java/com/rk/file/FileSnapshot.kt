package com.rk.file

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Immutable view of a file's metadata for display. It is loaded off the UI thread and contains no way to start I/O.
 */
data class FileSnapshot(
    val file: FileObject,
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val isFile: Boolean,
    val isSymlink: Boolean,
    val extension: String,
    val canRead: Boolean,
    val canWrite: Boolean,
    val canExecute: Boolean,
    val lastModified: Long?,
) {
    val isHidden: Boolean
        get() = name.startsWith(".")

    val isZip: Boolean
        get() = isFile && extension.equals("zip", ignoreCase = true)
}

private suspend fun FileObject.buildSnapshot(): FileSnapshot {
    val path = runCatching { getAbsolutePath() }.getOrElse { "" }
    val name = runCatching { getName() }.getOrElse { path.substringAfterLast('/') }
    return FileSnapshot(
        file = this,
        name = name,
        path = path,
        isDirectory = runCatching { isDirectory() }.getOrDefault(false),
        isFile = runCatching { isFile() }.getOrDefault(false),
        isSymlink = runCatching { isSymlink() }.getOrDefault(false),
        extension = runCatching { getExtension() }.getOrDefault(""),
        canRead = runCatching { canRead() }.getOrDefault(false),
        canWrite = runCatching { canWrite() }.getOrDefault(false),
        canExecute = runCatching { canExecute() }.getOrDefault(false),
        lastModified = runCatching { lastModified() }.getOrNull(),
    )
}

suspend fun FileObject.snapshot(): FileSnapshot = withContext(Dispatchers.IO) { buildSnapshot() }

suspend fun FileObject.listSnapshots(): List<FileSnapshot> =
    withContext(Dispatchers.IO) { listFiles().map { it.buildSnapshot() } }
