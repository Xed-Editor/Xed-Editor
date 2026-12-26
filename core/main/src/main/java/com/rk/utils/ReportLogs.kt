package com.rk.utils

import android.app.Activity
import android.content.Context
import com.rk.extension.ActivityProvider
import com.rk.resources.getString
import com.rk.resources.strings
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

fun reportLogs(
    context: Context,
    logText: String,
    issueTitle: String,
    copyLabel: String,
    repository: String? = null,
) {
    val baseUrl =
        if (!repository.isNullOrEmpty()) {
            repository.removeSuffix("/")
        } else {
            "https://github.com/Xed-Editor/Xed-Editor"
        }
    if (SourceCodeProvider.fromUrl(baseUrl) != SourceCodeProvider.GitHub) {
        context.openUrl(baseUrl)
        return
    }

    val encodedTitle = URLEncoder.encode(issueTitle, StandardCharsets.UTF_8.toString())
    val urlStart = "$baseUrl/issues/new?title=$encodedTitle&body="
    val url = urlStart + URLEncoder.encode("```log \n$logText\n ```", StandardCharsets.UTF_8.toString())
    if (url.length > 2048) {
        val trimmedUrl =
            urlStart + URLEncoder.encode("```log \nPaste the logs here\n ```", StandardCharsets.UTF_8.toString())
        dialogRes(
            activity = context as? Activity ?: ActivityProvider.currentActivity,
            title = strings.logs_too_long.getString(),
            msg = strings.logs_too_long_desc.getString(),
            okRes = strings.continue_action,
            onOk = {
                copyToClipboard(copyLabel, logText, true)
                context.openUrl(trimmedUrl)
            },
            cancelable = false,
        )
        return
    }
    context.openUrl(url)
}
