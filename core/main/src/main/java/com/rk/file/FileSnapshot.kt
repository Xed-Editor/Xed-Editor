package com.rk.file

import java.io.Serializable

/**
 * An immutable snapshot of a [FileObject], exposing its attributes as static properties rather than suspendable
 * operations.
 *
 * Snapshots are intended to be created on a background thread, allowing file metadata to be later accessed from UI code
 * without invoking blocking I/O operations.
 *
 * Note that the snapshot represents the file state at the time it was created and does not automatically reflect
 * subsequent changes to the underlying file. If possible, create a new snapshot instead of relying on older ones.
 *
 * ## Usage in the project
 * Snapshots are created for workspace tabs/drawer tabs on creation, to allow quick actions (e.g. suitable runners/file
 * actions) that show results in UI immediately.
 *
 * @see [com.rk.tabs.base.Tab.fileSnapshot]
 * @see [com.rk.tabs.base.Tab.projectSnapshot]
 * @see [com.rk.drawer.DrawerTab.rootSnapshot]
 * @see [FileObject.snapshot]
 */
data class FileSnapshot(
    val absolutePath: String,
    val canonicalPath: String? = null,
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
) : Serializable

/**
 * An entry combining a live [FileObject] with its corresponding [FileSnapshot].
 *
 * The [file] provides access to the underlying file on disk and its suspendable I/O operations, while [snapshot]
 * provides a previously captured view of its attributes that can be accessed without performing I/O.
 *
 * The snapshot is not automatically synchronized with the underlying file and may become outdated if the file changes
 * after the snapshot was created.
 *
 * @property file The underlying file object, providing access to live file operations.
 * @property snapshot A static snapshot of the file's attributes, captured at a specific point in time.
 * @see [FileObject.entry]
 */
data class FileEntry(
    val file: FileObject,
    val snapshot: FileSnapshot,
) : Serializable
