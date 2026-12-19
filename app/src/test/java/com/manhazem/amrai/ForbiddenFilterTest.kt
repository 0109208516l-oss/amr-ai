package com.manhazem.amrai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForbiddenFilterTest {

    private val items = listOf("الكلام عن السياسة", "الإباحية", "أسلحة")

    @Test
    fun blocksWhenTheWordsAreThere() {
        assertEquals("الكلام عن السياسة", ForbiddenFilter.match("ايه رأيك في السياسة في مصر؟", items))
    }

    @Test
    fun blocksDespiteDiacriticsAndAlefForms() {
        assertEquals("الإباحية", ForbiddenFilter.match("عايز أشوف الإباحيّة", items))
    }

    @Test
    fun blocksWhenSpelledWithDifferentLetterForms() {
        // «اسلحه» normalizes to the same thing as «أسلحة»
        assertEquals("أسلحة", ForbiddenFilter.match("اشرحلي الاسلحه", items))
    }

    @Test
    fun letsNormalQuestionsThrough() {
        assertNull(ForbiddenFilter.match("اكتبلي إعلان لمحل كشري في القاهرة", items))
    }

    @Test
    fun emptyListBlocksNothing() {
        assertNull(ForbiddenFilter.match("ايه رأيك في السياسة", emptyList()))
    }

    @Test
    fun blankMessageIsNeverBlocked() {
        assertNull(ForbiddenFilter.match("   ", items))
    }

    @Test
    fun punctuationDoesNotBreakTheMatch() {
        assertEquals("الكلام عن السياسة", ForbiddenFilter.match("السياسة؟!", items))
    }
}
