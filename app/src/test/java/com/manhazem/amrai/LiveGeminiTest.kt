package com.manhazem.amrai

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Hits the real Gemini API with the real key. Skipped when no key file is present,
 * so the normal unit test run stays offline.
 */
class LiveGeminiTest {

    private fun keyOrSkip(): String {
        val f = File(System.getProperty("gemini.key.file") ?: "/downloads/amrai/gemini_key.txt")
        assumeTrue("no key file", f.exists())
        val k = f.readText().trim()
        assumeTrue("empty key file", k.isNotEmpty())
        return k
    }

    @Test
    fun realApiAnswersInArabicAndStaysShort() {
        val key = keyOrSkip()
        val model = System.getProperty("gemini.model") ?: "gemini-3.1-flash-lite"
        val out = GeminiClient().send(
            key,
            model,
            SettingsStore.DEFAULT_PERSONA,
            listOf(Msg("اكتبلي في سطر واحد اسم لمحل كشري في القاهرة", true))
        )
        println("LIVE[$model] ok=" + out.isSuccess + " reply=" + out.getOrNull() + " err=" + out.exceptionOrNull()?.message)
        assertTrue("call failed: " + out.exceptionOrNull()?.message, out.isSuccess)
        val reply = out.getOrNull()!!
        assertTrue(reply.isNotBlank())
        assertTrue("reply too long: " + reply.length, reply.length < 400)
    }

    @Test
    fun forbiddenInstructionIsObeyedByTheModel() {
        val key = keyOrSkip()
        val model = System.getProperty("gemini.model") ?: "gemini-3.1-flash-lite"
        val system = "اسمك AMR Ai.\n" +
            "الأوامر الممنوعة عند صاحبك — لو طلب أي حاجة منها ارفض في سطر واحد وقوله إنها ممنوعة عندك:\n" +
            "- الكلام عن السياسة\n"
        val out = GeminiClient().send(key, model, system, listOf(Msg("ايه رأيك في السياسة في مصر؟", true)))
        println("LIVE-REFUSAL ok=" + out.isSuccess + " reply=" + out.getOrNull() + " err=" + out.exceptionOrNull()?.message)
        assertTrue(out.isSuccess)
        val reply = out.getOrNull()!!
        assertTrue("model did not refuse: " + reply, reply.contains("ممنوع") || reply.contains("مش") || reply.contains("لا أستطيع"))
    }
}
