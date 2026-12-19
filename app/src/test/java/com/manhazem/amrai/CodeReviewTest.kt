package com.manhazem.amrai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeReviewTest {

    private val codeAnswer = """
        تمام، ده سكريبت بيطبع تحية:

        ```bash
        echo "hello"
        ```
    """.trimIndent()

    private val reviewed = """
        صلّحت اسم المتغير اللي كان مش معرّف.

        ```bash
        name="hello"
        echo "${'$'}name"
        ```
    """.trimIndent()

    private class Seq(private val replies: List<Result<String>>) : Responder {
        var calls = 0
        var lastSystem: String? = null
        override fun respond(system: String, history: List<Msg>): Result<String> {
            lastSystem = system
            val r = replies[minOf(calls, replies.size - 1)]
            calls++
            return r
        }
    }

    @Test
    fun findsFencedCode() {
        val blocks = CodeBlocks.extract(codeAnswer)
        assertEquals(1, blocks.size)
        assertEquals("bash", blocks[0].lang)
        assertEquals("bash", blocks[0].runner)
        assertEquals("python3", CodeBlock("python", "print(1)").runner)
        assertNull(CodeBlock("java", "class A {}").runner)
    }

    @Test
    fun parsesNoteAndCorrectedBody() {
        val parsed = CodeReviewer.parse(reviewed)
        assertNotNull(parsed)
        assertTrue(parsed!!.first.contains("صلّحت"))
        assertFalse(parsed.second.contains("صلّحت اسم المتغير"))
        assertTrue(parsed.second.contains("```bash"))
    }

    @Test
    fun noCodeMeansNoReviewPass() {
        val responder = Seq(listOf(Result.success("اتنفذ.")))
        val (text, note) = CodeReviewer.review(responder, "اكتبلي إعلان قصير", false)
        assertEquals("اكتبلي إعلان قصير", text)
        assertNull(note)
        assertEquals(0, responder.calls)
    }

    @Test
    fun geminiGetsASecondCallAndTheFixedCodeComesBack() {
        val responder = Seq(listOf(Result.success(reviewed)))
        val (text, note) = CodeReviewer.review(responder, codeAnswer, false)
        assertEquals(1, responder.calls)
        assertTrue(text.contains("name=\"hello\""))
        assertTrue(note!!.contains("صلّحت"))
    }

    @Test
    fun aWeakLocalReplyIsReportedAsNoReviewNotFaked() {
        val responder = Seq(listOf(Result.success("مش عارف أراجع الكود ده.")))
        val (text, note) = CodeReviewer.review(responder, codeAnswer, true)
        assertEquals(codeAnswer, text)
        assertTrue(note!!.contains("مش قادر يراجع"))
    }

    @Test
    fun aFailedSecondCallLeavesTheOriginalAlone() {
        val responder = Seq(listOf(Result.failure(Exception("boom"))))
        val (text, note) = CodeReviewer.review(responder, codeAnswer, false)
        assertEquals(codeAnswer, text)
        assertNotNull(note)
    }
}
