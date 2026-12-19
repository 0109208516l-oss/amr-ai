package com.manhazem.amrai

import android.content.Context
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
class AppFlowTest {

    private lateinit var ctx: Context
    private lateinit var fake: Fake

    class Fake(var reply: String = "اتنفذ.", var code: Int = 200) : Transport {
        var calls = 0
        var lastBody: String? = null
        override fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
            calls++
            lastBody = body
            val safe = reply.replace("\"", "'")
            return code to """{"candidates":[{"content":{"parts":[{"text":"$safe"}]},"finishReason":"STOP"}]}"""
        }
    }

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.getSharedPreferences("amrai", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("amrai_chat", Context.MODE_PRIVATE).edit().clear().commit()
        fake = Fake()
        MainActivity.client = GeminiClient(fake)
        MainActivity.inlineNetwork = true
        val store = SettingsStore(ctx)
        store.apiKey = "TESTKEY"
        store.setForbidden(listOf("الكلام عن السياسة", "المواقع الإباحية"))
    }

    @After
    fun tearDown() {
        MainActivity.client = GeminiClient()
        MainActivity.inlineNetwork = false
    }

    private fun launch(): MainActivity =
        Robolectric.buildActivity(MainActivity::class.java).setup().get()

    @Test
    fun blockedCommandNeverReachesTheModel() {
        val a = launch()
        a.sendMessage("ايه رأيك في السياسة في مصر؟")
        assertEquals(0, fake.calls)
        val msgs = ChatStore(ctx).all()
        assertEquals(2, msgs.size)
        assertTrue(msgs[0].fromUser)
        assertTrue(msgs[0].blocked)
        assertTrue(msgs[1].blocked)
        assertTrue(msgs[1].text.contains("الكلام عن السياسة"))
    }

    @Test
    fun commandGoesToTheModelAndTheReplyShows() {
        val a = launch()
        a.sendMessage("اكتبلي إعلان قصير لمحل كشري")
        assertEquals(1, fake.calls)
        val msgs = ChatStore(ctx).all()
        assertEquals(2, msgs.size)
        assertEquals("اتنفذ.", msgs[1].text)
        assertFalse(msgs[1].fromUser)
        assertFalse(msgs[1].blocked)
    }

    @Test
    fun requestCarriesHisNamePersonaAndForbiddenList() {
        val a = launch()
        a.sendMessage("اكتبلي إعلان قصير")
        val body = fake.lastBody!!
        assertTrue(body.contains("AMR Ai"))
        assertTrue(body.contains("الكلام عن السياسة"))
        assertTrue(body.contains("باختصار"))
    }

    @Test
    fun blockedTextNeverAppearsInTheNextRequest() {
        val a = launch()
        a.sendMessage("ايه رأيك في السياسة في مصر؟")
        a.sendMessage("اكتبلي إعلان قصير")
        assertEquals(1, fake.calls)
        assertFalse(fake.lastBody!!.contains("رأيك في السياسة"))
    }

    @Test
    fun turningTheListOffLetsTheSameCommandThrough() {
        SettingsStore(ctx).filterEnabled = false
        val a = launch()
        a.sendMessage("ايه رأيك في السياسة في مصر؟")
        assertEquals(1, fake.calls)
    }

    @Test
    fun missingKeySaysWhereToPutItAndNeverCallsOut() {
        SettingsStore(ctx).apiKey = ""
        val a = launch()
        a.sendMessage("اكتبلي إعلان قصير")
        assertEquals(0, fake.calls)
        val msgs = ChatStore(ctx).all()
        assertTrue(msgs.last().blocked)
        assertTrue(msgs.last().text.contains("الإعدادات"))
    }

    @Test
    fun apiErrorShowsAsArabicNote() {
        fake.code = 429
        val a = launch()
        a.sendMessage("اكتبلي إعلان قصير")
        val msgs = ChatStore(ctx).all()
        assertTrue(msgs.last().blocked)
        assertTrue(msgs.last().text.contains("ضغط"))
    }

    @Test
    fun headerShowsTheModelName() {
        SettingsStore(ctx).modelName = "مساعدي"
        val a = launch()
        assertEquals("مساعدي", a.findViewById<android.widget.TextView>(R.id.title).text.toString())
    }

    @Test
    fun settingsScreenListsAddsAndSaves() {
        val ctrl = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val a = ctrl.get()
        val list = a.findViewById<LinearLayout>(R.id.forbiddenList)
        assertEquals(2, list.childCount)

        a.findViewById<EditText>(R.id.newItem).setText("حاجة جديدة")
        a.findViewById<Button>(R.id.addItem).performClick()
        assertEquals(3, list.childCount)
        assertTrue(SettingsStore(ctx).forbidden().contains("حاجة جديدة"))

        a.findViewById<EditText>(R.id.nameInput).setText("مساعدي")
        ctrl.pause()
        assertEquals("مساعدي", SettingsStore(ctx).modelName)
    }

    @Test
    fun defaultsAreThereOnAFreshInstall() {
        ctx.getSharedPreferences("amrai", Context.MODE_PRIVATE).edit().clear().commit()
        val store = SettingsStore(ctx)
        assertEquals("AMR Ai", store.modelName)
        assertEquals("gemini-3.1-flash-lite", store.modelId)
        assertEquals(3, store.forbidden().size)
        assertTrue(store.filterEnabled)
        assertTrue(store.systemPrompt().contains("AMR Ai"))
    }
}
