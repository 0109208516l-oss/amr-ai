package com.manhazem.amrai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * The other defect: the local model never finished downloading, because the address the app asked
 * was a gated Hugging Face page that answered 401 and never sent a byte.
 *
 * This test runs the real downloader against the real Drive pieces, starting from a half-finished
 * file, and checks the finished file byte for byte. It pulls ~530 MB, so it only runs when asked:
 *   ./gradlew test --tests '*LocalModelDownloadTest*' -Dmodel.download.test=true
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LocalModelDownloadTest {

    private val reference = File("/downloads/model/gemma3-1b-it-int4.task")

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    @Test
    fun finishesAHalfDownloadedModelFromDrive() {
        assumeTrue("run with -Dmodel.download.test=true", System.getProperty("model.download.test") == "true")
        assumeTrue("reference model missing", reference.exists())
        assertEquals(LocalModel.TOTAL_BYTES, reference.length())

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val model = LocalModel(ctx)
        model.delete()

        // Start where a dropped download would leave him: one full piece plus a bit of the next.
        val seed = LocalModel.PART_BYTES + 1_000_000L
        RandomAccessFile(model.file, "rw").use { out ->
            reference.inputStream().use { input ->
                val buf = ByteArray(1 shl 20)
                var left = seed
                while (left > 0) {
                    val n = input.read(buf, 0, minOf(left, buf.size.toLong()).toInt())
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    left -= n
                }
            }
        }
        assertEquals(seed, model.file.length())

        val seen = mutableListOf<Int>()
        val result = model.download { pct, _ -> if (seen.isEmpty() || seen.last() != pct) seen.add(pct) }
        println("DOWNLOAD ok=" + result.isSuccess + " err=" + result.exceptionOrNull()?.message +
            " bytes=" + model.file.length() + " progress=" + seen.first() + ".." + seen.last() +
            " steps=" + seen.size)

        assertTrue("download failed: " + result.exceptionOrNull()?.message, result.isSuccess)
        assertEquals(LocalModel.TOTAL_BYTES, model.file.length())
        assertTrue(model.isReady())
        val digest = sha256(model.file)
        println("DOWNLOAD sha256=" + digest)
        assertEquals("e3d981c01aeaaac69a84ffa0d4be13281b3176731063f1bea1c9fe6887bd9dee", digest)
        assertEquals(100, seen.last())
        // Progress must climb, never jump backwards.
        assertEquals(seen.sorted(), seen)
        model.delete()
    }
}
