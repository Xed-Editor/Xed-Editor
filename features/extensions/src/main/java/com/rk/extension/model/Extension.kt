package com.rk.extension

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rk.common.PackageType
import com.rk.extension.model.ExtensionId
import com.rk.extension.model.ExtensionManifest
import com.rk.extension.store.ExtensionEntry
import com.rk.extension.store.ExtensionStoreApi
import com.rk.packages.model.Package
import com.rk.packages.model.UpdatablePackage
import com.rk.xededitor.BuildConfig
import java.io.File

sealed interface Extension : Package {
    override val type: PackageType
        get() = PackageType.EXTENSION

    override val isDebug: Boolean
}

/** Extensions that are published in the store (online registry). Might or might not be installed locally. */
data class StoreExtension(private val entry: ExtensionEntry) : Extension {

    val manifest
        get() = entry.manifest

    override val id
        get() = manifest.id

    override val name
        get() = manifest.name

    override val version
        get() = manifest.version

    override val author
        get() = manifest.author

    override val description
        get() = manifest.description

    override val tags
        get() = manifest.tags

    override val repository
        get() = manifest.repository

    override val license
        get() = manifest.license

    override val dependencies
        get() = manifest.dependencies

    override val recommendations
        get() = manifest.recommendations

    override val hasSettings: Boolean
        get() = manifest.hasSettings

    override val isDebug: Boolean
        get() = manifest.debug

    override val iconUrl: String
        get() = ExtensionStoreApi.getIconUrl(manifest.id)

    override val readmeUrl: String
        get() = ExtensionStoreApi.getReadmeUrl(manifest.id)

    override val changelogUrl
        get() = ExtensionStoreApi.getChangelogUrl(manifest.id)

    override val minAppVersion
        get() = manifest.minAppVersion

    override val supportedArchitectures
        get() = manifest.supportedArchitectures

    override val downloads
        get() = entry.downloads

    override val rating
        get() = entry.rating.average

    override val size
        get() = entry.size ?: entry.download.size

    override val createdAt
        get() = entry.createdAt

    override val updatedAt
        get() = entry.updatedAt

    override val supportsReviews = true
}

/** Extensions that are installed locally (from disk). */
data class LocalExtension(
    val manifest: ExtensionManifest,
    val installPath: String,
    val enabled: Boolean = true,
    val initSize: Long?,
    override val createdAt: Long?,
    override val updatedAt: Long?,
) : Extension {
    override fun equals(other: Any?): Boolean {
        if (other !is LocalExtension) {
            return false
        }

        return other.id == id
    }

    override fun hashCode(): Int {
        return id.hashCode()
    }

    override val id
        get() = manifest.id

    override val name
        get() = manifest.name

    override val version
        get() = manifest.version

    override val author
        get() = manifest.author

    override val description
        get() = manifest.description

    override val tags
        get() = manifest.tags

    override val repository
        get() = manifest.repository

    override val license
        get() = manifest.license

    override val dependencies
        get() = manifest.dependencies

    override val recommendations
        get() = manifest.recommendations

    override val hasSettings: Boolean
        get() = manifest.hasSettings

    override val isDebug: Boolean
        get() = manifest.debug

    override val iconUrl
        get() = "$installPath/icon.png"

    override val readmeUrl
        get() = "$installPath/README.md"

    override val changelogUrl
        get() = "$installPath/CHANGELOG.md"

    override val minAppVersion
        get() = manifest.minAppVersion

    override val supportedArchitectures
        get() = manifest.supportedArchitectures

    override val downloads
        get() = null

    override val rating
        get() = null

    override var size by mutableStateOf(initSize)

    override val supportsReviews = false
}

data class UpdatableExtension(val installed: LocalExtension, val store: StoreExtension) : Extension, UpdatablePackage {
    override val id
        get() = store.id

    override val name
        get() = store.name

    override val version
        get() = installed.version

    override val newVersion: String
        get() = store.version

    override val author
        get() = store.author

    override val description
        get() = store.description

    override val tags
        get() = store.tags

    override val repository
        get() = store.repository

    override val license
        get() = store.license

    override val dependencies: List<ExtensionId>
        get() = store.dependencies

    override val recommendations
        get() = store.recommendations

    override val hasSettings: Boolean
        get() = installed.hasSettings

    override val isDebug: Boolean
        get() = installed.isDebug

    override val iconUrl
        get() = if (hasUpdate()) store.iconUrl else installed.iconUrl

    override val readmeUrl
        get() = if (hasUpdate()) store.readmeUrl else installed.readmeUrl

    override val changelogUrl
        get() = if (hasUpdate()) store.changelogUrl else installed.changelogUrl

    override val minAppVersion
        get() = store.minAppVersion

    override val supportedArchitectures
        get() = store.supportedArchitectures

    override val downloads
        get() = store.downloads

    override val rating
        get() = store.rating

    override val size
        get() = installed.size

    override val createdAt
        get() = store.createdAt

    override val updatedAt
        get() = store.updatedAt

    override val supportsReviews = true
}

fun Extension.toCrashInfo(): ExtensionCrashInfo =
    ExtensionCrashInfo(
        id = id,
        name = name,
        version = version,
        author = author.displayName,
        repository = repository,
    )

val LocalExtension.apkFile: File
    get() = run {
        val dir = File(installPath)

        if (!dir.isDirectory) error("Extension [$name, $id] directory not found")

        val apk = dir.findExtensionApk() ?: error("APK not found")

        apk.also { it.setReadOnly() }
    }

/**
 * Returns the APK of an extension package: either [this] file when it already is an APK, or the APK contained in [this]
 * directory. When several APKs are present the build matching the running app (release/debug) is preferred.
 */
fun File.findExtensionApk(): File? {
    if (isFile) {
        return takeIf { it.extension == "apk" }
    }

    if (!isDirectory) {
        return null
    }

    val apks = listFiles { it.extension == "apk" } ?: return null
    if (apks.isEmpty()) {
        return null
    }

    if (apks.size == 1) {
        return apks.first()
    }

    val isDebug = BuildConfig.DEBUG
    return if (isDebug) {
        apks.find { it.name.contains("debug", ignoreCase = true) }
            ?: apks.find { !it.name.contains("release", ignoreCase = true) }
            ?: apks.first()
    } else {
        apks.find { it.name.contains("release", ignoreCase = true) }
            ?: apks.find { !it.name.contains("debug", ignoreCase = true) }
            ?: apks.first()
    }
}
