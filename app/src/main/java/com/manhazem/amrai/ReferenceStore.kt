package com.manhazem.amrai

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * The programming reference lives on the net, not in the APK. It is fetched the first time a
 * programming question needs it, kept as a small file in the app's own storage, reused for a day,
 * and refreshed from the same link when the source changes. No network means no reference, and
 * the app still answers from the model alone.
 */
class ReferenceStore(private val context: Context) {

    companion object {
        const val CACHE = "reference_cache.md"
        const val MIN_VALID_CHARS = 500
        const val FRESH_MS = 24L * 60 * 60 * 1000
        /** Shared Drive file: the direct-download form, because /view is an HTML page. */
        const val DEFAULT_URL =
            "https://drive.google.com/uc?export=download&id=1WMhL0QSne_JusBW7CqTeaosB3xNlrrfu"
    }

    fun cacheFile(): File = File(context.filesDir, CACHE)

    fun hasCache(): Boolean = cacheFile().exists() && cacheFile().length() > MIN_VALID_CHARS

    fun cacheAgeMs(): Long = if (hasCache()) System.currentTimeMillis() - cacheFile().lastModified() else Long.MAX_VALUE

    private fun cachedSections(): List<RefSection> =
        if (hasCache()) ReferenceParser.parse(cacheFile().readText(Charsets.UTF_8)) else emptyList()

    /**
     * The chunks to use for this question. Fetches only when the question looks like programming
     * and there is no fresh cache. Any failure falls back to whatever is already on disk.
     */
    fun sectionsFor(question: String, url: String = DEFAULT_URL): List<RefSection> {
        if (!ReferenceRetriever.looksLikeProgramming(question)) return emptyList()
        if (!hasCache() || cacheAgeMs() > FRESH_MS) {
            val fetched = fetch(url)
            if (fetched.isSuccess) return cachedSections()
        }
        return cachedSections()
    }

    /** Forces a refresh from [url] and reports how many chunks the new copy has. */
    fun refresh(url: String): Result<Int> = fetch(url)

    private fun fetch(url: String): Result<Int> {
        val clean = url.trim().ifEmpty { DEFAULT_URL }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(clean).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) {
                return Result.failure(Exception("اللينك رجّع ${conn.responseCode}"))
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = ReferenceParser.parse(text)
            if (text.length < MIN_VALID_CHARS || parsed.isEmpty()) {
                return Result.failure(Exception("الملف اللي في اللينك مش مرجع صالح"))
            }
            val tmp = File(context.filesDir, CACHE + ".tmp")
            tmp.writeText(text, Charsets.UTF_8)
            val dest = cacheFile()
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
            dest.setLastModified(System.currentTimeMillis())
            Result.success(parsed.size)
        } catch (e: Exception) {
            Result.failure(Exception("مش قادر أنزّل المرجع: " + (e.message ?: "مشكلة في النت")))
        } finally {
            conn?.disconnect()
        }
    }

    fun clearCache() {
        try {
            cacheFile().delete()
        } catch (e: Exception) {
            // nothing to do
        }
    }
}

/**
 * Puts the persona, his rules, a small slice of the programming reference and the few GitHub facts
 * that belong to the question into one prompt.
 */
object PromptBuilder {

    fun build(
        base: String,
        question: String,
        sections: List<RefSection>,
        local: Boolean,
        hits: List<GhHit> = emptyList()
    ): String {
        val sb = StringBuilder(base)
        if (ReferenceRetriever.looksLikeProgramming(question)) {
            val maxSections = if (local) {
                ReferenceRetriever.Budget.LOCAL_SECTIONS
            } else {
                ReferenceRetriever.Budget.GEMINI_SECTIONS
            }
            val maxChars = if (local) {
                ReferenceRetriever.Budget.LOCAL_CHARS
            } else {
                ReferenceRetriever.Budget.GEMINI_CHARS
            }
            val picked = ReferenceRetriever.pick(sections, question, maxSections, maxChars)
            if (picked.isNotEmpty()) {
                sb.append("\n\nمرجع برمجة — استخدمه في إجابتك، ولو السؤال مش موجود فيه قول إنك مش متأكد:\n")
                sb.append(ReferenceRetriever.render(picked))
            }
        }
        val facts = GitHubSearch.facts(hits, local)
        if (facts.isNotEmpty()) sb.append("\n\n").append(facts)
        return sb.toString()
    }
}
