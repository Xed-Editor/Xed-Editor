package com.rk.file

import android.content.Context
import android.net.Uri
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FileSnapshotTest {
    @Test
    fun snapshotResolvesEveryProviderValueOffTheCallerThread() = runBlocking {
        val callerThread = Thread.currentThread()
        val file = BlockingFileObject()

        val snapshot = file.snapshot()

        assertEquals("remote.txt", snapshot.name)
        assertEquals("/remote.txt", snapshot.path)
        assertNotEquals(callerThread, file.lastThread)
        assertNotEquals(callerThread, file.metadataThreads.last())
        assertNotEquals(0, file.metadataThreads.size)
    }

    @Test
    fun listResolvesChildrenOffTheCallerThread() = runBlocking {
        val callerThread = Thread.currentThread()
        val file = BlockingFileObject(isDirectory = true, children = listOf(BlockingFileObject()))

        val result = file.listSnapshots()

        assertEquals(1, result.size)
        assertNotEquals(callerThread, file.lastThread)
    }

    private class BlockingFileObject(
        private val isDirectory: Boolean = false,
        private val children: List<FileObject> = emptyList(),
    ) : FileObject {
        @Volatile var lastThread: Thread? = null

        val metadataThreads = java.util.Collections.synchronizedList(mutableListOf<Thread>())

        private fun touch() {
            lastThread = Thread.currentThread()
        }

        private fun metadata(): String {
            touch()
            metadataThreads += Thread.currentThread()
            Thread.sleep(10)
            return "value"
        }

        override suspend fun listFiles(): List<FileObject> {
            touch()
            return children
        }

        override suspend fun isDirectory(): Boolean = metadata().isNotEmpty() && isDirectory

        override suspend fun isFile(): Boolean = metadata().isNotEmpty() && !isDirectory

        override suspend fun getName(): String = metadata().let { "remote.txt" }

        override suspend fun getExtension(): String = metadata().let { "txt" }

        override suspend fun getParentFile(): FileObject? = null

        override suspend fun exists(): Boolean = metadata().isNotEmpty()

        override suspend fun createNewFile(): Boolean = metadata().isNotEmpty()

        override suspend fun getCanonicalPath(): String = metadata().let { "/remote.txt" }

        override suspend fun mkdir(): Boolean = metadata().isNotEmpty()

        override suspend fun mkdirs(): Boolean = metadata().isEmpty()

        override suspend fun writeText(text: String) {
            metadata()
        }

        override suspend fun getInputStream(): InputStream = metadata().byteInputStream()

        override suspend fun <R> useInputStream(block: suspend (InputStream) -> R): R =
            metadata().byteInputStream().use { block(it) }

        override suspend fun getOutputStream(append: Boolean): OutputStream = error("read-only")

        override suspend fun getAbsolutePath(): String = metadata().let { "/remote.txt" }

        override suspend fun length(): Long = metadata().length.toLong()

        override suspend fun delete(): Boolean = false

        override suspend fun toUri(): Uri = error("not used")

        override suspend fun getMimeType(context: Context): String? = metadata()

        override suspend fun renameTo(string: String): Boolean = false

        override suspend fun hasChild(name: String): Boolean = metadata().isNotEmpty()

        override suspend fun createChild(createFile: Boolean, name: String): FileObject? = null

        override suspend fun canWrite(): Boolean = metadata().isEmpty()

        override suspend fun canRead(): Boolean = metadata().isNotEmpty()

        override suspend fun canExecute(): Boolean = metadata().isEmpty()

        override suspend fun lastModified(): Long? = metadata().length.toLong()

        override suspend fun getChild(name: String): FileObject? = null

        override suspend fun readText(): String = metadata().let { "content" }

        override suspend fun readText(charset: Charset): String = metadata().let { "content" }

        override suspend fun writeText(content: String, charset: Charset): Boolean = false

        override suspend fun isSymlink(): Boolean = metadata().isEmpty()
    }
}
