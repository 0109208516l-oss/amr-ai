package com.manhazem.amrai

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build

/**
 * Why the brain process died, in the phone's own words.
 *
 * Android remembers how every process of this app ended. For a native crash that record carries
 * the signal and the abort message, which is exactly what a Kotlin catch block can never see.
 */
object EngineExit {

    const val BRAIN_PROCESS = ":brain"

    private const val PREFS = "amrai_brain_exit"
    private const val KEY_SEEN = "seen_ts"

    /** One line, copyable, plain: reason, signal, the step it died on, and the phone's own message. */
    fun report(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return "reason=غير معروف (أندرويد ${Build.VERSION.RELEASE} مش بيسجّل سبب الخروج)"
        }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val reasons = try {
            am.getHistoricalProcessExitReasons(context.packageName, 0, 12)
        } catch (e: Throwable) {
            return null
        }
        val mine = reasons.firstOrNull { it.processName?.endsWith(BRAIN_PROCESS) == true } ?: return null
        return describe(context, mine)
    }

    /**
     * The same report, but only once per death: the chat gets it on the next start and never again.
     */
    fun takeNew(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val reasons = try {
            am.getHistoricalProcessExitReasons(context.packageName, 0, 12)
        } catch (e: Throwable) {
            return null
        }
        val mine = reasons.firstOrNull { it.processName?.endsWith(BRAIN_PROCESS) == true } ?: return null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_SEEN, 0L) >= mine.timestamp) return null
        if (mine.reason == ApplicationExitInfo.REASON_EXIT_SELF) return null
        prefs.edit().putLong(KEY_SEEN, mine.timestamp).apply()
        return describe(context, mine)
    }

    private fun describe(context: Context, info: ApplicationExitInfo): String {
        val reason = reasonName(info.reason)
        val signal = signalName(info.status)
        val abort = abortMessage(info)
        val step = EngineLog.lastStep(context)
        val sb = StringBuilder()
        sb.append("reason=").append(reason).append('(').append(info.reason).append(')')
        if (signal != null) sb.append(" · signal=").append(signal).append('(').append(info.status).append(')')
        sb.append(" · last=").append(step)
        val desc: String? = info.description
        if (desc != null && desc.isNotBlank()) {
            sb.append(" · desc=").append(desc.take(80))
        }
        if (abort != null) sb.append(" · abort=").append(abort)
        return sb.toString()
    }

    /** The native abort text lives in the tombstone; it names the failing CHECK. */
    private fun abortMessage(info: ApplicationExitInfo): String? {
        return try {
            val stream = info.traceInputStream ?: return null
            val text = stream.bufferedReader().use { it.readText() }
            var abort: String? = null
            var signal: String? = null
            for (line in text.split("\n")) {
                if (abort == null && line.contains("Abort message", ignoreCase = true)) abort = line
                if (signal == null && line.contains("SIG", ignoreCase = true)) signal = line
            }
            val pick = abort ?: signal
            pick?.trim()?.replace(Regex("\\s+"), " ")?.take(160)
        } catch (e: Throwable) {
            null
        }
    }

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT_FAILURE"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "RESOURCE_USAGE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_FREEZER -> "FREEZER"
        else -> "OTHER"
    }

    private fun signalName(status: Int): String? = when (status) {
        4 -> "SIGILL"
        5 -> "SIGTRAP"
        6 -> "SIGABRT"
        7 -> "SIGBUS"
        8 -> "SIGFPE"
        9 -> "SIGKILL"
        11 -> "SIGSEGV"
        13 -> "SIGPIPE"
        15 -> "SIGTERM"
        else -> null
    }
}
