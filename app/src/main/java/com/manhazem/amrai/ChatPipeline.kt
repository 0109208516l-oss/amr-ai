package com.manhazem.amrai

import android.content.Context

/**
 * Everything that happens between his message and the answer, in one place so the chat screen and
 * the background service run exactly the same thing.
 */
class ChatPipeline(private val context: Context) {

    data class Result(val text: String, val ok: Boolean, val links: List<Link> = emptyList())

    /**
     * [search] is swappable so tests can watch what the pipeline does without the network.
     * Nothing reaches GitHub before the forbidden list has had its say.
     */
    fun answer(
        request: String,
        responder: Responder,
        local: Boolean,
        search: CodeSearch? = null,
        status: (String) -> Unit = {}
    ): Result {
        val store = SettingsStore(context)

        val blocked = if (store.filterEnabled) ForbiddenFilter.match(request, store.forbidden()) else null
        if (blocked != null) {
            return Result(context.getString(R.string.blocked_note).replace("{item}", blocked), false)
        }

        val sections = try {
            ReferenceStore(context).sectionsFor(request, store.referenceUrl)
        } catch (e: Exception) {
            emptyList()
        }

        var hits: List<GhHit> = emptyList()
        var note: String? = null
        if (GitHubSearch.shouldSearch(request)) {
            try {
                val found = (search ?: GitHubSearch(store.githubToken)).search(request)
                hits = found.hits
                note = found.note
            } catch (e: Exception) {
                note = null
            }
        }

        val system = PromptBuilder.build(store.systemPrompt(), request, sections, local, hits)
        val history = ChatStore(context).all().filter { !it.blocked }
        val links = linkList(hits)

        val first = responder.respond(system, history)
        if (first.isFailure) {
            return Result(first.exceptionOrNull()?.message ?: "حصلت مشكلة.", false, links)
        }
        val answer = first.getOrNull().orEmpty()

        val loop = CodeFixLoop(responder, TermuxRunner(context), local)
        val outcome = loop.run(answer, status)
        val body = if (outcome.note != null) outcome.answer + "\n\n— " + outcome.note else run {
            val (reviewed, rnote) = CodeReviewer.review(responder, answer, local)
            if (rnote != null) reviewed + "\n\n— " + rnote else reviewed
        }
        return Result(if (note != null) body + "\n\n— " + note else body, true, links)
    }

    companion object {
        /** The sources under the answer: one per place, at most five, readable labels. */
        fun linkList(hits: List<GhHit>): List<Link> =
            hits.distinctBy { it.url }
                .take(5)
                .map { Link(it.kind + ": " + shortTitle(it.title), it.url) }

        private fun shortTitle(title: String): String =
            if (title.length <= 48) title else title.take(45).trimEnd() + "…"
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
