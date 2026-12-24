package com.rk.crashhandler

import android.content.Intent
import android.os.Looper
import android.util.Log
import com.rk.extension.ExtensionCrashHandler
import com.rk.file.child
import com.rk.file.createFileIfNot
import com.rk.settings.debugOptions.HarmlessException
import com.rk.utils.application
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

object CrashHandler : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, ex: Throwable) {
        val extensionCrash = runCatching {
            ExtensionCrashHandler.handleCrash(ex)
        }.onFailure { it.printStackTrace() }.getOrDefault(false)

        if (!extensionCrash) {
            runCatching {
                if (
                    ex.message.toString().contains("android.view.View${"$"}BaseSavedState") ||
                        ex.message.toString().contains("android.widget.HorizontalScrollView${"$"}SavedState")
                ) {
                    Log.w("CrashHandler", "Ignoring crash")
                    // return@runCatching
                }

                if (
                    ex.stackTrace.contentToString().contains($$"android.view.View$BaseSavedState") ||
                        ex.stackTrace.contentToString().contains($$"android.widget.HorizontalScrollView$SavedState")
                ) {
                    Log.w("CrashHandler", "Ignoring crash")
                    ex.printStackTrace()
                    // return@runCatching
                }

                val intent = Intent(application!!, CrashActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK

                var cause = ex.cause.toString()
                val prefix = "java.lang.Throwable:"
                if (cause.startsWith(prefix)) {
                    cause = cause.removePrefix(prefix)
                }

                intent.putExtra("force_crash", ex is HarmlessException)
                intent.putExtra("error_cause", cause)
                intent.putExtra("msg", ex.message)

                val stringWriter = StringWriter()
                val printWriter = PrintWriter(stringWriter)
                ex.printStackTrace(printWriter)
                val stackTraceString = stringWriter.toString()

                intent.putExtra("stacktrace", stackTraceString)
                intent.putExtra("thread", thread.name)

                application!!.startActivity(intent)
            }
                .onFailure {
                    it.printStackTrace()
                    exitProcess(1)
                }
        }

        // Try to keep main thread alive
        if (Looper.myLooper() != null) {
            while (true) {
                try {
                    Looper.loop()
                    return
                } catch (t: Throwable) {
                    Thread {
                        t.printStackTrace()
                        logErrorOrExit(t)
                    }
                        .start()
                }
            }
        }
    }

    fun logErrorOrExit(throwable: Throwable) {
        runCatching { application!!.filesDir.child("crash.log").createFileIfNot().appendText(throwable.toString()) }
            .onFailure {
                it.printStackTrace()
                exitProcess(-1)
            }
    }
}
