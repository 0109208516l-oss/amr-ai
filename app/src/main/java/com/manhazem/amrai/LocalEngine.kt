package com.manhazem.amrai

import android.app.ActivityManager
import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference

/**
 * The offline brain: MediaPipe's on-device runtime with the downloaded model file.
 * Nothing leaves the phone here - no key, no server, no provider rules.
 *
 * A 555 MB model is the heaviest thing this app ever does, and loading it on a phone that is
 * already busy is what kills a process: the system takes the memory back and the app simply
 * disappears. So loading happens only when he actually sends a message in local mode, only once
 * per engine, only after a free-memory check, and every failure is a sentence he can read
 * instead of a dead app.
 */
class LocalEngine(private val context: Context) : Responder {

    companion object {
        /** The model plus its working buffers; below this the load is refused instead of risky. */
        const val MIN_FREE_MB = 1200L

        fun freeRamMb(context: Context): Long {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return -1
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            return info.availMem / (1024 * 1024)
        }
    }

    @Volatile
    private var llm: LlmInference? = null

    val isLoaded: Boolean get() = llm != null

    /** Loads the model once. Returns the reason in Arabic when it cannot. */
    @Synchronized
    fun load(): Result<Unit> {
        llm?.let { return Result.success(Unit) }
        val model = LocalModel(context)
        if (!model.isReady()) {
            return Result.failure(Exception(context.getString(R.string.local_not_ready)))
        }
        val free = freeRamMb(context)
        if (free in 0 until MIN_FREE_MB) {
            return Result.failure(Exception(context.getString(R.string.local_low_memory, free, MIN_FREE_MB)))
        }
        return try {
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(model.file.absolutePath)
                .setMaxTokens(512)
                .setMaxTopK(40)
                .setMaxNumImages(0)
                .build()
            llm = LlmInference.createFromOptions(context, options)
            Result.success(Unit)
        } catch (e: OutOfMemoryError) {
            llm = null
            Result.failure(Exception(context.getString(R.string.local_out_of_memory, free)))
        } catch (e: Throwable) {
            // A bad file, a missing native library, an unsupported phone: all land here.
            llm = null
            Result.failure(
                Exception(
                    context.getString(
                        R.string.local_load_failed,
                        (e.message ?: e.javaClass.simpleName).take(120)
                    )
                )
            )
        }
    }

    override fun respond(system: String, history: List<Msg>): Result<String> {
        val loaded = load()
        if (loaded.isFailure) {
            return Result.failure(loaded.exceptionOrNull() ?: Exception("الموديل مش جاهز."))
        }
        val engine = llm ?: return Result.failure(Exception(context.getString(R.string.local_load_failed, "؟")))
        return try {
            val prompt = LocalPrompt.build(system, history)
            val text = engine.generateResponse(prompt).trim()
            if (text.isEmpty()) {
                Result.failure(Exception("الموديل مردّش بحاجة. جرّب تاني."))
            } else {
                Result.success(text)
            }
        } catch (e: OutOfMemoryError) {
            close()
            Result.failure(Exception(context.getString(R.string.local_out_of_memory, freeRamMb(context))))
        } catch (e: Throwable) {
            close()
            Result.failure(
                Exception(
                    context.getString(
                        R.string.local_answer_failed,
                        (e.message ?: e.javaClass.simpleName).take(120)
                    )
                )
            )
        }
    }

    /** Frees the model. Called when he leaves the screen, when memory runs short, and on failure. */
    @Synchronized
    fun close() {
        try {
            llm?.close()
        } catch (e: Throwable) {
            // nothing useful to do: the memory is going back either way
        }
        llm = null
    }
}
