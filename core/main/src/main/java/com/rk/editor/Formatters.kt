package com.rk.editor

import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint
import com.rk.file.FileObject
import com.rk.icons.Icon
import com.rk.settings.Preference
import com.rk.settings.Settings
import com.rk.tabs.editor.EditorTab
import io.github.rosemoe.sora.lang.format.Formatter
import io.github.rosemoe.sora.widget.CodeEditor

abstract class FormatterProvider {
    abstract val id: String
    abstract val label: String
    abstract val supportedExtensions: List<String>
    abstract val icon: Icon?

    open fun getFormatter(): Formatter? {
        return null
    }

    open fun getFormatter(fileObject: FileObject?): Formatter? {
        return getFormatter()
    }

    open fun getFormatter(editor: CodeEditor, fileObject: FileObject?): Formatter? {
        return getFormatter(fileObject)
    }

    open fun getFormatter(editorTab: EditorTab, editor: CodeEditor, fileObject: FileObject?): Formatter? {
        return getFormatter(editor, fileObject)
    }
}

sealed class FormatterSource {
    data object LSP : FormatterSource()

    data class EXTENSION(val provider: FormatterProvider) : FormatterSource()
}

object Formatters {
    const val LSP_FORMATTER_ID = "lsp"

    private val _providers = mutableListOf<FormatterProvider>()
    val providers: List<FormatterProvider>
        get() = _providers.toList()

    fun getFormatterConfiguration() =
        Settings.formatters
            .split("|")
            .toSet()
            .let { formatters -> formatters + providers.map { it.id } }
            .let { formatters -> formatters + LSP_FORMATTER_ID }

    @XedExtensionPoint
    fun registerFormatter(provider: FormatterProvider) {
        if (!_providers.contains(provider)) {
            _providers.add(provider)
        }
    }

    @XedExtensionPoint
    fun unregisterFormatter(provider: FormatterProvider) {
        _providers.remove(provider)
    }

    private val providerDisposer = Disposer<FormatterProvider> { unregisterFormatter(it) }

    @XedExtensionPoint
    fun registerFormatter(provider: FormatterProvider, dm: DisposableManager) {
        registerFormatter(provider)
        dm.register(provider, providerDisposer)
    }

    @XedExtensionPoint
    fun unregisterFormatter(provider: FormatterProvider, dm: DisposableManager) {
        unregisterFormatter(provider)
        dm.unregister(provider, providerDisposer)
    }

    fun getSourceForId(id: String): FormatterSource? {
        if (id == LSP_FORMATTER_ID) return FormatterSource.LSP

        providers
            .find { it.id == id }
            ?.also {
                return FormatterSource.EXTENSION(it)
            }
        return null
    }

    fun getIdOf(source: FormatterSource): String {
        return when (source) {
            is FormatterSource.LSP -> "lsp"
            is FormatterSource.EXTENSION -> source.provider.id
        }
    }

    fun isProviderEnabled(provider: FormatterProvider): Boolean {
        return Preference.getBoolean("formatter_${provider.id}", true)
    }

    fun setProviderEnabled(formatter: FormatterProvider, enabled: Boolean) {
        Preference.setBoolean("formatter_${formatter.id}", enabled)
    }

    fun getPreferredSourceForFile(fileExtension: String): FormatterSource? {
        val formatterIds = getFormatterConfiguration()
        val formatters = formatterIds.mapNotNull { id -> getSourceForId(id) }

        for (formatterType in formatters) {
            when (formatterType) {
                is FormatterSource.LSP -> if (isLspFormatterEnabled()) return formatterType
                is FormatterSource.EXTENSION -> {
                    val formatter = formatterType.provider
                    val isSupported = formatter.supportedExtensions.contains(fileExtension)
                    val isEnabled = isProviderEnabled(formatter)

                    if (isSupported && isEnabled) return formatterType
                }
            }
        }

        return null
    }

    fun getPreferredSourceForNonLspFile(fileExtension: String): FormatterSource.EXTENSION? {
        val formatterIds = getFormatterConfiguration()
        val formatters = formatterIds.mapNotNull { id -> getSourceForId(id) }

        for (formatterType in formatters) {
            if (formatterType is FormatterSource.EXTENSION) {
                val formatter = formatterType.provider
                val isSupported = formatter.supportedExtensions.contains(fileExtension)
                val isEnabled = isProviderEnabled(formatter)

                if (isSupported && isEnabled) return formatterType
            }
        }

        return null
    }

    fun isLspFormatterEnabled(): Boolean {
        return Preference.getBoolean("formatter_$LSP_FORMATTER_ID", true)
    }

    fun setLspFormatterEnabled(enabled: Boolean) {
        Preference.setBoolean("formatter_$LSP_FORMATTER_ID", enabled)
    }
}
