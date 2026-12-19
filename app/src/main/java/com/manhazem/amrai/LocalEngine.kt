package com.manhazem.amrai

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference

/**
 * The offline brain: MediaPipe's on-device runtime with the downloaded model file.
 * Nothing leaves the phone here - no key, no server, no provider rules.
 */
class LocalEngine(private val context: Context) : Responder {

    private var llm: LlmInference? = null

    @Synchronized
    private fun engine(): LlmInference {
        llm?.let { return it }
        val model = LocalModel(context)
        if (!model.isReady()) throw IllegalStateException("الموديل مش منزّل. نزّله من الإعدادات.")
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(model.file.absolutePath)
            .setMaxTokens(512)
            .setMaxTopK(40)
            .setMaxNumImages(0)
            .build()
        val created = LlmInference.createFromOptions(context, options)
        llm = created
        return created
    }

    override fun respond(system: String, history: List<Msg>): Result<String> {
        return try {
            val prompt = LocalPrompt.build(system, history)
            val text = engine().generateResponse(prompt).trim()
            if (text.isEmpty()) {
                Result.failure(Exception("الموديل مردّش بحاجة. جرّب تاني."))
            } else {
                Result.success(text)
            }
        } catch (e: IllegalStateException) {
            Result.failure(Exception(e.message ?: "الموديل مش جاهز."))
        } catch (e: Throwable) {
            // UnsatisfiedLinkError and OOM both land here; the phone could not start the model.
            Result.failure(Exception("الموديل مشتغلش على التليفون. جرّب تقفل التطبيق وتفتحه تاني."))
        }
    }

    @Synchronized
    fun close() {
        try {
            llm?.close()
        } catch (e: Throwable) {
            // ignore
        }
        llm = null
    }
}
