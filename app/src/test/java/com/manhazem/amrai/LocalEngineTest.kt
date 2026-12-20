package com.manhazem.amrai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The local brain has to answer with a sentence when it cannot start, never by taking the app down.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LocalEngineTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun withNoModelTheReasonIsPlainArabic() {
        LocalModel(ctx).delete()
        val result = LocalEngine(ctx).load()
        assertTrue(result.isFailure)
        val why = result.exceptionOrNull()?.message.orEmpty()
        println("LOCAL-LOAD-REFUSED: " + why)
        assertTrue("the reason is not something he can read: $why", why.contains("الموديل"))
        assertTrue(why.contains("الإعدادات"))
    }

    @Test
    fun whenTheBrainIsGoneTheScreenStillHasASentence() {
        val engine = LocalEngine(ctx)
        val line = engine.deathMessage()
        println("BRAIN-DEATH: " + line.replace("\n", " | "))
        assertTrue("no plain Arabic when the brain dies: $line", line.contains("المخ المحلي"))
    }

    @Test
    fun freeMemoryIsReadable() {
        val mb = LocalEngine.freeRamMb(ctx)
        println("LOCAL free ram mb=" + mb)
        assertTrue("free memory could not be read", mb >= 0)
    }

    @Test
    fun aLoadThatCannotRunReturnsAFailureAndLeavesNoHalfState() {
        val engine = LocalEngine(ctx)
        engine.load()
        assertTrue(!engine.isLoaded)
        engine.close()
        assertTrue(!engine.isLoaded)
    }
}
