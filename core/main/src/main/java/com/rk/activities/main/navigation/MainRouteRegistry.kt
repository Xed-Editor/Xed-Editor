package com.rk.activities.main.navigation

import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.DynamicRoute
import com.rk.extension.api.XedExtensionPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object MainRouteRegistry {
    private val _routes = MutableStateFlow<List<DynamicRoute>>(emptyList())
    val routes: StateFlow<List<DynamicRoute>> = _routes.asStateFlow()

    @XedExtensionPoint
    fun registerRoute(route: DynamicRoute) {
        _routes.update { it + route }
    }

    @XedExtensionPoint
    fun unregisterRoute(route: DynamicRoute) {
        _routes.update { it - route }
    }

    private val routeDisposer = Disposer<DynamicRoute> { unregisterRoute(it) }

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
