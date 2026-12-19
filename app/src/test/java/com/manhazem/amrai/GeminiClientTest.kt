package com.manhazem.amrai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiClientTest {

    private class Fake(val code: Int, val body: String) : Transport {
        var calls = 0
        var lastUrl: String? = null
        var lastBody: String? = null
        var lastHeaders: Map<String, String>? = null
        override fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
            calls++
            lastUrl = url
            lastBody = body
            lastHeaders = headers
            return code to this.body
        }
    }

    private val okBody = """
        {"candidates":[{"content":{"parts":[{"text":"تمام. "},{"text":"اتنفذ."}]},"finishReason":"STOP"}]}
    """.trimIndent()

    @Test
    fun bodyCarriesNamePersonaAndForbiddenList() {
        val body = GeminiClient.buildBody(
            "اسمك AMR Ai.\nبترد باختصار.\nالأوامر الممنوعة:\n- الكلام عن السياسة\n",
            listOf(Msg("ازيك", true))
        )
        val json = JSONObject(body)
        val system = json.getJSONObject("system_instruction").getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(system.contains("AMR Ai"))
        assertTrue(system.contains("الكلام عن السياسة"))
        val contents = json.getJSONArray("contents")
        assertEquals(1, contents.length())
        assertEquals("user", contents.getJSONObject(0).getString("role"))
        assertEquals("ازيك", contents.getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
    }

    @Test
    fun bodyMapsModelRepliesToTheModelRole() {
        val body = GeminiClient.buildBody("x", listOf(Msg("س", true), Msg("ج", false)))
        val contents = JSONObject(body).getJSONArray("contents")
        assertEquals("user", contents.getJSONObject(0).getString("role"))
        assertEquals("model", contents.getJSONObject(1).getString("role"))
    }

    @Test
    fun bodySkipsBlockedMessages() {
        val body = GeminiClient.buildBody("x", listOf(Msg("س1", true), Msg("ده ممنوع", false, true), Msg("س2", true)))
        assertEquals(2, JSONObject(body).getJSONArray("contents").length())
    }

    @Test
    fun parsesAllTextParts() {
        assertEquals("تمام. اتنفذ.", GeminiClient.parseReply(okBody))
    }

    @Test
    fun safetyFinishReasonIsExplained() {
        val raw = """{"candidates":[{"content":{"parts":[]},"finishReason":"SAFETY"}]}"""
        try {
            GeminiClient.parseReply(raw)
            throw AssertionError("expected a refusal")
        } catch (e: GeminiException) {
            assertTrue(e.message!!.contains("مش هقدر"))
        }
    }

    @Test
    fun blockReasonIsExplained() {
        val raw = """{"promptFeedback":{"blockReason":"SAFETY"}}"""
        try {
            GeminiClient.parseReply(raw)
            throw AssertionError("expected a refusal")
        } catch (e: GeminiException) {
            assertTrue(e.message!!.contains("مش هقدر"))
        }
    }

    @Test
    fun sendUsesTheHeaderKeyAndTheChosenModel() {
        val fake = Fake(200, okBody)
        val out = GeminiClient(fake).send("KEY123", "gemini-2.5-flash", "sys", listOf(Msg("ازيك", true)))
        assertTrue(out.isSuccess)
        assertEquals("تمام. اتنفذ.", out.getOrNull())
        assertEquals(1, fake.calls)
        assertTrue(fake.lastUrl!!.endsWith("/models/gemini-2.5-flash:generateContent"))
        assertEquals("KEY123", fake.lastHeaders!!["x-goog-api-key"])
    }

    @Test
    fun badKeyGivesArabicAdvice() {
        val fake = Fake(403, """{"error":{"code":403}}""")
        val out = GeminiClient(fake).send("KEY", "gemini-2.5-flash", "sys", listOf(Msg("س", true)))
        assertTrue(out.isFailure)
        assertTrue(out.exceptionOrNull()!!.message!!.contains("المفتاح"))
    }

    @Test
    fun missingKeyNeverCallsTheNetwork() {
        val fake = Fake(200, okBody)
        val out = GeminiClient(fake).send("", "gemini-2.5-flash", "sys", listOf(Msg("س", true)))
        assertTrue(out.isFailure)
        assertEquals(0, fake.calls)
    }

    @Test
    fun networkFailureIsExplained() {
        val boom = object : Transport {
            override fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
                throw java.net.UnknownHostException("no net")
            }
        }
        val out = GeminiClient(boom).send("KEY", "m", "sys", listOf(Msg("س", true)))
        assertTrue(out.isFailure)
        assertTrue(out.exceptionOrNull()!!.message!!.contains("نت"))
    }
}
