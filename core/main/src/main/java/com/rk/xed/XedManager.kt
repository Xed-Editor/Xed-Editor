package com.rk.xed

import com.rk.file.FileObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object XedManager {
    /** Returns the `.xed` directory within the project root. */
    suspend fun getXedDir(projectRoot: FileObject): FileObject? {
        return withContext(Dispatchers.IO) { projectRoot.getChild(".xed") }
    }

    /** Returns the `runner.sh` file if it exists in `.xed`. */
    suspend fun getRunScript(projectRoot: FileObject): FileObject? {
        return withContext(Dispatchers.IO) {
            val xedDir = getXedDir(projectRoot)
            if (xedDir != null && xedDir.exists() && xedDir.isDirectory()) {
                val runScript = xedDir.getChild("runner.sh")
                if (runScript != null && runScript.exists() && runScript.isFile()) {
                    return@withContext runScript
                }
            }
            null
        }
    }
}
