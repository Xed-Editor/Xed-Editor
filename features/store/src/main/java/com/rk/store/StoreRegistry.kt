package com.rk.store

import androidx.compose.runtime.mutableStateListOf
import com.rk.common.PackageType
import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint

/**
 * Registry of the package catalogs the store can display.
 *
 * The store feature registers its built-in sections (themes and icon packs) while other feature modules - e.g.
 * `:features:extensions` - register theirs. Nothing in the store depends on those modules: a section that is never
 * registered simply does not appear, so its packages never disappear from the store when the owning feature is
 * disabled.
 */
object StoreRegistry {
    /** Sections in display order: contributed sections first, then the built-in ones. */
    val sections: List<StoreSection>
        field = mutableStateListOf<StoreSection>()

    @XedExtensionPoint
    fun register(section: StoreSection) {
        if (sections.none { it.id == section.id }) {
            sections.add(0, section)
        }
    }

    @XedExtensionPoint
    fun unregister(section: StoreSection) {
        sections.remove(section)
    }

    private val sectionDisposer = Disposer<StoreSection> { unregister(it) }

    @XedExtensionPoint
    fun register(section: StoreSection, dm: DisposableManager) {
        register(section)
        dm.register(section, sectionDisposer)
    }

    @XedExtensionPoint
    fun unregister(section: StoreSection, dm: DisposableManager) {
        unregister(section)
        dm.unregister(section, sectionDisposer)
    }

    fun sectionFor(type: PackageType): StoreSection? = sections.firstOrNull { it.type == type }

    fun sectionForId(id: String): StoreSection? = sections.firstOrNull { it.id == id }
}
