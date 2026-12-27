package com.rk.extension.manager

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import com.rk.DefaultScope
import com.rk.common.XedPackage
import com.rk.events.Events
import com.rk.extension.Extension
import com.rk.extension.ExtensionAPI
import com.rk.extension.ExtensionCrashHandler
import com.rk.extension.ExtensionCrashInfo
import com.rk.extension.ExtensionError
import com.rk.extension.ExtensionEvent
import com.rk.extension.InstallResult
import com.rk.extension.LocalExtension
import com.rk.extension.StoreExtension
import com.rk.extension.UpdatableExtension
import com.rk.extension.findExtensionApk
import com.rk.extension.loader.LoadScenario
import com.rk.extension.loader.load
import com.rk.extension.loader.onExtensionFailure
import com.rk.extension.model.ExtensionId
import com.rk.extension.model.ExtensionManifest
import com.rk.extension.scanner.ExtensionScanner
import com.rk.extension.scanner.ScanApproval
import com.rk.extension.store.ExtensionStoreApi
import com.rk.file.FileOperations
import com.rk.file.FileWrapper
import com.rk.packages.model.PackageCache
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.extension.clearCrashedExtensionLogs
import com.rk.settings.extension.storeCrashedExtensionLogs
import com.rk.utils.errorDialog
import com.rk.utils.logError
import com.rk.utils.logInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

private val Context.localDir: File
    get() = filesDir.parentFile!!.resolve("local").apply { if (!exists()) mkdirs() }

val Context.extensionDir: File
    get() = localDir.resolve("extensions").apply { if (!exists()) mkdirs() }

internal fun Context.compiledDexDir() = extensionDir.resolve("oat")

data class LoadedExtension(val api: ExtensionAPI, val scope: CoroutineScope)

open class ExtensionManager(private val context: Application) : CoroutineScope by CoroutineScope(Dispatchers.IO) {
    private val mutex = Mutex()
    private val _installedExtensions = MutableStateFlow<Map<ExtensionId, LocalExtension>>(emptyMap())
    val installedExtensions: StateFlow<Map<ExtensionId, LocalExtension>> = _installedExtensions.asStateFlow()
    private val _storeExtension = MutableStateFlow<Map<ExtensionId, StoreExtension>>(emptyMap())
    val storeExtension: StateFlow<Map<ExtensionId, StoreExtension>> = _storeExtension.asStateFlow()
    private val json = Json {
        ignoreUnknownKeys = true
        allowTrailingComma = true
    }

    private val _loadedExtensions = MutableStateFlow<Map<LocalExtension, LoadedExtension?>>(emptyMap())
    val loadedExtensions: StateFlow<Map<LocalExtension, LoadedExtension?>> = _loadedExtensions.asStateFlow()

    private val disabledPrefs by lazy { context.getSharedPreferences("disabled_extensions", Context.MODE_PRIVATE) }

    private val _crashedExtensions = MutableStateFlow<Set<ExtensionId>>(emptySet())
    val crashedExtensions: StateFlow<Set<ExtensionId>> = _crashedExtensions.asStateFlow()

    private val _restartingExtensions = MutableStateFlow<Set<ExtensionId>>(emptySet())
    val restartingExtensions: StateFlow<Set<ExtensionId>> = _restartingExtensions.asStateFlow()

    init {
        _crashedExtensions.value = disabledPrefs.all.filterValues { it == true }.keys
    }

    fun isExtensionCrashed(extension: Extension): Boolean = isExtensionCrashed(extension.id)

    fun isExtensionCrashed(extensionId: ExtensionId): Boolean = extensionId in _crashedExtensions.value

    fun setExtensionCrashed(extension: Extension, disabled: Boolean) {
        disabledPrefs.edit { putBoolean(extension.id, disabled) }
        _crashedExtensions.update { if (disabled) it + extension.id else it - extension.id }
        if (disabled) {
            launch {
                Events.publish(ExtensionEvent.Crashed(extension))
                storeCrashedExtensionLogs(context, extension.id)
            }
        } else {
            ExtensionCrashHandler.clearCrashState(extension.id)
            launch { clearCrashedExtensionLogs(context, extension.id) }
        }
    }

    /** Marks [extension] as crashed, disposes any active instance and stops its coroutines. */
    fun handleExtensionCrash(extension: LocalExtension) {
        setExtensionCrashed(extension, true)
        ExtensionCrashHandler.unregisterExtension(extension.id)

        val loaded = loadedExtensions.value[extension] ?: return
        runCatching { loaded.api.onDispose() }
            .onFailure { logError(it, "Extension '${extension.name}' failed in onDispose after crashing") }
        loaded.scope.cancel()
        _loadedExtensions.update { it - extension }
    }

    /** Handles an extension crash reported by [ExtensionCrashHandler] from any thread. */
    fun handleExtensionCrash(info: ExtensionCrashInfo) {
        installedExtensions.value[info.id]?.let(::handleExtensionCrash)
    }

    /** Unloads the currently running instance of [extension], if any, before loading it again. */
    private fun unloadExtension(extension: LocalExtension) {
        ExtensionCrashHandler.unregisterExtension(extension.id)
        val loaded = loadedExtensions.value[extension] ?: return
        runCatching { loaded.api.onDispose() }
            .onFailure { logError(it, "Extension '${extension.name}' failed in onDispose while restarting") }
        loaded.scope.cancel()
        _loadedExtensions.update { it - extension }
    }

    /**
     * Re-enables and restarts a single installed extension.
     *
     * Clears any crash state, disposes the currently loaded instance and loads the extension again.
     */
    suspend fun respawnExtension(extensionId: ExtensionId): Result<ExtensionAPI> =
        try {
            _restartingExtensions.update { it + extensionId }
            withContext(Dispatchers.IO) {
                val extension =
                    installedExtensions.value[extensionId]
                        ?: return@withContext Result.failure(
                            IllegalStateException("Extension '$extensionId' is not installed"),
                        )

                unloadExtension(extension)
                setExtensionCrashed(extension, false)
                extension.load(context, LoadScenario.NONE).onExtensionFailure(extension)
            }
        } finally {
            _restartingExtensions.update { it - extensionId }
        }

    internal fun forgetExtension(extensionId: ExtensionId) {
        _installedExtensions.update { it - extensionId }
        disabledPrefs.edit { remove(extensionId) }
        _crashedExtensions.update { it - extensionId }
        ExtensionCrashHandler.unregisterExtension(extensionId)
        ExtensionCrashHandler.clearCrashState(extensionId)
    }

    fun isInstalled(extensionId: ExtensionId) = installedExtensions.value.containsKey(extensionId)

    fun getExtension(extensionId: ExtensionId): Extension? {
        val local = installedExtensions.value[extensionId]
        val store = storeExtension.value[extensionId]

        return when {
            local != null && store != null -> UpdatableExtension(local, store)
            local != null -> local
            store != null -> store
            else -> null
        }
    }

    fun getSyncedExtensions(): List<Extension> {
        val allIds = installedExtensions.value.keys + storeExtension.value.keys
        return allIds.mapNotNull { id -> getExtension(id) }
    }

    fun getLocalExtensions(): List<Extension> {
        return getSyncedExtensions().filterIsInstance<LocalExtension>()
    }

    fun getStoreExtensions(): List<Extension> {
        return getSyncedExtensions().filter { it is StoreExtension || it is UpdatableExtension }
    }

    fun clearLoadedExtensions() {
        _loadedExtensions.value = emptyMap()
    }

    fun registerLoadedExtension(extension: LocalExtension, loaded: LoadedExtension) {
        _loadedExtensions.update { it + (extension to loaded) }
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
        runCatching {
            val cacheFile = dir.resolve("cache.json")
            cacheFile.writeText(json.encodeToString(cache))
        }
            .onFailure { logError(it) }
    }

    suspend fun invalidateSize(extension: Extension) {
        if (extension is StoreExtension) return

        withContext(Dispatchers.IO) {
            val dir = context.extensionDir.resolve(extension.id)
            val cache = resolveCache(dir)
            val newSize = calcSize(dir)
            writeCache(dir, cache.copy(size = newSize))

            withContext(Dispatchers.Main) { installedExtensions.value[extension.id]?.size = newSize }
        }
    }

    suspend fun indexLocalExtensions() = mutex.withLock {
        logInfo("Indexing local extensions...")
        val newExtensions =
            withContext(Dispatchers.IO) {
                val map = mutableMapOf<ExtensionId, LocalExtension>()
                val extensionFolders = context.extensionDir.listFiles()?.filter { it.isDirectory }
                extensionFolders?.forEach { dir ->
                    val extensionJson = dir.resolve("manifest.json")

                    if (extensionJson.exists()) {
                        runCatching {
                            val extensionManifest = json.decodeFromString<ExtensionManifest>(extensionJson.readText())
                            val extensionCache = resolveCache(dir)
                            val size =
                                extensionCache.size
                                    ?: calcSize(dir).also { writeCache(dir, extensionCache.copy(size = it)) }
                            val extension =
                                LocalExtension(
                                    manifest = extensionManifest,
                                    installPath = dir.absolutePath,
                                    initSize = size,
                                    createdAt = extensionCache.createdAt,
                                    updatedAt = extensionCache.updatedAt,
                                )
                            map[extensionManifest.id] = extension
                        }
                            .onFailure { logError(it) }
                    }
                }
                map
            }
        withContext(Dispatchers.Main) {
            _installedExtensions.update { current ->
                val retained = current.filterKeys { it in newExtensions }
                retained + newExtensions
            }
        }
    }

    suspend fun indexStoreExtensions() =
        withContext(Dispatchers.IO) {
            val extensions =
                runCatching {
                    ExtensionStoreApi.fetchExtensions()
                }
                    .getOrNull() ?: return@withContext
            val newExtensions = extensions.associate { it.id to StoreExtension(it) }
            withContext(Dispatchers.Main) {
                _storeExtension.update { current ->
                    val retained = current.filterKeys { it in newExtensions }
                    retained + newExtensions
                }
            }
        }

    internal fun validateExtensionDir(dir: File): Result<ExtensionManifest> {
        val extensionJson = dir.resolve("manifest.json")
        if (!extensionJson.exists()) {
            return Result.failure(Exception("Missing manifest.json"))
        }
        val extensionManifest = runCatching {
            json.decodeFromString<ExtensionManifest>(extensionJson.readText())
        }
            .getOrElse { e ->
                return Result.failure(e)
            }

        val hasApk = dir.listFiles()?.any { it.extension == "apk" } == true
        if (!hasApk) {
            return Result.failure(Exception("Missing APK file"))
        }

        return Result.success(extensionManifest)
    }

    suspend fun installExtensionFromZip(
        xedFile: File,
        onScanFindings: ScanApproval? = null,
    ): InstallResult =
        withContext(Dispatchers.IO) {
            logInfo("Installing extension from zip: ${xedFile.name}")
            // Extract to temp dir first
            val tempDir = File(context.cacheDir, "ext_temp_${System.currentTimeMillis()}")
            tempDir.mkdirs()

            try {
                XedPackage.extract(xedFile, tempDir)
                installExtensionFromDir(tempDir, onScanFindings)
            } catch (e: Exception) {
                logError(e)
                InstallResult.ValidationFailed(e)
            } finally {
                tempDir.deleteRecursively()
            }
        }

    suspend fun installExtensionFromDir(
        dir: File,
        onScanFindings: ScanApproval? = null,
    ): InstallResult =
        withContext(Dispatchers.IO) {
            val validation = validateExtensionDir(dir)
            if (validation.isFailure) {
                return@withContext InstallResult.ValidationFailed(validation.exceptionOrNull())
            }

            val extensionInfo = validation.getOrThrow()

            val apk =
                dir.findExtensionApk()
                    ?: return@withContext InstallResult.ValidationFailed(Exception("Missing APK file"))

            val findings =
                try {
                    ExtensionScanner(extensionInfo.id).scan(apk)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logError(e, "Security scan failed for extension '${extensionInfo.name}'")
                    return@withContext InstallResult.Error(ExtensionError.SCAN_FAILED)
                }

            // Let the user review the report first (when a UI is attached), then enforce blocking findings regardless
            // of the decision so a restricted extension can never be installed.
            if (findings.isNotEmpty() && onScanFindings != null && !onScanFindings(extensionInfo.name, findings)) {
                return@withContext InstallResult.Cancelled
            }

            if (findings.any { it.isBlocking }) {
                logError("Extension '${extensionInfo.name}' uses restricted APIs and was not installed")
                return@withContext InstallResult.ScanRejected(findings)
            }

            val targetDir = context.extensionDir.resolve(extensionInfo.id)

            var performedUpdate = false
            var oldCreatedAt: Long? = null
            if (targetDir.exists()) {
                oldCreatedAt = resolveCache(targetDir).createdAt
                uninstallExtension(extensionInfo.id, update = true)
                performedUpdate = true
            }

            val pm = context.packageManager
            val xedVersionCode = PackageInfoCompat.getLongVersionCode(pm.getPackageInfo(context.packageName, 0))

            val minAppVersion = extensionInfo.minAppVersion
            if (minAppVersion != null && xedVersionCode < minAppVersion) {
                return@withContext InstallResult.Error(ExtensionError.OUTDATED_CLIENT)
            }

            dir.copyRecursively(targetDir, overwrite = true)

            val size = calcSize(targetDir)
            val newExtensionCache =
                PackageCache(
                        createdAt = oldCreatedAt ?: System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis(),
                        size = size,
                    )
                    .also { writeCache(targetDir, it) }

            val extension =
                LocalExtension(
                    manifest = extensionInfo,
                    installPath = targetDir.absolutePath,
                    initSize = size,
                    createdAt = newExtensionCache.createdAt,
                    updatedAt = newExtensionCache.updatedAt,
                )
            _installedExtensions.update { it + (extensionInfo.id to extension) }

            Events.publish(ExtensionEvent.Installed(extension))

            InstallResult.Success(extension, performedUpdate)
        }

    suspend fun uninstallExtension(extensionId: ExtensionId, update: Boolean = false) =
        withContext(Dispatchers.IO) {
            logInfo("Uninstalling extension: $extensionId (update=$update)")
            try {
                val extension =
                    installedExtensions.value[extensionId]
                        ?: return@withContext Result.failure(Exception("Extension not found"))

                val loadedExtension = loadedExtensions.value[extension]
                runCatching {
                    loadedExtension?.api?.onDispose()
                    if (update) {
                        loadedExtension?.api?.beforeUpdate()
                    } else {
                        loadedExtension?.api?.onUninstalled()
                    }
                }
                    .onFailure { errorDialog(title = strings.ext_cleanup_failed.getString(), throwable = it) }
                loadedExtensions.value[extension]?.scope?.cancel()

                val extensionDir = File(extension.installPath)
                if (!extensionDir.exists()) {
                    return@withContext Result.failure(Exception("Extension directory not found"))
                }

                extensionDir.deleteRecursively()
                _installedExtensions.update { it - extensionId }

                DefaultScope.launch { Events.publish(ExtensionEvent.Uninstalled(extension, update)) }

                context.compiledDexDir().deleteWithPackageName(extension.manifest.id)
                disabledPrefs.edit { remove(extensionId) }
                _crashedExtensions.update { it - extensionId }
                ExtensionCrashHandler.unregisterExtension(extensionId)
                ExtensionCrashHandler.clearCrashState(extensionId)

                Result.success(Unit)
            } catch (err: Exception) {
                Result.failure(Exception("Failed to uninstall extension: ${err.message}", err))
            }
        }

    private fun File.deleteWithPackageName(pkgName: String) {
        if (isDirectory) {
            listFiles()?.forEach { it.deleteWithPackageName(pkgName) }
            delete()
        } else if (name.startsWith(pkgName)) delete()
    }
}
