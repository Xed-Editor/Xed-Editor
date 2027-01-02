package com.rk.drawer

import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.icons.Icon
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object ServiceTabRegistry {

    private val _tabs = MutableStateFlow<List<ServiceTab>>(emptyList())
    val tabs = _tabs.asStateFlow()

    fun register(tab: ServiceTab) {
        _tabs.update { it + tab }
        tab.onRegister()
    }

    fun unregister(tab: ServiceTab) {
        _tabs.update { it - tab }
        tab.onUnregister()
    }

    private val tabDisposer = Disposer<ServiceTab> { unregister(it) }

    fun register(tab: ServiceTab, dm: DisposableManager) {
        register(tab)
        dm.register(tab, tabDisposer)
    }

    fun unregister(tab: ServiceTab, dm: DisposableManager) {
        unregister(tab)
        dm.unregister(tab, tabDisposer)
    }
}

enum class AddProjectCategory {
    STORAGE,
    CREATE,
    OTHER,
}

data class AddProjectOption(
    val icon: Icon,
    val title: String,
    val description: String,
    val category: AddProjectCategory = AddProjectCategory.OTHER,
    val onClick: (onDismiss: () -> Unit) -> Unit,
)

object AddProjectRegistry {

    private val _options = MutableStateFlow<List<AddProjectOption>>(emptyList())
    val options = _options.asStateFlow()

    fun register(option: AddProjectOption) {
        _options.update { it + option }
    }

    fun unregister(option: AddProjectOption) {
        _options.update { it - option }
    }

    private val optionDisposer = Disposer<AddProjectOption> { unregister(it) }

    fun register(option: AddProjectOption, dm: DisposableManager) {
        register(option)
        dm.register(option, optionDisposer)
    }

    fun unregister(option: AddProjectOption, dm: DisposableManager) {
        unregister(option)
        dm.unregister(option, optionDisposer)
    }
}
