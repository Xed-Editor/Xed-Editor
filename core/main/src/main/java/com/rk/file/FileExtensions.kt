package com.rk.file

import android.os.Environment
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.utils.application

private fun getAppropriateNameInternal(absolutePath: String?, name: String): String {
    return if (absolutePath != null && absolutePath == Environment.getExternalStorageDirectory().absolutePath) {
        strings.storage.getString()
    } else if (absolutePath != null && absolutePath == application?.filesDir?.parentFile?.absolutePath) {
        strings.private_files.getString()
    } else {
        name
    }
}

/** Gets a user-friendly display name for this [FileObject]. */
suspend fun FileObject.getAppropriateName(): String {
    return getAppropriateNameInternal(getAbsolutePath(), getName())
}

/** Gets a user-friendly display name for this [FileSnapshot]. */
fun FileSnapshot.getAppropriateName(): String {
    return getAppropriateNameInternal(absolutePath, name)
}

/** Checks whether this [FileObject] is a zip file. */
suspend fun FileObject.isZip(): Boolean {
    return isFile() && getExtension().equals("zip", ignoreCase = true)
}

/** Checks whether this [FileSnapshot] is a zip file. */
fun FileSnapshot.isZip(): Boolean {
    return isFile && extension.equals("zip", ignoreCase = true)
}

/** Checks whether this [FileObject] is a Xed package file. */
suspend fun FileObject.isXedPackage(): Boolean {
    return isFile() && getExtension().equals("xed", ignoreCase = true)
}

/** Checks whether this [FileSnapshot] is a Xed package file. */
fun FileSnapshot.isXedPackage(): Boolean {
    return isFile && extension.equals("xed", ignoreCase = true)
}
