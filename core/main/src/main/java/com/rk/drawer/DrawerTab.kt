package com.rk.drawer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.file.FileSnapshot
import com.rk.icons.Icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

abstract class DrawerTab {

    @Composable abstract fun Content()

    abstract fun getName(): String

    abstract fun getIcon(): Icon

    open fun isSupported(): Boolean = true

    open fun isEnabled(): Boolean = true

    open fun onAdded() {}

    open fun onRemoved() {}

    open fun onSelect() {}

    open fun onUnselect() {}

    open val root: FileObject? = null

    open var rootSnapshot: FileSnapshot? by mutableStateOf(null)

    /** Recomputes [rootSnapshot] for the current [root]. */
    open suspend fun invalidateSnapshot() {
        withContext(Dispatchers.Main) { rootSnapshot = root?.snapshot() }
    }

    open val rootEntry: FileEntry?
        get() = root?.let { r -> rootSnapshot?.let { s -> FileEntry(r, s) } }

    /** Can be null if the tab should not be restored. */
    open fun getState(): DrawerTabState? = null
}

abstract class ServiceTab {
    @Composable abstract fun Content(drawerTab: DrawerTab?)

    abstract fun getName(): String

    abstract fun getIcon(): Icon

    open fun isSupported(drawerTab: DrawerTab?): Boolean = true

    open fun isEnabled(drawerTab: DrawerTab?): Boolean = true

    open fun onRegister() {}

    open fun onUnregister() {}

    open fun onSelect(drawerTab: DrawerTab?) {}

    open fun onUnselect(drawerTab: DrawerTab?) {}
}
