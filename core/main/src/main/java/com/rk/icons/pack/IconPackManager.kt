package com.rk.icons.pack

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.pm.PackageInfoCompat
import com.rk.DefaultScope
import com.rk.activities.settings.SettingsActivity
import com.rk.common.XedPackage
import com.rk.events.AppEvent
import com.rk.events.Events
import com.rk.file.FileOperations
import com.rk.file.FileWrapper
import com.rk.file.child
import com.rk.file.createDirIfNot
import com.rk.file.localDir
import com.rk.packages.StoreManager
import com.rk.packages.model.PackageCache
import com.rk.packages.model.ReviewStats
import com.rk.resources.getFilledString
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.Settings
import com.rk.utils.application
import com.rk.utils.dialogRes
import com.rk.utils.logError
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.MissingFieldException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class IconPackEntry(
    val id: String,
    val manifest: IconPackManifest,
    val downloads: Int? = null,
    val size: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val rating: ReviewStats,
)

val currentIconPack = mutableStateOf<LocalIconPack?>(null)
val iconPackDir = localDir().child("icon_pack").also { it.createDirIfNot() }

class IconPackManager(private val context: Application) : CoroutineScope by CoroutineScope(Dispatchers.IO) {
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        allowTrailingComma = true
    }

    private val _localIconPacks = MutableStateFlow<Map<String, LocalIconPack>>(emptyMap())
    val localIconPacks: StateFlow<Map<String, LocalIconPack>> = _localIconPacks.asStateFlow()
    private val _storeIconPacks = MutableStateFlow<Map<String, StoreIconPack>>(emptyMap())
    val storeIconPacks: StateFlow<Map<String, StoreIconPack>> = _storeIconPacks.asStateFlow()

    fun isInstalled(id: String) = localIconPacks.value.containsKey(id)

    fun getIconPackPackage(id: String): IconPackPackage? {
        val local = localIconPacks.value[id]
        val store = storeIconPacks.value[id]

        return when {
            local != null && store != null -> UpdatableIconPack(local, store)
            local != null -> local
            store != null -> store
            else -> null
        }
    }

    fun getSyncedIconPacks(): List<IconPackPackage> {
        val allIds = localIconPacks.value.keys + storeIconPacks.value.keys
        return allIds.mapNotNull { getIconPackPackage(it) }
    }

    private suspend fun calcSize(dir: File): Long {
        return FileOperations.calculateContent(FileWrapper(dir)).totalSize
    }

    private fun resolveCache(dir: File): PackageCache {
        val cacheFile = dir.resolve("cache.json")

        if (!cacheFile.exists() || !cacheFile.isFile) {
            return PackageCache()
        }

        return runCatching {
            json.decodeFromString<PackageCache>(cacheFile.readText())
        }
            .getOrElse { PackageCache() }
    }

    private fun writeCache(dir: File, cache: PackageCache) {
        val cacheFile = dir.resolve("cache.json")
        cacheFile.writeText(json.encodeToString(cache))
    }

    suspend fun invalidateSize(pkg: IconPackPackage) {
        if (pkg is StoreIconPack) return

        withContext(Dispatchers.IO) {
            val dir = iconPackDir.resolve(pkg.id)
            val cache = resolveCache(dir)
            val newSize = calcSize(dir)
            writeCache(dir, cache.copy(size = newSize))

            withContext(Dispatchers.Main) { localIconPacks.value[pkg.id]?.size = newSize }
        }
    }

    /**
     * Installs the icon pack package at [xedFile].
     *
     * @return the id of the installed icon pack, or null when the package could not be installed (or is waiting for the
     *   user to accept an incompatible-version warning).
     */
    suspend fun installIconPack(xedFile: File): String? =
        withContext(Dispatchers.IO) {
            val tempDir = File(context.cacheDir, "icon_temp_${System.currentTimeMillis()}")
            tempDir.mkdirs()

            try {
                XedPackage.extract(xedFile, tempDir)
                installIconPackFromDir(tempDir)
            } finally {
                tempDir.deleteRecursively()
            }
        }

    private suspend fun installIconPackFromDir(dir: File): String? {
        val iconPackManifest = validateIconPack(dir) ?: return null

        val packageName = application!!.packageName
        val packageManager = application!!.packageManager
        val currentVersionCode = PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(packageName, 0))
        if (iconPackManifest.minAppVersion != null && iconPackManifest.minAppVersion.toLong() > currentVersionCode) {
            dialogRes(
                activity = SettingsActivity.instance,
                title = strings.warning.getString(),
                msg = strings.incompatible_icon_pack_warning.getString(),
                cancelRes = strings.cancel,
                okRes = strings.continue_action,
                onOk = { DefaultScope.launch { writeIconPackToDisk(iconPackManifest, dir) } },
            )
            return null
        }

        writeIconPackToDisk(iconPackManifest, dir)
        return iconPackManifest.id
    }

    private suspend fun writeIconPackToDisk(iconPackManifest: IconPackManifest, dir: File) {
        val installDir = iconPackDir.child(iconPackManifest.id)

        var oldCreatedAt: Long? = null
        if (installDir.exists()) {
            oldCreatedAt = resolveCache(installDir).createdAt
            uninstallIconPack(iconPackManifest.id)
        }

        dir.copyRecursively(installDir, overwrite = true)

        val size = calcSize(installDir)
        val newCache =
            PackageCache(
                createdAt = oldCreatedAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                size = size,
            )
        writeCache(installDir, newCache)

        indexLocalPacks()
    }

    @OptIn(ExperimentalSerializationApi::class)
    internal fun validateIconPack(dir: File): IconPackManifest? {
        val iconPackJson = dir.resolve("manifest.json")
        if (!iconPackJson.exists()) {
            dialogRes(
                SettingsActivity.instance,
                strings.icon_pack_install_failed.getString(),
                strings.manifest_missing.getString(),
                cancelable = false,
            )

            return null
        }
        val iconPackManifest = runCatching {
            json.decodeFromString<IconPackManifest>(iconPackJson.readText())
        }
            .getOrElse { e ->
                if (e is MissingFieldException) {
                    val fields = e.missingFields.joinToString("\n") { "• $it" }
                    dialogRes(
                        SettingsActivity.instance,
                        strings.icon_pack_install_failed.getString(),
                        strings.manifest_missing_fields.getFilledString(fields),
                        cancelable = false,
                    )
                    return null
                }
                dialogRes(
                    SettingsActivity.instance,
                    strings.icon_pack_install_failed.getString(),
                    e.localizedMessage ?: strings.unknown_err.getString(),
                    cancelable = false,
                )
                return null
            }

        return iconPackManifest
    }

    suspend fun uninstallIconPack(iconPackId: String) {
        val iconPack = localIconPacks.value[iconPackId] ?: return
        if (currentIconPack.value == iconPack) {
            withContext(Dispatchers.Main) {
                currentIconPack.value = null
                Settings.icon_pack = ""

                DefaultScope.launch { Events.publish(AppEvent.IconPackChanged(null, iconPack)) }
            }
        }
        withContext(Dispatchers.IO) { File(iconPack.installPath).deleteRecursively() }
        _localIconPacks.update { it - iconPackId }
    }

    suspend fun indexStoreIconPacks() =
        withContext(Dispatchers.IO) {
            val packsList = runCatching { StoreManager.fetchIconPacks() }.getOrNull() ?: return@withContext
            val newPacks = packsList.associateBy({ it.id }, { StoreIconPack(it) })
            withContext(Dispatchers.Main) { _storeIconPacks.value = newPacks }
        }

    suspend fun indexLocalPacks() = mutex.withLock {
        val newLocal = mutableMapOf<String, LocalIconPack>()
        withContext(Dispatchers.IO) {
            iconPackDir.listFiles()?.forEach { dir ->
                if (dir.isDirectory) {
                    val manifestJson = dir.resolve("manifest.json")
                    if (manifestJson.exists()) {
                        runCatching {
                            val iconPackManifest = json.decodeFromString<IconPackManifest>(manifestJson.readText())
                            val cache = resolveCache(dir)
                            val size = cache.size ?: calcSize(dir).also { writeCache(dir, cache.copy(size = it)) }

                            val iconPack =
                                LocalIconPack(
                                    manifest = iconPackManifest,
                                    installPath = dir.absolutePath,
                                    createdAt = cache.createdAt,
                                    updatedAt = cache.updatedAt,
                                    initSize = size,
                                )
                            newLocal[iconPackManifest.id] = iconPack
                        }
                            .onFailure { logError(it, "Failed to index local icon pack") }
                    }
                }
            }
        }
        withContext(Dispatchers.Main) { _localIconPacks.value = newLocal }

        if (Settings.icon_pack.isNotEmpty()) {
            currentIconPack.value = localIconPacks.value[Settings.icon_pack]
        }
    }
}
