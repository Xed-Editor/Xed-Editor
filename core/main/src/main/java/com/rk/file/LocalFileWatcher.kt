package com.rk.file

import android.os.FileObserver
import com.rk.utils.logError
import java.io.File

/**
 * Watches a set of local directories using [FileObserver].
 *
 * Only directories that exist as real directories are watched. Callbacks run on the FileObserver thread, so callers
 * should hand events off to their own scope instead of doing UI work inside [onEvent].
 */
class LocalFileWatcher(private val onEvent: (directory: String, path: String?, event: Int) -> Unit) {
    companion object {
        const val WATCH_MASK: Int =
            FileObserver.CREATE or
                FileObserver.DELETE or
                FileObserver.MODIFY or
                FileObserver.MOVED_FROM or
                FileObserver.MOVED_TO or
                FileObserver.CLOSE_WRITE or
                FileObserver.ATTRIB or
                FileObserver.DELETE_SELF or
                FileObserver.MOVE_SELF

        const val SELF_EVENTS: Int = FileObserver.DELETE_SELF or FileObserver.MOVE_SELF
        const val STRUCTURAL_EVENTS: Int =
            FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or FileObserver.MOVED_TO
        const val REMOVED_EVENTS: Int = FileObserver.DELETE or FileObserver.MOVED_FROM
        const val CREATED_EVENTS: Int = FileObserver.CREATE or FileObserver.MOVED_TO
    }

    private class Watch(val directory: String, val observer: FileObserver)

    private val watches = mutableMapOf<String, Watch>()

    @Synchronized
    fun setDirectories(directories: Collection<String>) {
        val target =
            directories
                .asSequence()
                .filter { it.isNotEmpty() }
                .map { File(it).absolutePath }
                .filter { File(it).isDirectory }
                .toSet()

        (watches.keys - target).forEach { path -> watches.remove(path)?.let { stop(it) } }

        (target - watches.keys).forEach { path -> createWatch(path)?.let { watches[path] = it } }
    }

    @Suppress("DEPRECATION")
    private fun createWatch(directory: String): Watch? {
        return runCatching {
            val observer =
                object : FileObserver(directory, WATCH_MASK) {
                    override fun onEvent(event: Int, path: String?) {
                        handleEvent(directory, event, path)
                    }
                }
            observer.startWatching()
            Watch(directory, observer)
        }
            .onFailure { logError(it, "Failed to watch directory $directory") }
            .getOrNull()
    }

    private fun handleEvent(directory: String, event: Int, path: String?) {
        if (event and SELF_EVENTS != 0) {
            synchronized(this) { watches.remove(directory)?.let { stop(it) } }
        }
        onEvent(directory, path, event)
    }

    @Synchronized
    fun close() {
        watches.values.forEach { stop(it) }
        watches.clear()
    }

    private fun stop(watch: Watch) {
        runCatching { watch.observer.stopWatching() }
    }
}
