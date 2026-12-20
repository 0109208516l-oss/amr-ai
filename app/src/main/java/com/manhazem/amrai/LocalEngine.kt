package com.manhazem.amrai

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * The offline brain, seen from the screen: it talks to [BrainService], which runs in its own
 * process and is the only thing that ever holds the model.
 *
 * The reason is memory and native code. A 555 MB model inside the app's own process means one
 * abort, or one low-memory kill, and the app disappears with no message. Behind a process
 * boundary the model can die on its own: the screen stays, the answer comes back as a sentence,
 * and the phone's record of how that process died is read and shown, so the next build is built
 * on the real reason instead of another guess.
 */
class LocalEngine(private val context: Context) : Responder {

    companion object {
        /** The model plus its working buffers; below this the load is refused instead of risky. */
        const val MIN_FREE_MB = 1200L

        private const val PREPARE_TIMEOUT_SEC = 180L
        private const val ANSWER_TIMEOUT_SEC = 300L

        fun freeRamMb(context: Context): Long {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return -1
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            return info.availMem / (1024 * 1024)
        }
    }

    /** One live binding: the messenger, the connection that owns it, and the replies coming back. */
    private inner class Link {
        @Volatile var messenger: Messenger? = null
        @Volatile var dead = false
        var connection: ServiceConnection? = null
        val replies = LinkedBlockingQueue<Bundle>()
    }

    @Volatile
    private var link: Link? = null

    @Volatile
    private var ready = false

    /** The phone's account of the last brain death, ready to be shown in the chat. */
    @Volatile
    var lastReport: String = ""
        private set

    val isLoaded: Boolean
        get() {
            val l = link ?: return false
            return ready && !l.dead && l.messenger != null
        }

    /** Loads the model in the brain process. Returns the reason in Arabic when it cannot. */
    fun load(): Result<Unit> {
        if (isLoaded) return Result.success(Unit)
        val model = LocalModel(context)
        if (!model.isReady()) {
            return Result.failure(Exception(context.getString(R.string.local_not_ready)))
        }
        val free = freeRamMb(context)
        if (free in 0 until MIN_FREE_MB) {
            return Result.failure(
                Exception(context.getString(R.string.local_low_memory, free, MIN_FREE_MB))
            )
        }
        EngineLog.write(context, "screen asks the brain to prepare (free ${free}MB)")
        val reply = ask(BrainService.MSG_PREPARE, null, PREPARE_TIMEOUT_SEC)
        if (reply == null) return Result.failure(Exception(deathMessage()))
        if (reply.getBoolean(BrainService.KEY_OK)) {
            ready = true
            return Result.success(Unit)
        }
        return Result.failure(Exception(reply.getString(BrainService.KEY_TEXT).orEmpty()))
    }

    override fun respond(system: String, history: List<Msg>): Result<String> {
        val loaded = load()
        if (loaded.isFailure) {
            return Result.failure(loaded.exceptionOrNull() ?: Exception("الموديل مش جاهز."))
        }
        val prompt = LocalPrompt.build(system, history)
        EngineLog.write(context, "screen sends ${prompt.length} chars to the brain")
        val reply = ask(BrainService.MSG_GENERATE, prompt, ANSWER_TIMEOUT_SEC)
            ?: return Result.failure(Exception(deathMessage()))
        val text = reply.getString(BrainService.KEY_TEXT).orEmpty()
        return if (reply.getBoolean(BrainService.KEY_OK)) {
            Result.success(text)
        } else {
            Result.failure(Exception(text))
        }
    }

    /** Frees the model in the brain process. The binding is dropped so nothing keeps it alive. */
    @Synchronized
    fun close() {
        val l = link
        link = null
        ready = false
        if (l != null && !l.dead) {
            try {
                l.messenger?.send(Message.obtain(null, BrainService.MSG_CLOSE))
            } catch (e: Throwable) {
            }
            try {
                l.connection?.let { context.unbindService(it) }
            } catch (e: Throwable) {
            }
        }
    }

    /** What the chat shows when the brain never answered: plain Arabic, then the phone's reason. */
    fun deathMessage(): String {
        val report = EngineExit.report(context).orEmpty()
        lastReport = report
        val head = context.getString(R.string.brain_died)
        if (report.isBlank()) return head
        return head + "\n" + context.getString(R.string.brain_report, report)
    }

    /** Sends one request and waits for the brain's answer. Null means the brain died or timed out. */
    private fun ask(what: Int, prompt: String?, timeoutSec: Long): Bundle? {
        val l = connect() ?: return null
        val messenger = l.messenger ?: return null
        l.replies.clear()
        val inbox = Messenger(android.os.Handler(android.os.Looper.getMainLooper()) { m ->
            if (m.what == BrainService.MSG_RESULT) l.replies.offer(m.data ?: Bundle())
            true
        })
        val msg = Message.obtain(null, what).apply { replyTo = inbox }
        if (prompt != null) msg.data = Bundle().apply { putString(BrainService.KEY_PROMPT, prompt) }
        try {
            messenger.send(msg)
        } catch (e: Throwable) {
            EngineLog.write(context, "send to brain failed: ${e.javaClass.simpleName}")
            drop()
            return null
        }
        val got = try {
            l.replies.poll(timeoutSec, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            null
        }
        if (got == null) {
            EngineLog.write(context, "no answer in ${timeoutSec}s (dead=${l.dead})")
            drop()
            return null
        }
        return got
    }

    /** Binds to the brain process, waiting for the connection. Null when it cannot be reached. */
    private fun connect(): Link? {
        link?.let { if (!it.dead && it.messenger != null) return it }
        drop()
        val l = Link()
        val latch = CountDownLatch(1)
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (binder == null) {
                    l.dead = true
                } else {
                    l.messenger = Messenger(binder)
                }
                latch.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                // the brain process died while we were bound to it
                l.dead = true
                latch.countDown()
                l.replies.offer(Bundle())
            }

            override fun onBindingDied(name: ComponentName?) {
                l.dead = true
                latch.countDown()
                l.replies.offer(Bundle())
            }

            override fun onNullBinding(name: ComponentName?) {
                l.dead = true
                latch.countDown()
            }
        }
        l.connection = connection
        val bound = try {
            context.bindService(Intent(context, BrainService::class.java), connection, Context.BIND_AUTO_CREATE)
        } catch (e: Throwable) {
            EngineLog.write(context, "bind failed: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
        if (!bound) return null
        val connected = try {
            latch.await(20, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            false
        }
        if (!connected || l.messenger == null) {
            try {
                context.unbindService(connection)
            } catch (e: Throwable) {
            }
            return null
        }
        link = l
        return l
    }

    private fun drop() {
        val l = link ?: return
        link = null
        ready = false
        try {
            l.connection?.let { context.unbindService(it) }
        } catch (e: Throwable) {
        }
    }
}
