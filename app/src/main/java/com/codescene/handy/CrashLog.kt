package com.codescene.handy

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Prototype crash catcher: writes the stack trace of an uncaught exception to a file,
 * so the app can show it on the next launch. Then lets Android handle the crash as usual.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val file = File(context.filesDir, FILE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                file.writeText(
                    "CodeScene Handy ${BuildConfig.VERSION_NAME} on Android ${Build.VERSION.RELEASE} (${Build.MODEL})\n" +
                        "${Instant.now()} thread=${thread.name}\n\n$sw",
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Returns and deletes the last crash report, if any. */
    fun take(context: Context): String? {
        val file = File(context.filesDir, FILE)
        if (!file.exists()) return null
        return runCatching { file.readText() }.getOrNull().also { file.delete() }
    }
}
