package com.rk.packages

import com.rk.account.AccountManager.accessToken
import com.rk.common.PackageType
import com.rk.extension.api.RestrictedAPI
import com.rk.icons.pack.IconPackEntry
import com.rk.packages.model.DeleteReviewResponse
import com.rk.packages.model.PostReviewResponse
import com.rk.packages.model.Review
import com.rk.packages.model.ReviewPostBody
import com.rk.theme.ThemeEntry
import com.rk.utils.logError
import com.rk.utils.okHttpClient
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private const val THEMES_API_BASE = "https://xed-editor.app/api/themes"
private const val ICONPACKS_API_BASE = "https://xed-editor.app/api/icon-packs"
private const val REVIEWS_API_BASE = "https://xed-editor.app/api/reviews"

@Serializable private data class ThemeListResponse(val themes: List<ThemeEntry>)

@Serializable private data class IconPackListResponse(val iconPacks: List<IconPackEntry>)

/**
 * Package-type agnostic half of the store client.
 *
 * Owns the remote registry access for themes and icon packs plus the download/install bookkeeping shared by every store
 * section. Extension-specific registry access lives with the extensions feature (see
 * `com.rk.extension.store.ExtensionStoreApi`), so this class stays usable when that feature is not bundled.
 */
object StoreManager {
    private val client: OkHttpClient = okHttpClient

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    fun setDownloadProgress(id: String, progress: Float) {
        _downloadProgress.update { it + (id to progress) }
    }

    fun clearDownloadProgress(id: String) {
        _downloadProgress.update { it - id }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        allowTrailingComma = true
    }

    suspend fun downloadFileWithProgress(
        url: String,
        destFile: File,
        onProgress: (progress: Float) -> Unit,
    ): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val totalBytes = response.body.contentLength()
                    destFile.parentFile?.mkdirs()
                    response.body.byteStream().use { input ->
                        destFile.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var bytesRead: Int
                            var totalBytesRead = 0L
                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                output.write(buffer, 0, bytesRead)
                                totalBytesRead += bytesRead
                                if (totalBytes > 0) {
                                    val progress = totalBytesRead.toFloat() / totalBytes
                                    onProgress(progress)
                                } else {
                                    onProgress(-1f)
                                }
                            }
                        }
                    }
                }
                true
            }
                .onFailure { logError(it) }
                .getOrElse { false }
        }

    fun themeDownloadUrl(id: String): String = "$THEMES_API_BASE/$id/theme.xed"

    fun iconPackDownloadUrl(id: String): String = "$ICONPACKS_API_BASE/$id/iconpack.zip"

    fun getThemeIconUrl(id: String): String = "$THEMES_API_BASE/$id/icon.png"

    fun getThemeReadmeUrl(id: String): String = "$THEMES_API_BASE/$id/README.md"

    fun getThemeChangelogUrl(id: String): String = "$THEMES_API_BASE/$id/CHANGELOG.md"

    fun getIconPackIconUrl(id: String): String = "$ICONPACKS_API_BASE/$id/icon.png"

    fun getIconPackReadmeUrl(id: String): String = "$ICONPACKS_API_BASE/$id/README.md"

    fun getIconPackChangelogUrl(id: String): String = "$ICONPACKS_API_BASE/$id/CHANGELOG.md"

    /** URL of the reviews endpoint for one package, e.g. `.../reviews?packageId=foo&packageType=theme`. */
    fun reviewsUrl(type: PackageType, id: String): HttpUrl =
        REVIEWS_API_BASE.toHttpUrl()
            .newBuilder()
            .addQueryParameter("packageId", id)
            .addQueryParameter("packageType", type.value)
            .build()

    @RestrictedAPI
    suspend fun postReview(type: PackageType, packageId: String, score: Int, content: String): Review =
        withContext(Dispatchers.IO) {
            val postBody = ReviewPostBody(type.value, packageId, content, score)
            val bodyJson = json.encodeToString(postBody)
            val requestBody = bodyJson.toRequestBody("application/json".toMediaType())

            val req = Request.Builder().url(REVIEWS_API_BASE).accessToken().post(requestBody).build()
            return@withContext client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val jsonString = res.body.string()
                json.decodeFromString<PostReviewResponse>(jsonString).review
            }
        }

    @RestrictedAPI
    suspend fun deleteReview(reviewId: Int) =
        withContext(Dispatchers.IO) {
            val url = REVIEWS_API_BASE.toHttpUrl().newBuilder().addQueryParameter("id", reviewId.toString()).build()

            val req = Request.Builder().url(url).accessToken().delete().build()
            return@withContext client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val jsonString = res.body.string()
                val success = json.decodeFromString<DeleteReviewResponse>(jsonString).success
                if (!success) throw Exception("Delete review failed")
            }
        }

    private suspend fun requestJson(url: String, authenticated: Boolean = false): String {
        val req = Request.Builder().url(url).apply { if (authenticated) accessToken() }.build()
        return client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            res.body.string()
        }
    }

    private fun mineUrl(base: String): String =
        base.toHttpUrl().newBuilder().addQueryParameter("mine", "true").build().toString()

    suspend fun fetchThemes(): List<ThemeEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jsonString = requestJson(THEMES_API_BASE)
                json.decodeFromString<ThemeListResponse>(jsonString).themes
            }
                .onFailure { logError(it) }
                .getOrElse { emptyList() }
        }

    suspend fun fetchIconPacks(): List<IconPackEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jsonString = requestJson(ICONPACKS_API_BASE)
                json.decodeFromString<IconPackListResponse>(jsonString).iconPacks
            }
                .onFailure { logError(it) }
                .getOrElse { emptyList() }
        }

    suspend fun fetchMyThemes(): List<ThemeEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jsonString = requestJson(mineUrl(THEMES_API_BASE), authenticated = true)
                json.decodeFromString<ThemeListResponse>(jsonString).themes
            }
                .onFailure { logError(it) }
                .getOrElse { emptyList() }
        }

    suspend fun fetchMyIconPacks(): List<IconPackEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jsonString = requestJson(mineUrl(ICONPACKS_API_BASE), authenticated = true)
                json.decodeFromString<IconPackListResponse>(jsonString).iconPacks
            }
                .onFailure { logError(it) }
                .getOrElse { emptyList() }
        }
}
