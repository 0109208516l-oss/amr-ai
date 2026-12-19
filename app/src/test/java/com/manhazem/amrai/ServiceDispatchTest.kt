package com.manhazem.amrai

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** The real path: no test double, so the request must leave for the background service. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
class ServiceDispatchTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.getSharedPreferences("amrai", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("amrai_chat", Context.MODE_PRIVATE).edit().clear().commit()
        MainActivity.responderOverride = null
        MainActivity.inlineNetwork = false
        SettingsStore(ctx).apiKey = "TESTKEY"
        SettingsStore(ctx).setForbidden(listOf("الكلام عن السياسة"))
    }

    @Test
    fun aNormalCommandGoesToTheBackgroundService() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        activity.sendMessage("اكتبلي إعلان قصير")

        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val next: Intent? = Shadows.shadowOf(app).nextStartedService
        assertNotNull("no service was started", next)
        assertEquals(RunService::class.java.name, next!!.component?.className)
        assertEquals(RunService.ACTION_RUN, next.action)
        assertEquals("اكتبلي إعلان قصير", next.getStringExtra(RunService.EXTRA_TEXT))
    }

    @Test
    fun aBlockedCommandNeverStartsTheService() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        activity.sendMessage("ايه رأيك في السياسة في مصر؟")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val next: Intent? = Shadows.shadowOf(app).nextStartedService
        assertTrue("service should not start for a blocked command", next == null)
        assertEquals(2, ChatStore(ctx).all().size)
    }
}
