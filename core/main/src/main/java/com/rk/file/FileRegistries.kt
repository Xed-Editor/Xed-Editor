package com.rk.file

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

data class FileDecoration(
    val color: Color? = null,
    val badge: String? = null,
)

fun interface FileDecorationProvider {
    @Composable fun provideDecoration(file: FileSnapshot): FileDecoration?
}

object FileDecorationRegistry {

    private val providers = mutableListOf<FileDecorationProvider>()

    fun register(provider: FileDecorationProvider) {
        providers += provider
    }

    fun unregister(provider: FileDecorationProvider) {
        providers -= provider
    }

    @Composable
    fun getDecoration(file: FileSnapshot): FileDecoration {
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
    @Composable fun provideProperties(file: FileSnapshot): List<FileProperty>
}

object FilePropertiesRegistry {

    private val providers = mutableListOf<FilePropertiesProvider>()

    fun register(provider: FilePropertiesProvider) {
        providers += provider
    }

    fun unregister(provider: FilePropertiesProvider) {
        providers -= provider
    }

    @Composable
    fun getProperties(file: FileSnapshot): List<FileProperty> {
        return providers.flatMap { it.provideProperties(file) }
    }
}
