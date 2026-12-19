package com.manhazem.amrai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The defect he hit: he installed 1.3, typed a message, and the app said there was no Gemini key.
 * These tests start from the same place he did - a phone with nothing saved - and prove the build
 * itself carries the key, and that the key the app reads really works against Google.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FreshInstallKeyTest {

    private fun cleanContext(): Context {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("amrai", Context.MODE_PRIVATE).edit().clear().commit()
        return ctx
    }

    @Test
    fun freshInstallHasAKeyWithNothingTyped() {
        val store = SettingsStore(cleanContext())
        val key = store.apiKey
        println("FRESH key length=" + key.length + " head=" + key.take(4) + " model=" + store.modelId)
        assertTrue("the build shipped with no key", key.isNotBlank())
        assertEquals(SettingsStore.DEFAULT_API_KEY, key)
    }

    @Test
    fun clearingTheFieldFallsBackToTheBakedKey() {
        val store = SettingsStore(cleanContext())
        store.apiKey = "   "
        assertTrue("a blank field left the app with no key", store.apiKey.isNotBlank())
        assertEquals(SettingsStore.DEFAULT_API_KEY, store.apiKey)
    }

    /** Live: the key a fresh install reads is sent to Google and Google answers. */
    @Test
    fun freshInstallReachesGeminiWithNoSetup() {
        val store = SettingsStore(cleanContext())
        val out = GeminiClient().send(
            store.apiKey,
            store.modelId,
            SettingsStore.DEFAULT_PERSONA,
            listOf(Msg("قول أهلاً في سطر واحد", true))
        )
        println("LIVE-FRESH ok=" + out.isSuccess + " reply=" + out.getOrNull() + " err=" + out.exceptionOrNull()?.message)
        assertTrue("call failed: " + out.exceptionOrNull()?.message, out.isSuccess)
        assertTrue(out.getOrNull()!!.isNotBlank())
    }
}
