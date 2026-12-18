package com.rk.tabs.base

import com.rk.activities.main.MainViewModel
import com.rk.extension.api.XedExtensionPoint
import com.rk.file.BuiltinFileType
import com.rk.file.FileObject
import com.rk.file.FileTypeManager
import com.rk.file.FileSnapshot
import com.rk.tabs.image.ImageTab

@XedExtensionPoint
fun interface TabFactory {
    fun createTab(
        file: FileSnapshot,
        projectRoot: FileObject?,
        scopeRoot: FileObject?,
        viewModel: MainViewModel,
    ): Tab
}

object TabRegistry {
    private val registeredTabs = mutableMapOf<String, TabFactory>()

    @XedExtensionPoint
    fun registerTab(tabFactory: TabFactory, fileExtensions: List<String>) {
        fileExtensions.forEach { registeredTabs[it] = tabFactory }
    }

    @XedExtensionPoint
    fun unregisterTab(tabFactory: TabFactory) {
        registeredTabs.values.remove(tabFactory)
    }

    fun getTab(
        snapshot: FileSnapshot,
        projectRoot: FileObject?,
        scopeRoot: FileObject?,
        viewModel: MainViewModel,
        readOnly: Boolean,
        customTitle: String?,
    ): Tab {
        val ext = snapshot.extension
        val type = FileTypeManager.fromExtension(ext)
        val file = snapshot.file

        if (registeredTabs.containsKey(ext)) {
            return registeredTabs[ext]!!.createTab(snapshot, projectRoot, scopeRoot, viewModel)
        }

        return when (type) {
            BuiltinFileType.IMAGE -> ImageTab(snapshot, projectRoot, scopeRoot)
            else ->
                viewModel.editorManager.createEditorTab(
                    file = file,
                    projectRoot = projectRoot,
                    scopeRoot = scopeRoot,
                    isReadOnly = readOnly,
                    customTitle = customTitle ?: snapshot.name.takeIf { snapshot.name.isNotEmpty() },
                )
        }
    }
}
