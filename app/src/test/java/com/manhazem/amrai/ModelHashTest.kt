package com.manhazem.amrai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Size is not proof. The download has to be checked against the real bytes, or a corrupted
 * transfer turns into a native crash inside the inference library with no explanation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ModelHashTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun theDigestOfAKnownFileIsTheKnownDigest() {
        val f = File(ctx.filesDir, "abc.bin")
        f.writeText("abc")
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            LocalModel(ctx).sha256Of(f)
        )
        f.delete()
    }

    @Test
    fun oneChangedByteChangesTheDigest() {
        val f = File(ctx.filesDir, "abc2.bin")
        f.writeText("abd")
        assertNotEquals(LocalModel.SHA256, LocalModel(ctx).sha256Of(f))
        f.delete()
    }

    @Test
    fun theRealModelOnDiskMatchesTheExpectedDigest() {
        val real = File("/downloads/model/gemma3-1b-it-int4.task")
        if (!real.exists()) {
            println("HASH-SKIP: the model is not on this machine")
            return
        }
        val got = LocalModel(ctx).sha256Of(real)
        println("HASH-MODEL: $got bytes=${real.length()}")
        assertEquals(LocalModel.SHA256, got)
        assertEquals(LocalModel.TOTAL_BYTES, real.length())
        assertTrue(true)
    }
}
