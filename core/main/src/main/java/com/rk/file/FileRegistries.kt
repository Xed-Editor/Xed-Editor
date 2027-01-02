package com.rk.file

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint

data class FileDecoration(
    val color: Color? = null,
    val badge: String? = null,
)

fun interface FileDecorationProvider {
    @Composable fun provideDecoration(file: FileObject): FileDecoration?
}

object FileDecorationRegistry {

    private val providers = mutableListOf<FileDecorationProvider>()

    @XedExtensionPoint
    fun register(provider: FileDecorationProvider) {
        providers += provider
    }

    @XedExtensionPoint
    fun unregister(provider: FileDecorationProvider) {
        providers -= provider
    }

    private val providerDisposer = Disposer<FileDecorationProvider> { unregister(it) }

    @XedExtensionPoint
    fun register(provider: FileDecorationProvider, dm: DisposableManager) {
        register(provider)
        dm.register(provider, providerDisposer)
    }

    @XedExtensionPoint
    fun unregister(provider: FileDecorationProvider, dm: DisposableManager) {
        unregister(provider)
        dm.unregister(provider, providerDisposer)
    }

    @Composable
    fun getDecoration(file: FileObject): FileDecoration {
        val decorations = providers.mapNotNull { it.provideDecoration(file) }

        return FileDecoration(
            color = decorations.firstNotNullOfOrNull { it.color },
            badge = decorations.firstNotNullOfOrNull { it.badge },
        )
    }
}

data class FileProperty(
    val label: String,
    val value: String,
    val valueColor: Color? = null,
)

fun interface FilePropertiesProvider {
    @Composable fun provideProperties(file: FileObject): List<FileProperty>
}

object FilePropertiesRegistry {

    private val providers = mutableListOf<FilePropertiesProvider>()

    fun register(provider: FilePropertiesProvider) {
        providers += provider
    }

    fun unregister(provider: FilePropertiesProvider) {
        providers -= provider
    }

    private val providerDisposer = Disposer<FilePropertiesProvider> { unregister(it) }

    @XedExtensionPoint
    fun register(provider: FilePropertiesProvider, dm: DisposableManager) {
        register(provider)
        dm.register(provider, providerDisposer)
    }

    @XedExtensionPoint
    fun unregister(provider: FilePropertiesProvider, dm: DisposableManager) {
        unregister(provider)
        dm.unregister(provider, providerDisposer)
    }

    @Composable
    fun getProperties(file: FileObject): List<FileProperty> {
        return providers.flatMap { it.provideProperties(file) }
    }
}
