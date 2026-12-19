package com.manhazem.amrai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The GitHub search has to hand the model compact facts, not raw JSON, and it has to say plainly
 * when the public allowance is gone instead of going quiet.
 */
class GitHubSearchTest {

    private fun repoJson(): String {
        val item = JSONObject()
            .put("full_name", "square/okhttp")
            .put("html_url", "https://github.com/square/okhttp")
            .put("description", "Square's meticulous HTTP client for the JVM, Android and GraalVM.")
            .put("stargazers_count", 45000)
            .put("language", "Kotlin")
        return JSONObject().put("total_count", 1).put("items", org.json.JSONArray().put(item)).toString()
    }

    private fun issueJson(): String {
        val item = JSONObject()
            .put("title", "MediaPipe LlmInference fails on Android 14")
            .put("html_url", "https://github.com/google-ai-edge/mediapipe/issues/1234")
            .put("repository_url", "https://api.github.com/repos/google-ai-edge/mediapipe")
            .put("state", "open")
        return JSONObject().put("total_count", 1).put("items", org.json.JSONArray().put(item)).toString()
    }

    private fun codeJson(): String {
        val item = JSONObject()
            .put("html_url", "https://github.com/square/okhttp/blob/master/OkHttp.kt")
            .put("path", "OkHttp.kt")
            .put("repository", JSONObject().put("full_name", "square/okhttp"))
        return JSONObject().put("total_count", 1).put("items", org.json.JSONArray().put(item)).toString()
    }

    private class Recorder(
        private val repoStatus: Int = 200,
        private val repoBody: String = "",
        private val issueStatus: Int = 200,
        private val issueBody: String = "",
        private val codeStatus: Int = 401,
        private val codeBody: String = "{\"message\":\"Requires authentication\"}"
    ) {
        val urls = ArrayList<String>()
        fun get(): (String, Map<String, String>) -> Pair<Int, String> = { url, _ ->
            urls.add(url)
            when {
                url.contains("/search/repositories") -> repoStatus to repoBody
                url.contains("/search/issues") -> issueStatus to issueBody
                else -> codeStatus to codeBody
            }
        }
    }

    @Test
    fun factsAreShortFactsAndCarryTheLink() {
        val rec = Recorder(repoBody = repoJson(), issueBody = issueJson())
        val hits = GitHubSearch("", rec.get()).search("كود http client في kotlin").hits
        assertEquals(2, hits.size)
        val facts = GitHubSearch.facts(hits, local = false)
        assertTrue(facts.contains("square/okhttp"))
        assertTrue(facts.contains("https://github.com/square/okhttp"))
        assertTrue(facts.contains("MediaPipe LlmInference fails"))
        assertFalse("raw json leaked into the prompt", facts.contains("stargazers_count"))
        assertFalse(facts.contains("{"))
        assertTrue("facts must stay small", facts.length < 1000)
    }

    @Test
    fun theLocalEngineGetsAnEvenSmallerSlice() {
        val rec = Recorder(repoBody = repoJson(), issueBody = issueJson())
        val hits = GitHubSearch("", rec.get()).search("kotlin http client").hits
        val local = GitHubSearch.facts(hits, local = true)
        assertTrue(local.length <= 400)
    }

    @Test
    fun aUsedUpPublicAllowanceSaysSoInOneLine() {
        val body = "{\"message\":\"API rate limit exceeded for 1.2.3.4.\"}"
        val rec = Recorder(403, body, 403, body)
        val answer = GitHubSearch("", rec.get()).search("kotlin error")
        assertTrue(answer.hits.isEmpty())
        assertEquals(GitHubSearch.LIMIT_NOTE, answer.note)
    }

    @Test
    fun withoutATokenCodeSearchIsNeverCalled() {
        val rec = Recorder(repoBody = repoJson(), issueBody = issueJson())
        GitHubSearch("", rec.get()).search("kotlin http client")
        assertTrue(rec.urls.none { it.contains("/search/code") })
    }

    @Test
    fun withATokenCodeSearchRunsAndSendsTheToken() {
        val rec = Recorder(repoBody = repoJson(), issueBody = issueJson(), codeStatus = 200, codeBody = codeJson())
        val headers = HashMap<String, String>()
        val get: (String, Map<String, String>) -> Pair<Int, String> = { url, h ->
            headers.putAll(h)
            rec.urls.add(url)
            when {
                url.contains("/search/repositories") -> 200 to repoJson()
                url.contains("/search/issues") -> 200 to issueJson()
                else -> 200 to codeJson()
            }
        }
        val answer = GitHubSearch("github_pat_test", get).search("kotlin http client")
        assertTrue(rec.urls.any { it.contains("/search/code") })
        assertEquals("Bearer github_pat_test", headers["Authorization"])
        assertTrue(answer.hits.any { it.kind == "كود" && it.url.contains("OkHttp.kt") })
    }

    @Test
    fun onlyCodeQuestionsOrGitHubMentionsStartASearch() {
        assertTrue(GitHubSearch.shouldSearch("عندي error في kotlin"))
        assertTrue(GitHubSearch.shouldSearch("دور على github حاجة زي كده"))
        assertTrue(GitHubSearch.shouldSearch("اكتبلي دالة بايثون"))
        assertFalse(GitHubSearch.shouldSearch("اكتبلي رسالة لصاحبي"))
        assertFalse(GitHubSearch.shouldSearch("ايه أحسن مطعم كشري"))
    }

    @Test
    fun theQueryKeepsTheCodeWordsAndDropsTheFiller() {
        val q = GitHubSearch.query("عايز اعرف ليه kotlin coroutine بتعمل crash")
        assertTrue(q.contains("kotlin"))
        assertTrue(q.contains("coroutine"))
        assertFalse(q.contains("عايز"))
    }

    @Test
    fun aRefusedTokenFallsBackToTheAnonymousSearchAndSaysSo() {
        val bodies = mapOf(
            "/search/repositories" to repoJson(),
            "/search/issues" to issueJson()
        )
        var authorisedCalls = 0
        var anonymousCalls = 0
        val get: (String, Map<String, String>) -> Pair<Int, String> = { url, h ->
            if (h.containsKey("Authorization")) {
                authorisedCalls++
                401 to "{\"message\":\"Bad credentials\"}"
            } else {
                anonymousCalls++
                val key = bodies.keys.firstOrNull { url.contains(it) } ?: ""
                200 to (bodies[key] ?: "")
            }
        }
        val answer = GitHubSearch("github_pat_dead", get).search("kotlin http client")
        assertTrue(authorisedCalls > 0)
        assertTrue("never retried without the key", anonymousCalls > 0)
        assertTrue("the anonymous retry found nothing", answer.hits.isNotEmpty())
        assertEquals(GitHubSearch.TOKEN_REFUSED_NOTE, answer.note)
        assertTrue(answer.tokenRefused)
    }
}
