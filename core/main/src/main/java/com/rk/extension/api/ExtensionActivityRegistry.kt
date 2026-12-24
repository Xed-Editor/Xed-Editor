package com.rk.extension.api

import com.rk.extension.ExtensionCrashHandler
import java.util.UUID

internal object ExtensionActivityRegistry {
    private val screens = mutableMapOf<String, ExtensionScreen>()

    fun register(screen: ExtensionScreen): String {
        ExtensionCrashHandler.associate(screen)
        val id = UUID.randomUUID().toString()
        screens[id] = screen
        return id
    }

    fun unregister(id: String) {
        screens.remove(id)?.let { ExtensionCrashHandler.disassociate(it) }
    }

    fun getScreen(id: String): ExtensionScreen? = screens[id]
}
