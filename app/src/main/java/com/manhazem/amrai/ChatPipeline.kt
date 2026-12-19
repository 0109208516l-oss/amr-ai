package com.manhazem.amrai

import android.content.Context

/**
 * Everything that happens between his message and the answer, in one place so the chat screen and
 * the background service run exactly the same thing.
 */
class ChatPipeline(private val context: Context) {

    data class Result(val text: String, val ok: Boolean)

    fun answer(request: String, responder: Responder, local: Boolean, status: (String) -> Unit = {}): Result {
        val store = SettingsStore(context)
        val sections = try {
            ReferenceStore(context).sectionsFor(request, store.referenceUrl)
        } catch (e: Exception) {
            emptyList()
        }
        val system = PromptBuilder.build(store.systemPrompt(), request, sections, local)
        val history = ChatStore(context).all().filter { !it.blocked }

        val first = responder.respond(system, history)
        if (first.isFailure) {
            return Result(first.exceptionOrNull()?.message ?: "حصلت مشكلة.", false)
        }
        val answer = first.getOrNull().orEmpty()

        val loop = CodeFixLoop(responder, TermuxRunner(context), local)
        val outcome = loop.run(answer, status)
        if (outcome.note != null) {
            return Result(outcome.answer + "\n\n— " + outcome.note, true)
        }
        val (reviewed, note) = CodeReviewer.review(responder, answer, local)
        val text = if (note != null) reviewed + "\n\n— " + note else reviewed
        return Result(text, true)
    }
}

/** Where the running job says what it is doing, so the screen can show it. */
object PipelineState {

    @Volatile
    var status: String? = null
        private set

    @Volatile
    var running: Boolean = false
        private set

    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(String?) -> Unit>()

    fun listen(l: (String?) -> Unit) {
        listeners.add(l)
    }

    fun stopListening(l: (String?) -> Unit) {
        listeners.remove(l)
    }

    fun update(text: String?) {
        status = text
        running = text != null
        for (l in listeners) l(text)
    }
}
