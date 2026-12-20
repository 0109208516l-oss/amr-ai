package com.manhazem.amrai

import android.content.Context
import java.io.File

/**
 * The last thing the local brain did, written to disk before every heavy step and flushed.
 *
 * When a native library aborts, or the system takes the memory back, the process is gone before
 * any Kotlin catch block runs. A line on disk is the only thing that survives, so each step is
 * written and synced first, and the next start reads what the phone wrote.
 */
object EngineLog {

    private const val FILE = "brain.log"

    fun file(context: Context): File = File(context.filesDir, FILE)

    @Synchronized
    fun write(context: Context, line: String) {
        try {
            val f = file(context)
            java.io.FileOutputStream(f, true).use { out ->
                out.write(("${stamp()} $line\n").toByteArray())
                out.flush()
                out.fd.sync()
            }
        } catch (e: Throwable) {
            // a log that cannot be written must never be the reason the app fails
        }
    }

    fun tail(context: Context, lines: Int = 4): List<String> {
        return try {
            val f = file(context)
            if (!f.exists()) return emptyList()
            val all = f.readLines().filter { it.isNotBlank() }
            all.takeLast(lines)
        } catch (e: Throwable) {
            emptyList()
        }
    }

    fun lastStep(context: Context): String {
        val last = tail(context, 1).firstOrNull() ?: return "مفيش"
        val space = last.indexOf(' ')
        return if (space in 1 until last.length - 1) last.substring(space + 1).take(120) else last.take(120)
    }

    fun clear(context: Context) {
        try {
            file(context).delete()
        } catch (e: Throwable) {
        }
    }

    private fun stamp(): String {
        val now = java.util.Calendar.getInstance()
        return String.format(
            "%02d:%02d:%02d",
            now.get(java.util.Calendar.HOUR_OF_DAY),
            now.get(java.util.Calendar.MINUTE),
            now.get(java.util.Calendar.SECOND)
        )
    }
}
