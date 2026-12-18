package com.rk.file

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.nio.charset.Charset
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NetWrapper(private val url: URL) : FileObject {
    private fun openConnection(): URLConnection {
        return url.openConnection().apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            if (this is HttpURLConnection) requestMethod = "GET"
        }
    }

    private fun URLConnection.closeQuietly() {
        if (this is HttpURLConnection) runCatching { disconnect() }
    }

    override suspend fun listFiles(): List<FileObject> = emptyList()

    override suspend fun isDirectory(): Boolean = false

    override suspend fun isFile(): Boolean = true

    override suspend fun getName(): String {
        return url.path.substringAfterLast('/', "")
    }

    override suspend fun getExtension(): String {
        return MimeTypeMap.getFileExtensionFromUrl(url.toString())
    }

    override suspend fun getParentFile(): FileObject? {
        val path = url.path
        val parent = path.substringBeforeLast('/', "")
        if (parent.isEmpty()) return null
        return NetWrapper(URL(url.protocol, url.host, url.port, parent))
    }

    override suspend fun exists(): Boolean =
        withContext(Dispatchers.IO) {
            val connection = openConnection()
            try {
                if (connection is HttpURLConnection) {
                    connection.connect()
                    connection.responseCode in 200..299
                } else {
                    connection.getInputStream().use { true }
                }
            } catch (e: Exception) {
                false
            } finally {
                connection.closeQuietly()
            }
        }

    override suspend fun createNewFile(): Boolean = false

    override suspend fun getCanonicalPath(): String = url.toString()

    override suspend fun mkdir(): Boolean = false

    override suspend fun mkdirs(): Boolean = false

    override suspend fun writeText(text: String) {
        throw UnsupportedOperationException("URL is read-only")
    }

    override suspend fun getInputStream(): InputStream {
        return withContext(Dispatchers.IO) { url.openStream() }
    }

    override suspend fun <R> useInputStream(block: suspend (InputStream) -> R): R {
        return withContext(Dispatchers.IO) { url.openStream().use { block(it) } }
    }

    override suspend fun getOutputStream(append: Boolean): OutputStream {
        throw UnsupportedOperationException("URL is read-only")
    }

    override suspend fun getAbsolutePath(): String = url.toString()

    override suspend fun length(): Long =
        withContext(Dispatchers.IO) {
            val connection = openConnection()
            try {
                runCatching { connection.contentLengthLong }.getOrDefault(0L)
            } finally {
                connection.closeQuietly()
            }
        }

    override suspend fun lastModified(): Long? =
        withContext(Dispatchers.IO) {
            val connection = openConnection()
            try {
                runCatching { connection.lastModified }.getOrNull()?.takeIf { it > 0L }
            } finally {
                connection.closeQuietly()
            }
        }

    override suspend fun delete(): Boolean = false

    override suspend fun toUri(): Uri = Uri.parse(url.toString())

    override suspend fun getMimeType(context: Context): String? {
        val ext = MimeTypeMap.getFileExtensionFromUrl(url.toString())
        return if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase(Locale.getDefault()))
        } else {
            null
        }
    }

    override suspend fun renameTo(string: String): Boolean = false

    override suspend fun hasChild(name: String): Boolean = false

    override suspend fun createChild(createFile: Boolean, name: String): FileObject? = null

    override suspend fun canWrite(): Boolean = false

    override suspend fun canRead(): Boolean = true

    override suspend fun canExecute(): Boolean = false

    override suspend fun getChild(name: String): FileObject {
        throw UnsupportedOperationException("URL is not a directory")
    }

    override suspend fun readText(): String = useInputStream { it.reader().buffered().readText() }

    override suspend fun readText(charset: Charset): String = useInputStream {
        it.reader(charset).buffered().readText()
    }

    override suspend fun writeText(content: String, charset: Charset): Boolean = false

    override suspend fun isSymlink(): Boolean = false
}
