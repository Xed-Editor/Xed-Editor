package com.rk.drawer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.rk.file.FileEntry
import com.rk.file.FileObject
import com.rk.file.FileSnapshot
import com.rk.icons.Icon
import java.io.IOException
import java.io.ObjectInputStream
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

    open fun onRestored() {}

    open val root: FileObject? = null

    @field:Transient private lateinit var rootSnapshotState: MutableState<FileSnapshot?>

    init {
        rootSnapshotState = mutableStateOf(null)
    }

    @Throws(IOException::class, ClassNotFoundException::class)
    private fun readObject(input: ObjectInputStream) {
        input.defaultReadObject()
        rootSnapshotState = mutableStateOf(null)
        onRestored()
    }

    var rootSnapshot: FileSnapshot?
        get() = rootSnapshotState.value
        protected set(value) {
            rootSnapshotState.value = value
        }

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
