package com.rk.tabs.base

import com.rk.activities.main.MainViewModel
import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint
import com.rk.file.BuiltinFileType
import com.rk.file.FileObject
import com.rk.file.FileTypeManager
import com.rk.tabs.image.ImageTab

@XedExtensionPoint
fun interface TabFactory {
    fun createTab(file: FileObject, projectRoot: FileObject?, scopeRoot: FileObject?, viewModel: MainViewModel): Tab
}

object TabRegistry {
    private val registeredTabs = mutableMapOf<String, TabFactory>()

    @XedExtensionPoint
    fun registerTab(tabFactory: TabFactory, fileExtensions: List<String>) {
        fileExtensions.forEach { registeredTabs[it] = tabFactory }
    }

    @XedExtensionPoint
    fun unregisterTab(tabFactory: TabFactory) {
        registeredTabs.entries.removeAll { it.value == tabFactory }
    }

    private val tabFactoryDisposer = Disposer<TabFactory> { unregisterTab(it) }

    @XedExtensionPoint
    fun registerTab(tabFactory: TabFactory, fileExtensions: List<String>, dm: DisposableManager) {
        registerTab(tabFactory, fileExtensions)
        dm.register(tabFactory, tabFactoryDisposer)
    }

    @XedExtensionPoint
    fun unregisterTab(tabFactory: TabFactory, dm: DisposableManager) {
        unregisterTab(tabFactory)
        dm.unregister(tabFactory, tabFactoryDisposer)
    }

    suspend fun getTab(
        file: FileObject,
        projectRoot: FileObject?,
        scopeRoot: FileObject?,
        viewModel: MainViewModel,
        readOnly: Boolean,
        customTitle: String?,
    ): Tab {
        val fileSnapshot = file.snapshot()
        val projectSnapshot = projectRoot?.snapshot()
        val ext = fileSnapshot.extension
        val type = FileTypeManager.fromExtension(ext)

        if (registeredTabs.containsKey(ext)) {
            return registeredTabs[ext]!!.createTab(file, projectRoot, scopeRoot, viewModel)
        }

        return when (type) {
            BuiltinFileType.IMAGE -> ImageTab(file, fileSnapshot, projectRoot, scopeRoot)
            else ->
                viewModel.editorManager.createEditorTab(
                    file = file,
                    fileSnapshot = fileSnapshot,
                    projectRoot = projectRoot,
                    projectSnapshot = projectSnapshot,
                    scopeRoot = scopeRoot,
                    isReadOnly = readOnly,
                    customTitle = customTitle,
                )
        }
    }
}
