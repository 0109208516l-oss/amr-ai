package com.manhazem.amrai

/** What Termux gave back for one command. */
data class TermuxOutput(val stdout: String, val stderr: String, val exitCode: Int) {
    val failed: Boolean get() = exitCode != 0 || stderr.isNotBlank()
    fun errorText(): String = stderr.ifBlank { stdout }.trim()
}

/** Anything that can run a code block on the phone. Fakeable in tests. */
interface CommandRunner {
    fun isAvailable(): Boolean
    fun runBlocking(block: CodeBlock, timeoutMs: Long = 25000L): TermuxOutput?
}

/**
 * Write code, run it, feed the real error back to the model, fix, run again - a small bounded
 * number of times. If it still fails, he gets the code and the exact remaining error, never a
 * claim that it works.
 */
class CodeFixLoop(
    private val responder: Responder,
    private val runner: CommandRunner,
    private val local: Boolean
) {

    companion object {
        const val MAX_ATTEMPTS = 3
        const val MAX_ERROR_CHARS = 1200

        private const val SYSTEM =
            "انت بتصلّح كود بايظ. هتاخد الكود ورسالة الخطأ الحقيقية من تشغيله، وتصلّح السبب بس. " +
                "رجّع الكود كامل بعد التصليح في بلوك واحد، وسطر واحد قبله بالعربي يقول عملت إيه."
    }

    data class Outcome(val answer: String, val note: String?, val ranOk: Boolean?)

    fun run(answer: String, status: (String) -> Unit = {}): Outcome {
        if (CodeBlocks.extract(answer).isEmpty()) return Outcome(answer, null, null)
        if (!runner.isAvailable()) return Outcome(answer, null, null)

        var current = answer
        var lastError: String? = null

        for (attempt in 1..MAX_ATTEMPTS) {
            val block = CodeBlocks.extract(current).firstOrNull { it.runner != null }
                ?: return Outcome(current, null, null)

            status(if (attempt == 1) "بشغّل الكود…" else "محاولة $attempt: بشغّل تاني…")
            val out = runner.runBlocking(block)
            if (out == null) {
                lastError = "Termux مردّش على الأمر"
                break
            }
            if (out.exitCode == 0 && out.stderr.isBlank()) {
                return Outcome(current, "شغّلته على التليفون واشتغل من أول مرة.", true)
            }

            lastError = out.errorText().take(MAX_ERROR_CHARS)
            if (attempt == MAX_ATTEMPTS) break

            status("فيه خطأ — بصلّحه…")
            val fixed = responder.respond(
                SYSTEM,
                listOf(Msg(fixPrompt(current, lastError), true))
            ).getOrNull() ?: break
            if (CodeBlocks.extract(fixed).isEmpty()) break
            current = fixed
        }

        return Outcome(current, "لسه فيه خطأ بعد $MAX_ATTEMPTS محاولات: " + oneLine(lastError), false)
    }

    fun fixPrompt(code: String, error: String): String =
        "الكود:\n$code\n\nالخطأ الحقيقي لما شغّلته:\n$error\n\nصلّح السبب ورجّع الكود كامل."

    private fun oneLine(error: String?): String {
        val line = error.orEmpty().lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            ?: "مفيش تفاصيل"
        return line.take(160)
    }
}
