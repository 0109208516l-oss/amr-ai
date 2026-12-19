package com.manhazem.amrai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Pulls the real reference file over the network and runs the real parser and retriever on it.
 * Skipped automatically when there is no network.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LiveReferenceTest {

    @Test
    fun theRealFileDownloadsParsesAndAnswersAJavaScriptQuestion() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val store = ReferenceStore(ctx)
        val result = store.refresh(ReferenceStore.DEFAULT_URL)
        assumeTrue("no network: " + result.exceptionOrNull()?.message, result.isSuccess)
        val count = result.getOrThrow()
        println("REAL REFERENCE CHUNKS: $count")

        val sections = store.sectionsFor("ازاي أعمل دالة في javascript ترجع قيمة؟")
        println("PICKED: " + sections.joinToString(" | ") { it.title })
        assertTrue("parser produced too few chunks: $count", count >= 20)
        assertTrue("nothing picked for a JavaScript question", sections.isNotEmpty())
        assertTrue(
            "picked chunks are not about JavaScript: " + sections.map { it.title },
            sections.any { it.title.contains("JavaScript") }
        )
        val prompt = PromptBuilder.build("اسمك AMR Ai.", "ازاي أعمل دالة في javascript ترجع قيمة؟", sections, false)
        assertTrue(prompt.length > 200)
        assertTrue(prompt.contains("مرجع برمجة"))
    }
}
