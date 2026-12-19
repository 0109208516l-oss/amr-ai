package com.manhazem.amrai

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

class GeminiException(message: String) : Exception(message)

interface Transport {
    fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String>
}

class HttpTransport : Transport {
    override fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20000
            conn.readTimeout = 60000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to text
        } finally {
            conn.disconnect()
        }
    }
}

class GeminiClient(private val transport: Transport = HttpTransport()) {

    companion object {
        const val BASE = "https://generativelanguage.googleapis.com/v1beta/models/"
        const val MAX_TURNS = 20

        fun endpoint(modelId: String): String = BASE + modelId + ":generateContent"

        fun buildBody(systemPrompt: String, history: List<Msg>): String {
            val contents = JSONArray()
            val recent = history.filter { !it.blocked }.takeLast(MAX_TURNS)
            for (m in recent) {
                contents.put(
                    JSONObject()
                        .put("role", if (m.fromUser) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", m.text)))
                )
            }
            val body = JSONObject()
            if (systemPrompt.isNotBlank()) {
                body.put(
                    "system_instruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
            }
            body.put("contents", contents)
            body.put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.7)
                    .put("topP", 0.95)
                    .put("maxOutputTokens", 800)
            )
            return body.toString()
        }

        fun parseReply(raw: String): String {
            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                val reason = root.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
                if (reason.isNotEmpty()) throw GeminiException("مش هقدر أجاوب على ده.")
                throw GeminiException("الموديل مردّش بحاجة. جرّب تاني.")
            }
            val cand = candidates.getJSONObject(0)
            val parts = cand.optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val t = parts.getJSONObject(i).optString("text")
                    if (t.isNotEmpty()) sb.append(t)
                }
            }
            val out = sb.toString().trim()
            if (out.isEmpty()) {
                val why = cand.optString("finishReason")
                if (why == "SAFETY" || why == "PROHIBITED_CONTENT") throw GeminiException("مش هقدر أجاوب على ده.")
                throw GeminiException("الموديل مردّش بحاجة. جرّب تاني.")
            }
            return out
        }

        fun errorFor(code: Int): String = when (code) {
            400 -> "المفتاح غلط أو الطلب مش مفهوم. راجع المفتاح من الإعدادات."
            401, 403 -> "المفتاح مش مسموح أو اتوقف. راجع مفتاح Gemini."
            404 -> "اسم الموديل مش موجود عند جوجل. غيّره من الإعدادات."
            429 -> "المفتاح عليه ضغط دلوقتي. استنى دقيقة وجرّب تاني."
            in 500..599 -> "سيرفر جوجل مش رادّ دلوقتي. جرّب تاني."
            else -> "حصلت مشكلة ($code). جرّب تاني."
        }
    }

    fun send(apiKey: String, modelId: String, systemPrompt: String, history: List<Msg>): Result<String> {
        if (apiKey.isBlank()) {
            return Result.failure(IOException("مفيش مفتاح Gemini. حطه من الإعدادات."))
        }
        return try {
            val (code, raw) = transport.post(
                endpoint(modelId),
                mapOf("x-goog-api-key" to apiKey),
                buildBody(systemPrompt, history)
            )
            if (code in 200..299) Result.success(parseReply(raw))
            else Result.failure(IOException(errorFor(code)))
        } catch (e: UnknownHostException) {
            Result.failure(IOException("مفيش نت أو السيرفر مش رادّ."))
        } catch (e: SocketTimeoutException) {
            Result.failure(IOException("السيرفر اتأخر. جرّب تاني."))
        } catch (e: GeminiException) {
            Result.failure(IOException(e.message ?: "حصلت مشكلة."))
        } catch (e: Exception) {
            Result.failure(IOException("مفيش نت أو حصلت مشكلة في الاتصال."))
        }
    }
}
