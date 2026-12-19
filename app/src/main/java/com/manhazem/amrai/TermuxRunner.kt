package com.manhazem.amrai

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Base64

/**
 * Runs code on the phone through Termux.
 *
 * Termux's RUN_COMMAND service is the only supported door in. It needs the F-Droid or GitHub build
 * of Termux (the Play build has the intent removed), `allow-external-apps=true` in
 * ~/.termux/termux.properties, and the com.termux.permission.RUN_COMMAND permission we declare.
 *
 * The code is base64'd into the command so quoting can never break it, and it is written to a real
 * file inside Termux's home before it runs, so what he sees is a file he can open later.
 */
class TermuxRunner(private val context: Context) : CommandRunner {

    companion object {
        const val TERMUX_PACKAGE = "com.termux"
        const val ACTION_RUN = "com.termux.RUN_COMMAND"
        const val SERVICE = "com.termux.app.RunCommandService"
        const val HOME = "/data/data/com.termux/files/home"
        const val BASH = "/data/data/com.termux/files/usr/bin/bash"
        const val F_DROID = "https://f-droid.org/packages/com.termux/"
        const val PROPERTIES_LINE = "allow-external-apps=true"

        const val EXTRA_PATH = "com.termux.RUN_COMMAND_PATH"
        const val EXTRA_ARGS = "com.termux.RUN_COMMAND_ARGUMENTS"
        const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
        const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
        const val EXTRA_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"
        const val EXTRA_PENDING = "com.termux.RUN_COMMAND_PENDING_INTENT"
        const val EXTRA_RESULT = "com.termux.RUN_COMMAND_RESULT_BUNDLE"
    }

    override fun isAvailable(): Boolean = isInstalled()

    override fun runBlocking(block: CodeBlock, timeoutMs: Long): TermuxOutput? {
        val latch = java.util.concurrent.CountDownLatch(1)
        var out: TermuxOutput? = null
        val id = ((System.currentTimeMillis() / 1000) % 100000).toInt()
        run(id, block) { result ->
            out = result
            latch.countDown()
        }
        latch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        return out
    }

    fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
        true
    } catch (e: Exception) {
        false
    }

    /** What to tell him when Termux is not usable. Two short lines, as asked. */
    fun missingTermuxMessage(): String =
        "محتاج تنزّل Termux من F-Droid (نسخة جوجل بلاي شايلة الأمر اللي التطبيق بيستخدمه):\n" +
            F_DROID

    fun notEnabledMessage(): String =
        "Termux موجود بس مش سامح للتطبيق يشغّل فيه. افتح Termux واكتب السطر ده وبعدين اقفل التطبيقين وافتحهم تاني:\n" +
            "echo \"$PROPERTIES_LINE\" >> ~/.termux/termux.properties"

    /**
     * Sends [code] to Termux. [onResult] gets the output text, or null when Termux never answered
     * (which almost always means allow-external-apps is still off).
     */
    fun run(id: Int, block: CodeBlock, onResult: (TermuxOutput?) -> Unit) {
        val runner = block.runner
        if (runner == null) {
            onResult(TermuxOutput("", "مش عارف أشغّل لغة «${block.lang}». بشتغل bash و python3 بس.", 1))
            return
        }
        if (!isInstalled()) {
            onResult(TermuxOutput("", missingTermuxMessage(), 1))
            return
        }

        TermuxResults.register(id, onResult)

        val ext = if (runner == "python3") "py" else "sh"
        val fileName = "amrai_$id.$ext"
        val b64 = Base64.encodeToString(block.code.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val command = buildString {
            append("mkdir -p ~/amrai && ")
            append("echo '").append(b64).append("' | base64 -d > ~/amrai/").append(fileName)
            append(" && ")
            if (runner == "python3") {
                append("python3 ~/amrai/").append(fileName)
            } else {
                append("bash ~/amrai/").append(fileName)
            }
        }

        val resultIntent = Intent(context, TermuxResultReceiver::class.java).putExtra("id", id)
        val pending = PendingIntent.getBroadcast(
            context,
            id,
            resultIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val intent = Intent().apply {
            setClassName(TERMUX_PACKAGE, SERVICE)
            action = ACTION_RUN
            putExtra(EXTRA_PATH, BASH)
            putExtra(EXTRA_ARGS, arrayOf("-c", command))
            putExtra(EXTRA_WORKDIR, HOME)
            putExtra(EXTRA_BACKGROUND, true)
            putExtra(EXTRA_SESSION_ACTION, "0")
            putExtra(EXTRA_PENDING, pending)
        }

        try {
            context.startService(intent)
        } catch (e: Exception) {
            TermuxResults.unregister(id)
            onResult(TermuxOutput("", notEnabledMessage(), 1))
        }
    }
}

/** Holds the callbacks while a command is in flight. */
object TermuxResults {
    private val listeners = HashMap<Int, (TermuxOutput?) -> Unit>()

    @Synchronized
    fun register(id: Int, f: (TermuxOutput?) -> Unit) {
        listeners[id] = f
    }

    @Synchronized
    fun unregister(id: Int) {
        listeners.remove(id)
    }

    @Synchronized
    fun deliver(id: Int, text: TermuxOutput?) {
        val f = listeners.remove(id)
        f?.invoke(text)
    }
}

/** Termux answers here when the command finishes. */
class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", -1)
        if (id < 0) return
        val bundle: Bundle? = intent.getBundleExtra(TermuxRunner.EXTRA_RESULT)
        if (bundle == null) {
            TermuxResults.deliver(id, null)
            return
        }
        val stdout = bundle.getString("stdout").orEmpty()
        val stderr = bundle.getString("stderr").orEmpty()
        val exit = bundle.getInt("exitCode", 0)
        TermuxResults.deliver(id, TermuxOutput(stdout, stderr, exit))
    }
}
