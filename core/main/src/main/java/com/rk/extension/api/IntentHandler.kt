package com.rk.extension.api

import com.rk.extension.ExtensionCrashHandler
import com.rk.extension.runExtensionCatchingSuspend
import com.rk.file.FileObject

/** Interface for handling intents in Xed-Editor. */
@XedExtensionPoint
fun interface IntentHandler {
    /**
     * Handles the given file if it matches the handler's criteria.
     *
     * @return true if the file was handled, false otherwise.
     */
    suspend fun handle(file: FileObject): Boolean
}

object IntentHandleRegistry {
    private val handlers = mutableListOf<IntentHandler>()

    @XedExtensionPoint
    fun register(handler: IntentHandler) {
        ExtensionCrashHandler.associate(handler)
        handlers.add(handler)
    }

    @XedExtensionPoint
    fun unregister(handler: IntentHandler) {
        handlers.remove(handler)
        ExtensionCrashHandler.disassociate(handler)
    }

    private val handlerDisposer = Disposer<IntentHandler> { unregister(it) }

    @XedExtensionPoint
    fun register(handler: IntentHandler, dm: DisposableManager) {
        register(handler)
        dm.register(handler, handlerDisposer)
    }

    @XedExtensionPoint
    fun unregister(handler: IntentHandler, dm: DisposableManager) {
        unregister(handler)
        dm.unregister(handler, handlerDisposer)
    }

    suspend fun handleIntent(file: FileObject): Boolean {
        for (handler in handlers.toList()) {
            val handled = runExtensionCatchingSuspend(target = handler, onError = { false }) { handler.handle(file) }
            if (handled) {
                return true
            }
        }
        return false
    }
}
