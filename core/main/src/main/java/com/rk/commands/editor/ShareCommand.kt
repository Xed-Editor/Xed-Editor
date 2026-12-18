package com.rk.commands.editor

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.rk.DefaultScope
import com.rk.commands.EditorFileActionContext
import com.rk.commands.EditorFileCommand
import com.rk.file.FileWrapper
import com.rk.icons.Icon
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.utils.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ShareCommand : EditorFileCommand() {
    override val id: String = "editor.share"

    override fun getLabel(): String = strings.share.getString()

    override fun execute(context: EditorFileActionContext) {
        val activity = context.currentActivity
        val file = context.file

        DefaultScope.launch {
            val prepared =
                withContext(Dispatchers.IO) {
                    if (file.getAbsolutePath().contains(activity.filesDir.parentFile!!.absolutePath)) {
                        return@withContext null
                    }

                    val fileUri =
                        if (file is FileWrapper) {
                            FileProvider.getUriForFile(
                                activity as Context,
                                "${activity.packageName}.fileprovider",
                                file.file,
                            )
                        } else {
                            file.toUri()
                        }
                    val mimeType = activity.contentResolver.getType(fileUri) ?: "*/*"
                    Intent(Intent.ACTION_SEND).apply {
                        type = mimeType
                        setDataAndType(fileUri, mimeType)
                        putExtra(Intent.EXTRA_STREAM, fileUri)
                        flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    }
                }

            withContext(Dispatchers.Main) {
                if (prepared == null) {
                    toast(strings.permission_denied)
                } else {
                    activity.startActivity(Intent.createChooser(prepared, "Share file"))
                }
            }
        }
    }

    override fun getIcon(): Icon = Icon.ResourceIcon(drawables.send)
}
