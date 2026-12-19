package com.manhazem.amrai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceTest {

    private val doc = """
        # مرجع

        ## HTML
        ### العناصر
        div و span و h1 عناصر أساسية في HTML.
        ### اللينكات
        الوسم a بيعمل لينك بـ href.

        ## JavaScript
        ### الدوال
        function add(a, b) { return a + b; } الدوال في JavaScript بترجع قيمة.
        ### المصفوفات
        const list = [1, 2, 3]; المصفوفة array بتجمع قيم.

        ## Git
        git add و git commit و git push هي أوامر Git الأساسية.
    """.trimIndent()

    @Test
    fun splitsOnH3InsideH2() {
        val s = ReferenceParser.parse(doc)
        assertEquals(5, s.size)
        assertEquals("HTML › العناصر", s[0].title)
        assertEquals("JavaScript › الدوال", s[2].title)
    }

    @Test
    fun anH2WithNoH3StaysOneChunk() {
        val s = ReferenceParser.parse(doc)
        assertEquals("Git", s[4].title)
        assertTrue(s[4].body.contains("git push"))
    }

    @Test
    fun picksTheChunkThatMatchesTheQuestion() {
        val s = ReferenceParser.parse(doc)
        val picked = ReferenceRetriever.pick(s, "ازاي أعمل دالة في javascript", 2, 2000)
        assertTrue(picked.isNotEmpty())
        assertEquals("JavaScript › الدوال", picked[0].title)
    }

    @Test
    fun respectsTheCharacterBudget() {
        val s = ReferenceParser.parse(doc)
        val picked = ReferenceRetriever.pick(s, "html javascript git", 4, 60)
        val chars = picked.sumOf { it.text.length }
        assertTrue("budget blown: $chars", chars <= 60)
    }

    @Test
    fun respectsTheSectionBudget() {
        val s = ReferenceParser.parse(doc)
        val picked = ReferenceRetriever.pick(s, "html javascript git لينك دالة", 1, 100000)
        assertEquals(1, picked.size)
    }

    @Test
    fun localGetsFewerChunksThanGemini() {
        val s = ReferenceParser.parse(doc)
        val q = "html javascript git"
        val local = ReferenceRetriever.pick(
            s, q,
            ReferenceRetriever.Budget.LOCAL_SECTIONS,
            ReferenceRetriever.Budget.LOCAL_CHARS
        )
        val gemini = ReferenceRetriever.pick(
            s, q,
            ReferenceRetriever.Budget.GEMINI_SECTIONS,
            ReferenceRetriever.Budget.GEMINI_CHARS
        )
        assertTrue(local.size <= ReferenceRetriever.Budget.LOCAL_SECTIONS)
        assertTrue(gemini.size >= local.size)
    }

    @Test
    fun programmingQuestionsAreRecognised() {
        assertTrue(ReferenceRetriever.looksLikeProgramming("ازاي أرفع موقع على جيت هاب؟"))
        assertTrue(ReferenceRetriever.looksLikeProgramming("عندي error في الـ JSON"))
        assertFalse(ReferenceRetriever.looksLikeProgramming("اكتبلي اسم لمحل كشري"))
    }

    @Test
    fun nonProgrammingQuestionsCarryNoReference() {
        val s = ReferenceParser.parse(doc)
        val prompt = PromptBuilder.build("اسمك AMR Ai.", "اكتبلي إعلان لمحل كشري", s, false)
        assertFalse(prompt.contains("مرجع برمجة"))
    }

    @Test
    fun programmingQuestionsCarryOnlyTheMatchingChunk() {
        val s = ReferenceParser.parse(doc)
        val prompt = PromptBuilder.build("اسمك AMR Ai.", "ازاي أعمل دالة في javascript", s, false)
        assertTrue(prompt.contains("مرجع برمجة"))
        assertTrue(prompt.contains("الدوال"))
        assertFalse(prompt.contains("git push"))
    }

    @Test
    fun emptyReferenceLeavesThePromptAlone() {
        val prompt = PromptBuilder.build("اسمك AMR Ai.", "ازاي أعمل دالة في javascript", emptyList(), false)
        assertEquals("اسمك AMR Ai.", prompt)
    }
}
