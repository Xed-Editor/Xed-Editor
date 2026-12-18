package com.rk.file

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import com.rk.resources.strings
import com.rk.utils.toast
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FileWrapper(var file: File) : FileObject {
    override suspend fun listFiles(): List<FileObject> =
        withContext(Dispatchers.IO) {
            val list = file.listFiles()
            if (list.isNullOrEmpty()) {
                return@withContext emptyList()
            }
            return@withContext list.map { f -> FileWrapper(f) }
        }

    override suspend fun isDirectory(): Boolean = withContext(Dispatchers.IO) { file.isDirectory }

    override suspend fun getCanonicalPath(): String =
        withContext(Dispatchers.IO) {
            return@withContext file.canonicalPath
        }

    override suspend fun writeText(content: String, charset: Charset): Boolean =
        withContext(Dispatchers.IO) {
            if (canWrite().not()) {
                toast(strings.permission_denied)
                return@withContext false
            }
            withContext(Dispatchers.IO) { file.writeText(content, charset) }

            return@withContext true
        }

    override suspend fun isFile(): Boolean = withContext(Dispatchers.IO) { file.isFile }

    override suspend fun getName(): String = file.name

    override suspend fun getExtension(): String = file.extension

    override suspend fun getParentFile(): FileObject? =
        withContext(Dispatchers.IO) {
            return@withContext file.parentFile?.let { FileWrapper(it) }
        }

    override suspend fun exists(): Boolean =
        withContext(Dispatchers.IO) {
            return@withContext file.exists()
        }

    override suspend fun createNewFile(): Boolean =
        withContext(Dispatchers.IO) {
            return@withContext file.createNewFile()
        }

    override suspend fun mkdir(): Boolean =
        withContext(Dispatchers.IO) {
            return@withContext file.mkdir()
        }

    override suspend fun mkdirs(): Boolean =
        withContext(Dispatchers.IO) {
            return@withContext file.mkdirs()
        }

    override suspend fun writeText(text: String) =
        withContext(Dispatchers.IO) {
            return@withContext file.writeText(text)
        }

    override suspend fun getInputStream(): InputStream =
        withContext(Dispatchers.IO) {
            return@withContext FileInputStream(file)
        }

    override suspend fun <R> useInputStream(block: suspend (InputStream) -> R): R {
        return withContext(Dispatchers.IO) { FileInputStream(file).use { block(it) } }
    }

    override suspend fun getOutputStream(append: Boolean): OutputStream =
        withContext(Dispatchers.IO) {
            return@withContext if (append) {
                FileOutputStream(file, true)
            } else {
                FileOutputStream(file, false).also { it.channel.truncate(0) }
            }
        }

    override suspend fun getAbsolutePath(): String = file.absolutePath

    override suspend fun length(): Long =
        withContext(Dispatchers.IO) {
            return@withContext file.length()
        }

    override suspend fun delete(): Boolean =
        withContext(Dispatchers.IO) {
            return@withContext if (isDirectory()) {
                file.deleteRecursively()
            } else {
                file.delete()
            }
        }

    override suspend fun toUri(): Uri =
        withContext(Dispatchers.IO) {
            return@withContext file.toUri()
        }

    override suspend fun getMimeType(context: Context): String? =
        withContext(Dispatchers.IO) {
            val uri: Uri = Uri.fromFile(file)
            val extension = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
            return@withContext if (extension != null) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase(Locale.getDefault()))
            } else {
                context.contentResolver.getType(uri)
            }
        }

    override suspend fun renameTo(string: String): Boolean =
        withContext(Dispatchers.IO) {
            val newFile = File(file.parentFile, string)
            return@withContext file.renameTo(newFile).also { this@FileWrapper.file = newFile }
        }

    override suspend fun hasChild(name: String): Boolean =
        withContext(Dispatchers.IO) {
            return@withContext File(file, name).exists()
        }

    override suspend fun createChild(createFile: Boolean, name: String): FileObject =
        withContext(Dispatchers.IO) {
            if (name.isBlank()) {
                throw IllegalArgumentException("Name cannot be blank")
            }
            return@withContext if (createFile) {
                FileWrapper(File(file, name)).createFileIfNot()
            } else {
                FileWrapper(File(file, name)).createDirIfNot()
            }
        }

    override suspend fun canWrite(): Boolean = withContext(Dispatchers.IO) { file.canWrite() }

    override suspend fun canRead(): Boolean = withContext(Dispatchers.IO) { file.canRead() }

    override suspend fun canExecute(): Boolean = withContext(Dispatchers.IO) { file.canExecute() }

    override suspend fun lastModified(): Long? =
        withContext(Dispatchers.IO) { file.lastModified().takeIf { it != 0L } }

    override suspend fun getChild(name: String): FileObject? =
        withContext(Dispatchers.IO) {
            val child = File(file, name)
            FileWrapper(child).takeIf { child.exists() }
        }

    override suspend fun readText(): String = withContext(Dispatchers.IO) { file.readText() }

    override suspend fun readText(charset: Charset): String =
        withContext(Dispatchers.IO) { file.readText(charset = charset) }

    override suspend fun isSymlink(): Boolean =
        withContext(Dispatchers.IO) { Files.isSymbolicLink(file.toPath()) }

    override fun hashCode(): Int {
        return file.hashCode()
    }

    override fun toString(): String = file.absolutePath

    override fun equals(other: Any?): Boolean {
        if (other !is FileWrapper) {
            return false
        }
        return other.file == file
    }
}
