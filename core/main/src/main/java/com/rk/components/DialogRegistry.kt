package com.rk.components

import androidx.compose.runtime.Composable
import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer

fun interface DialogProvider {
    @Composable fun Content()
}

object DialogRegistry {

    private val providers = mutableListOf<DialogProvider>()

    fun register(provider: DialogProvider) {
        providers += provider
    }

    fun unregister(provider: DialogProvider) {
        providers -= provider
    }

    private val providerDisposer = Disposer<DialogProvider> { unregister(it) }

    fun register(provider: DialogProvider, dm: DisposableManager) {
        register(provider)
        dm.register(provider, providerDisposer)
    }

    fun unregister(provider: DialogProvider, dm: DisposableManager) {
        unregister(provider)
        dm.unregister(provider, providerDisposer)
    }

    @Composable
    fun getDialogs(): List<@Composable () -> Unit> {
        return providers.map { { it.Content() } }
    }
}
