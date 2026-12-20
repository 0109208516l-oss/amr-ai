package com.manhazem.amrai

import android.app.ActivityManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import com.google.mediapipe.tasks.genai.llminference.LlmInference

/**
 * The on-device model, in a process of its own.
 *
 * A native inference library that aborts takes the whole process with it: no exception, no
 * message, no chance to explain. So the model lives here, in ":brain", where a crash costs the
 * brain and not the app. The screen stays up, and Android's own record of how this process died
 * is read back and shown to him in plain words.
 *
 * Every heavy step is written to disk first (EngineLog), because a process that dies cannot talk.
 */
class BrainService : Service() {

    companion object {
        const val MSG_PREPARE = 1
        const val MSG_GENERATE = 2
        const val MSG_RESULT = 3
        const val MSG_CLOSE = 4

        const val KEY_PROMPT = "prompt"
        const val KEY_OK = "ok"
        const val KEY_TEXT = "text"

        const val LIB = "tasks-genai 0.10.35"
    }

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private var llm: LlmInference? = null
    private var hashChecked = false
    private var hashOk = false

    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("amr-brain")
        thread.start()
    }

    override fun onBind(intent: Intent?): IBinder {
        handler = Handler(thread.looper) { msg ->
            when (msg.what) {
                MSG_PREPARE -> {
                    val r = prepare()
                    reply(msg, r.first, r.second)
                }
                MSG_GENERATE -> {
                    val prompt = msg.data?.getString(KEY_PROMPT).orEmpty()
                    val r = generate(prompt)
                    reply(msg, r.first, r.second)
                }
                MSG_CLOSE -> closeEngine("طلب من الشاشة")
                else -> {}
            }
            true
        }
        EngineLog.write(this, "brain up ($LIB), model ${LocalModel(this).sizeMb()} MB, free ${freeMb()} MB")
        return Messenger(handler).binder
    }

    /** Loads the model once, in this process, with the phone's state written down first. */
    @Synchronized
    private fun prepare(): Pair<Boolean, String> {
        llm?.let { return Pair(true, "جاهز") }
        val model = LocalModel(this)
        if (!model.isReady()) {
            EngineLog.write(this, "refused: model missing")
            return Pair(false, getString(R.string.local_not_ready))
        }
        // A file that is the right size and the wrong bytes fails inside the library, not here.
        // Hash it once per process, before the first load, and say so in the log either way.
        if (!hashChecked) {
            EngineLog.write(this, "hashing model before first load…")
            val got = try {
                model.sha256Of(model.file)
            } catch (e: Throwable) {
                ""
            }
            hashChecked = true
            hashOk = got.equals(LocalModel.SHA256, ignoreCase = true)
            EngineLog.write(this, "sha256=$got match=$hashOk")
            if (!hashOk) {
                return Pair(false, getString(R.string.local_hash_bad, got.take(16)))
            }
        }
        val free = freeMb()
        if (free in 0 until LocalEngine.MIN_FREE_MB) {
            EngineLog.write(this, "refused: free ${free}MB")
            return Pair(false, getString(R.string.local_low_memory, free, LocalEngine.MIN_FREE_MB))
        }
        EngineLog.write(this, "open engine: model ${model.sizeMb()}MB, free ${free}MB")
        return try {
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(model.file.absolutePath)
                .setMaxTokens(512)
                .setMaxTopK(40)
                .build()
            EngineLog.write(this, "createFromOptions…")
            llm = LlmInference.createFromOptions(this, options)
            EngineLog.write(this, "engine open, free ${freeMb()}MB")
            Pair(true, "جاهز")
        } catch (e: OutOfMemoryError) {
            llm = null
            EngineLog.write(this, "OutOfMemoryError at create")
            Pair(false, getString(R.string.local_out_of_memory, free))
        } catch (e: Throwable) {
            llm = null
            EngineLog.write(this, "create failed: ${e.javaClass.simpleName}: ${e.message}")
            Pair(
                false,
                getString(
                    R.string.local_load_failed,
                    (e.message ?: e.javaClass.simpleName).take(120)
                )
            )
        }
    }

    private fun generate(prompt: String): Pair<Boolean, String> {
        val ready = prepare()
        if (!ready.first) return ready
        val engine = llm ?: return Pair(false, getString(R.string.local_load_failed, "؟"))
        EngineLog.write(this, "generate: ${prompt.length} chars, free ${freeMb()}MB")
        return try {
            val text = engine.generateResponse(prompt).trim()
            EngineLog.write(this, "answered: ${text.length} chars")
            if (text.isEmpty()) {
                Pair(false, "الموديل مردّش بحاجة. جرّب تاني.")
            } else {
                Pair(true, text)
            }
        } catch (e: OutOfMemoryError) {
            closeEngine("OutOfMemoryError at generate")
            Pair(false, getString(R.string.local_out_of_memory, freeMb()))
        } catch (e: Throwable) {
            EngineLog.write(this, "generate failed: ${e.javaClass.simpleName}: ${e.message}")
            closeEngine("generate failed")
            Pair(
                false,
                getString(
                    R.string.local_answer_failed,
                    (e.message ?: e.javaClass.simpleName).take(120)
                )
            )
        }
    }

    @Synchronized
    private fun closeEngine(why: String) {
        try {
            llm?.close()
        } catch (e: Throwable) {
        }
        if (llm != null) EngineLog.write(this, "engine closed ($why)")
        llm = null
    }

    private fun reply(request: Message, ok: Boolean, text: String) {
        val target = request.replyTo ?: return
        val bundle = Bundle().apply {
            putBoolean(KEY_OK, ok)
            putString(KEY_TEXT, text)
        }
        val out = Message.obtain(null, MSG_RESULT).apply { data = bundle }
        try {
            target.send(out)
        } catch (e: Throwable) {
            EngineLog.write(this, "reply lost: ${e.javaClass.simpleName}")
        }
    }

    private fun freeMb(): Long {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return -1
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.availMem / (1024 * 1024)
    }

    override fun onTrimMemory(level: Int) {
        if (level >= TRIM_MEMORY_RUNNING_LOW) closeEngine("trim memory $level")
        super.onTrimMemory(level)
    }

    override fun onDestroy() {
        closeEngine("service destroyed")
        if (this::thread.isInitialized) thread.quitSafely()
        super.onDestroy()
    }
}
