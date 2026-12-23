package com.rk.tabs.base

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rk.activities.main.session.TabState
import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.file.FileSnapshot
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

abstract class Tab {
    val id = UUID.randomUUID().toString()

    open var projectRoot: FileObject? = null

    var projectSnapshot: FileSnapshot? by mutableStateOf(null)

    /** Returns [FileEntry] if both [projectRoot] and [projectSnapshot] are present. */
    open val projectEntry: FileEntry?
        get() = projectRoot?.let { file -> projectSnapshot?.let { snapshot -> FileEntry(file, snapshot) } }

    open var scopeRoot: FileObject? = null

    var refreshKey by mutableIntStateOf(0)
    abstract val name: String
    abstract val icon: ImageVector?

    open val floatPadding: Dp
        get() = 0.dp

    /** Can be null if tab is not file-related. */
    open val file: FileObject? = null

    /** Can be null if tab is not file-related. */
    var fileSnapshot: FileSnapshot? by mutableStateOf(null)

    /** Recomputes [fileSnapshot] for the current [file]. */
    open suspend fun invalidateSnapshot() {
        withContext(Dispatchers.Main) { fileSnapshot = file?.snapshot() }
    }

    /** Returns [FileEntry] if both [file] and [fileSnapshot] are present. */
    open val fileEntry: FileEntry?
        get() = file?.let { file -> fileSnapshot?.let { snapshot -> FileEntry(file, snapshot) } }

    /** Can be null if tab should not be restored. */
    open fun getState(): TabState? = null

    abstract val title: String

    open val subtitle: String? = null

    open fun onTabRemoved() {}

    open fun onTabAdded() {}

    open fun onTabSelected() {}

    open fun onTabUnselected() {}

    open fun onDuplicate(tab: Tab) {}

    @Composable abstract fun Content()

    @Composable open fun RowScope.Actions() {}

    open val showGlobalActions: Boolean = true
}
