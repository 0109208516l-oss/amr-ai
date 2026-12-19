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
 * Write code, run it, feed the real error back to the model, fix, run again - and keep going until
 * it actually runs. Two things stop it, both reported to him in one line: the same normalized error
 * five times in a row, or the key running out of quota. Progress is reported after every attempt.
 */
class CodeFixLoop(
    private val responder: Responder,
    private val runner: CommandRunner,
    private val local: Boolean
) {

    companion object {
        const val MAX_IDENTICAL_ERRORS = 5
        /** A runaway ceiling only; the two real guards are the repeated error and the quota. */
        const val HARD_CEILING = 25
        const val MAX_ERROR_CHARS = 1200

        private const val SYSTEM =
            "انت بتصلّح كود بايظ. هتاخد الكود ورسالة الخطأ الحقيقية من تشغيله، وتصلّح السبب بس. " +
                "رجّع الكود كامل بعد التصليح في بلوك واحد، وسطر واحد قبله بالعربي يقول عملت إيه."

        fun normalizeError(error: String): String =
            error.lowercase()
                .replace(Regex("[0-9]+"), "#")
                .replace(Regex("\\s+"), " ")
                .trim()

        fun looksLikeQuota(message: String): Boolean {
            val m = message.lowercase()
            return m.contains("ضغط") || m.contains("حص") || m.contains("quota") ||
                m.contains("429") || m.contains("resource_exhausted") || m.contains("rate limit")
        }
    }

    data class Outcome(val answer: String, val note: String?, val ranOk: Boolean?)

    fun run(answer: String, status: (String) -> Unit = {}): Outcome {
        if (CodeBlocks.extract(answer).isEmpty()) return Outcome(answer, null, null)
        if (!runner.isAvailable()) return Outcome(answer, null, null)

        var current = answer
        var lastErrorKey: String? = null
        var sameCount = 0
        var attempt = 0

        while (attempt < HARD_CEILING) {
            attempt++
            val block = CodeBlocks.extract(current).firstOrNull { it.runner != null }
                ?: return Outcome(current, null, null)

            status("محاولة $attempt: بشغّل الكود…")
            val out = runner.runBlocking(block)
            if (out == null) {
                return Outcome(current, "Termux مردّش على الأمر — اتأكد إن allow-external-apps شغّال.", false)
            }
            if (out.exitCode == 0 && out.stderr.isBlank()) {
                return Outcome(current, "شغّلته على التليفون واشتغل (محاولة $attempt).", true)
            }

            val error = out.errorText().take(MAX_ERROR_CHARS)
            val key = normalizeError(error)
            if (key == lastErrorKey) sameCount++ else {
                lastErrorKey = key
                sameCount = 1
            }
            status("محاولة $attempt: " + oneLine(error) + " — بصلّح…")

            if (sameCount >= MAX_IDENTICAL_ERRORS) {
                return Outcome(
                    current,
                    "نفس الخطأ اتكرر $MAX_IDENTICAL_ERRORS مرات ومش بيتحل: " + oneLine(error),
                    false
                )
            }

            val fixed = responder.respond(SYSTEM, listOf(Msg(fixPrompt(current, error), true)))
            if (fixed.isFailure) {
                val msg = fixed.exceptionOrNull()?.message.orEmpty()
                val note = if (looksLikeQuota(msg)) {
                    "المفتاح خلص حصته أو عليه ضغط دلوقتي — وقفت. جرّب تاني بعد شوية."
                } else {
                    "التصليح وقف: " + msg
                }
                return Outcome(current, note, false)
            }
            val fixedText = fixed.getOrNull().orEmpty()
            if (CodeBlocks.extract(fixedText).isEmpty()) {
                return Outcome(current, "الموديل مردّش بكود بعد المحاولة $attempt.", false)
            }
            current = fixedText
        }

        return Outcome(
            current,
            "وقفت بعد $HARD_CEILING محاولة والكود لسه مش شغّال: " + oneLine(lastErrorKey),
            false
        )
    }

    fun fixPrompt(code: String, error: String): String =
        "الكود:\n$code\n\nالخطأ الحقيقي لما شغّلته:\n$error\n\nصلّح السبب ورجّع الكود كامل."

    private fun oneLine(error: String?): String {
        val line = error.orEmpty().lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            ?: "مفيش تفاصيل"
        return line.take(160)
    }
}
