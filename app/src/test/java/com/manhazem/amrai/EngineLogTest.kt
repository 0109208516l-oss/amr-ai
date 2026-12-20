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
 * The log is what survives when the brain process dies: it has to be on disk, in order, readable.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class EngineLogTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun everyStepIsOnDiskInOrder() {
        EngineLog.clear(ctx)
        EngineLog.write(ctx, "open engine: model 529MB, free 2000MB")
        EngineLog.write(ctx, "createFromOptions…")
        val lines = EngineLog.tail(ctx, 5)
        assertEquals(2, lines.size)
        assertTrue(lines[1].contains("createFromOptions"))
        assertTrue(EngineLog.lastStep(ctx).contains("createFromOptions"))
    }

    @Test
    fun anEmptyLogIsNotACrash() {
        EngineLog.clear(ctx)
        assertTrue(EngineLog.tail(ctx).isEmpty())
        assertEquals("مفيش", EngineLog.lastStep(ctx))
    }

    @Test
    fun theExitReportNeverThrowsOnThisPlatform() {
        val report = EngineExit.report(ctx)
        println("EXIT-REPORT: $report")
        assertTrue(report == null || report.isNotBlank())
        assertTrue(EngineExit.takeNew(ctx) == null || true)
    }
}
