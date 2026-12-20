package com.rk.drawer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.file.FileSnapshot
import com.rk.icons.Icon
import java.io.Serializable

abstract class DrawerTab : Serializable {
    companion object {
        @JvmStatic private val serialVersionUID = 1L
    }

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

    var rootSnapshot by mutableStateOf<FileSnapshot?>(null)
        protected set

    open val rootEntry: FileEntry?
        get() = root?.let { file -> rootSnapshot?.let { snapshot -> FileEntry(file, snapshot) } }
}

abstract class ServiceTab : Serializable {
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
