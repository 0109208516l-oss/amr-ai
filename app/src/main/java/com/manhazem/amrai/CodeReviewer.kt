package com.manhazem.amrai

/**
 * One extra pass over code answers: find real defects, fix them, and hand back the corrected
 * version plus one short line saying what changed. Only runs when the answer actually contains
 * code, so ordinary chat is not paid for twice.
 */
object CodeReviewer {

    private const val SYSTEM =
        "انت مراجع كود مصري دقيق. بتبص على الكود وتصلّح الأخطاء الحقيقية بس: " +
            "أخطاء الصياغة، متغير مستخدم ومش معرّف، دالة أو API غلط، منطق بايظ. " +
            "متغيّرش اللي شغال ومتضيفش حاجات مش مطلوبة."

    fun promptFor(answer: String, local: Boolean): String {
        val brevity = if (local) {
            "ردّك لازم يبقى قصير جدًا: سطر واحد بالعربي بعدين الكود."
        } else {
            "ردّك: سطر واحد قصير بالعربي المصري يقول صلّحت إيه، وبعده الكود المصحح كامل في بلوك."
        }
        return "راجع الكود اللي تحت وصلّح أخطاءه. لو مفيش أخطاء قول «مفيش أخطاء» في سطر وبعدين رجّع الكود زي ما هو.\n" +
            "$brevity\n\n$answer"
    }

    /** Returns (note, corrected answer) or null when the pass produced no code to trust. */
    fun parse(reply: String): Pair<String, String>? {
        val blocks = CodeBlocks.extract(reply)
        if (blocks.isEmpty()) return null
        val lines = reply.trim().lines()
        val noteIndex = lines.indexOfFirst { it.isNotBlank() }
        val rawNote = if (noteIndex >= 0) lines[noteIndex].trim() else ""
        val note = if (rawNote.isEmpty() || rawNote.startsWith("```")) "راجعت الكود." else rawNote.take(160)
        var body = reply.trim()
        if (noteIndex >= 0 && !rawNote.startsWith("```")) {
            val rest = lines.drop(noteIndex + 1).joinToString("\n").trim()
            // only drop the line when what remains still carries the code
            if (CodeBlocks.extract(rest).isNotEmpty()) body = rest
        }
        return note to body
    }

    /**
     * Runs the pass and returns the text to show him. When the pass cannot be trusted the original
     * answer comes back untouched and [extraNote] explains why - it never pretends a review ran.
     */
    fun review(responder: Responder, answer: String, local: Boolean): Pair<String, String?> {
        if (CodeBlocks.extract(answer).isEmpty()) return answer to null
        val result = responder.respond(SYSTEM, listOf(Msg(promptFor(answer, local), true)))
        val reply = result.getOrNull()
        val parsed = reply?.let { parse(it) }
        return if (parsed != null) {
            parsed.second to parsed.first
        } else {
            val note = if (local) {
                "المحلي مش قادر يراجع الكود بنفسه — راجعه انت قبل ما تشغّله."
            } else {
                "المراجعة مشتغلتش المرة دي — الكود زي ما هو."
            }
            answer to note
        }
    }
}
