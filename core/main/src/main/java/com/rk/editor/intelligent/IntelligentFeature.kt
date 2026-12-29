package com.rk.editor.intelligent

import com.rk.editor.Editor
import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint
import io.github.rosemoe.sora.event.EditorKeyEvent
import io.github.rosemoe.sora.event.KeyBindingEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

object IntelligentFeatureRegistry {
    val builtInFeatures = listOf(AutoCloseTag, BulletContinuation)

    private val _mutableFeatures = MutableStateFlow<List<IntelligentFeature>>(emptyList())
    val extensionFeatures: List<IntelligentFeature>
        get() = _mutableFeatures.value

    val allFeatures: List<IntelligentFeature>
        get() = builtInFeatures + _mutableFeatures.value

    @XedExtensionPoint
    fun registerFeature(feature: IntelligentFeature) {
        _mutableFeatures.update { list -> if (list.contains(feature)) list else list + feature }
    }

    @XedExtensionPoint
    fun unregisterFeature(feature: IntelligentFeature) {
        _mutableFeatures.update { it - feature }
    }

    private val featureDisposer = Disposer<IntelligentFeature> { unregisterFeature(it) }

    @XedExtensionPoint
    fun registerFeature(feature: IntelligentFeature, dm: DisposableManager) {
        registerFeature(feature)
        dm.register(feature, featureDisposer)
    }

    @XedExtensionPoint
    fun unregisterFeature(feature: IntelligentFeature, dm: DisposableManager) {
        unregisterFeature(feature)
        dm.unregister(feature, featureDisposer)
    }
}

abstract class IntelligentFeature {
    abstract val id: String
    abstract val supportedExtensions: List<String>
    open val triggerCharacters: List<Char> = emptyList()

    open fun handleInsertChar(triggerCharacter: Char, editor: Editor) {}

    open fun handleDeleteChar(triggerCharacter: Char, editor: Editor) {}

    open fun handleInsert(editor: Editor) {}

    open fun handleDelete(editor: Editor) {}

    open fun handleKeyEvent(event: EditorKeyEvent, editor: Editor) {}

    open fun handleKeyBindingEvent(event: KeyBindingEvent, editor: Editor) {}

    open fun isEnabled(): Boolean = true
}
