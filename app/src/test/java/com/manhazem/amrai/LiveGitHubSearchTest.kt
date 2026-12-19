package com.manhazem.amrai

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Hits the real GitHub search with no token, the way a fresh install would, and checks that what
 * comes back is short, readable and points somewhere real.
 */
class LiveGitHubSearchTest {

    @Test
    fun publicSearchAnswersWithoutAnyAccount() {
        val answer = try {
            GitHubSearch("").search("kotlin http client error")
        } catch (e: Exception) {
            assumeTrue("no network here", false)
            return
        }
        println("GH hits=" + answer.hits.size + " note=" + answer.note)
        answer.hits.take(3).forEach { println("GH " + it.kind + " | " + it.title + " | " + it.url) }
        assumeTrue("public allowance was used up during this run", answer.note == null)
        assertTrue("no hits from the real GitHub", answer.hits.isNotEmpty())
        assertTrue(answer.hits.all { it.url.startsWith("https://github.com/") })
        val facts = GitHubSearch.facts(answer.hits, local = false)
        println("GH facts chars=" + facts.length)
        assertTrue(facts.length in 1..1000)
        assertTrue(facts.contains("https://github.com/"))
    }
}
