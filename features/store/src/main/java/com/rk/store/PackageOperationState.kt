package com.rk.store

import com.rk.packages.InstallState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-flight package operations keyed by package id.
 *
 * Sections publish a transient state when an install, update or uninstall starts and clear it when the operation
 * finishes. Every store surface observes this so package cards and detail screens update immediately.
 */
object PackageOperationState {
    private val _active = MutableStateFlow<Map<String, InstallState>>(emptyMap())
    val active: StateFlow<Map<String, InstallState>> = _active.asStateFlow()

    fun set(id: String, state: InstallState) {
        _active.update { it + (id to state) }
    }

    fun clear(id: String) {
        _active.update { it - id }
    }
}
