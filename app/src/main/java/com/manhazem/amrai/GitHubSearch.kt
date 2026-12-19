package com.manhazem.amrai

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One thing GitHub turned up: a repo, a discussion, or a piece of code. */
data class GhHit(val kind: String, val title: String, val url: String, val detail: String)

/** What a search came back with, plus the one line the person should see when GitHub said no. */
data class GhAnswer(
    val hits: List<GhHit>,
    val note: String? = null,
    /** The token was refused, so the search fell back to the anonymous allowance. */
    val tokenRefused: Boolean = false
)

interface CodeSearch {
    fun search(question: String): GhAnswer
}

/**
 * GitHub's public search, used when the question is about code, a library, an error, or how
 * somebody else solved the same thing.
 *
 * No account is needed: repository and discussion search both answer without a token. Code search
 * is the one that demands a login, so it runs only when he has put his own token in the settings.
 * Without a token everything else still works, and when the public allowance runs out the person
 * is told in one plain line instead of being left with a silent failure.
 */
class GitHubSearch(
    private val token: String = "",
    private val get: (String, Map<String, String>) -> Pair<Int, String> = ::httpGet
) : CodeSearch {

    companion object {
        const val API = "https://api.github.com"
        const val PER_KIND = 3
        const val MAX_QUERY_WORDS = 6

        const val LIMIT_NOTE =
            "بحث جيت هاب العام خلص عداده دلوقتي. هيفتح تاني بعد شوية — أو حط مفتاح GitHub في الإعدادات وابحث براحتك."

        const val TOKEN_REFUSED_NOTE =
            "مفتاح GitHub اللي معايا مش مقبول دلوقتي، فببحث بالحد العام. تقدر تحط مفتاحك من الحسابات."

        fun httpGet(url: String, headers: Map<String, String>): Pair<Int, String> {
            val conn = URL(url).openConnection() as HttpURLConnection
            return try {
                conn.connectTimeout = 15000
                conn.readTimeout = 20000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "AMR-Ai-Android")
                for ((k, v) in headers) conn.setRequestProperty(k, v)
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                code to text
            } finally {
                conn.disconnect()
            }
        }

        /** A search is worth making only when the question is about code or names GitHub. */
        fun shouldSearch(question: String): Boolean {
            val norm = ArabicText.normalize(question)
            if (norm.isBlank()) return false
            if (norm.contains("github") || norm.contains("جيت هاب") || norm.contains("جيتهاب")) return true
            return ReferenceRetriever.looksLikeProgramming(question)
        }

        /**
         * The words GitHub is asked about. Latin words first because the code on GitHub is Latin;
         * if there are none the Arabic words still get a try.
         */
        fun query(question: String): String {
            val words = ReferenceRetriever.tokens(question)
                .filter { it.length >= 2 }
                .distinct()
            if (words.isEmpty()) return ""
            val latin = words.filter { it.any { c -> c.code in 32..126 } }
            val picked = (if (latin.isNotEmpty()) latin else words).take(MAX_QUERY_WORDS)
            return picked.joinToString("+") { URLEncoder.encode(it, "UTF-8") }
        }

        fun facts(hits: List<GhHit>, local: Boolean): String {
            if (hits.isEmpty()) return ""
            val budget = if (local) 400 else 1000
            val sb = StringBuilder("نتائج من بحث جيت هاب — حقائق مختصرة، استخدمها في الإجابة، واذكر اللينك اللي جبت منه:\n")
            for (h in hits) {
                val line = StringBuilder("• ").append(h.kind).append(": ").append(h.title)
                if (h.detail.isNotBlank()) line.append(" — ").append(h.detail)
                line.append(" — ").append(h.url).append('\n')
                if (sb.length + line.length > budget) break
                sb.append(line)
            }
            return if (sb.lines().size <= 1) "" else sb.toString().trim()
        }
    }

    private fun headers(): Map<String, String> =
        if (token.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer " + token.trim())

    override fun search(question: String): GhAnswer {
        val q = query(question)
        if (q.isBlank()) return GhAnswer(emptyList())
        val withToken = token.isNotBlank()
        val first = run(q, withToken)
        if (withToken && first.tokenRefused) {
            // The key was refused: search anyway, on the public allowance, and say so.
            val second = run(q, false)
            return second.copy(note = second.note ?: TOKEN_REFUSED_NOTE, tokenRefused = true)
        }
        return first
    }

    private fun run(q: String, withToken: Boolean): GhAnswer {
        val hits = ArrayList<GhHit>()
        var note: String? = null
        var refused = false
        val h = if (withToken) headers() else emptyMap()

        val repos = runCatching { get("$API/search/repositories?q=$q&per_page=$PER_KIND", h) }
        val issues = runCatching { get("$API/search/issues?q=$q&per_page=$PER_KIND", h) }
        val code = if (withToken) {
            runCatching { get("$API/search/code?q=$q&per_page=$PER_KIND", h) }
        } else {
            null
        }

        for (attempt in listOf(repos, issues, code)) {
            val (status, body) = attempt?.getOrNull() ?: continue
            when {
                status in 200..299 -> hits.addAll(parse(body))
                isLimit(status, body) -> note = LIMIT_NOTE
                status == 401 || status == 403 -> refused = withToken
            }
        }
        return GhAnswer(hits.distinctBy { it.url }, note, refused)
    }

    private fun isLimit(status: Int, body: String): Boolean =
        (status == 403 || status == 429) && body.contains("rate limit", ignoreCase = true)

    private fun parse(body: String): List<GhHit> {
        val out = ArrayList<GhHit>()
        val root = try {
            JSONObject(body)
        } catch (e: Exception) {
            return out
        }
        val items = root.optJSONArray("items") ?: return out
        for (i in 0 until items.length()) {
            val it = items.optJSONObject(i) ?: continue
            val url = it.optString("html_url")
            if (url.isBlank()) continue
            when {
                it.has("full_name") -> {
                    val stars = it.optInt("stargazers_count")
                    val lang = it.optString("language")
                    val detail = listOfNotNull(
                        it.optString("description").takeIf { d -> d.isNotBlank() },
                        lang.takeIf { l -> l.isNotBlank() },
                        if (stars > 0) "★$stars" else null
                    ).joinToString(" — ")
                    out.add(GhHit("مشروع", it.optString("full_name"), url, detail))
                }
                it.has("repository") -> {
                    val repo = it.optJSONObject("repository")?.optString("full_name").orEmpty()
                    val path = it.optString("path")
                    out.add(GhHit("كود", "$repo/$path", url, ""))
                }
                else -> {
                    val repo = it.optString("repository_url").substringAfter("/repos/", "")
                    val state = it.optString("state")
                    out.add(GhHit("مناقشة", it.optString("title"), url, repo + if (state.isNotBlank()) " — $state" else ""))
                }
            }
        }
        return out
    }
}
