package com.rk.settings

import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.DynamicRoute
import com.rk.extension.api.XedExtensionPoint
import com.rk.icons.Icon
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A category on the settings home screen.
 *
 * The description is resolved on every read through [describe] so a category can reflect runtime availability, e.g. the
 * store no longer advertising extensions in a build that does not bundle them. Reading it inside composition also
 * subscribes that composition to whatever state the provider observes.
 */
data class SettingsCategory(
    val label: String,
    val icon: Icon,
    val route: String,
    private val describe: () -> String,
) {
    constructor(
        label: String,
        description: String,
        icon: Icon,
        route: String,
    ) : this(label = label, icon = icon, route = route, describe = { description })

    val description: String
        get() = describe()
}

object SettingsRegistry {

    private val _categories = MutableStateFlow<List<SettingsCategory>>(emptyList())
    val categories: StateFlow<List<SettingsCategory>> = _categories.asStateFlow()

    private val _routes = MutableStateFlow<List<DynamicRoute>>(emptyList())
    val routes: StateFlow<List<DynamicRoute>> = _routes.asStateFlow()

    @XedExtensionPoint
    fun registerCategory(category: SettingsCategory) {
        _categories.update { it + category }
    }

    @XedExtensionPoint
    fun unregisterCategory(category: SettingsCategory) {
        _categories.update { it - category }
    }

    @XedExtensionPoint
    fun registerRoute(route: DynamicRoute) {
        _routes.update { it + route }
    }

    @XedExtensionPoint
    fun unregisterRoute(route: DynamicRoute) {
        _routes.update { it - route }
    }

    private val categoryDisposer = Disposer<SettingsCategory> { unregisterCategory(it) }
    private val routeDisposer = Disposer<DynamicRoute> { unregisterRoute(it) }

    @XedExtensionPoint
    fun registerCategory(category: SettingsCategory, dm: DisposableManager) {
        registerCategory(category)
        dm.register(category, categoryDisposer)
    }

    @XedExtensionPoint
    fun unregisterCategory(category: SettingsCategory, dm: DisposableManager) {
        unregisterCategory(category)
        dm.unregister(category, categoryDisposer)
    }

    @XedExtensionPoint
    fun registerRoute(route: DynamicRoute, dm: DisposableManager) {
        registerRoute(route)
        dm.register(route, routeDisposer)
    }

    @XedExtensionPoint
    fun unregisterRoute(route: DynamicRoute, dm: DisposableManager) {
        unregisterRoute(route)
        dm.unregister(route, routeDisposer)
    }
}
