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
    private lateinit var fake: FakeResponder
    private lateinit var search: FakeSearch

    class FakeSearch(var answer: GhAnswer = GhAnswer(emptyList())) : CodeSearch {
        var calls = 0
        var lastQuestion: String? = null
        override fun search(question: String): GhAnswer {
            calls++
            lastQuestion = question
            return answer
        }
    }

    class FakeResponder(var reply: String = "اتنفذ.") : Responder {
        var calls = 0
        var lastSystem: String? = null
        var lastHistory: List<Msg> = emptyList()
        var failWith: String? = null
        override fun respond(system: String, history: List<Msg>): Result<String> {
            calls++
            lastSystem = system
            lastHistory = history
            failWith?.let { return Result.failure(Exception(it)) }
            return Result.success(reply)
        }
    }

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        ctx.getSharedPreferences("amrai", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("amrai_chat", Context.MODE_PRIVATE).edit().clear().commit()
        fake = FakeResponder()
        search = FakeSearch()
        MainActivity.responderOverride = fake
        MainActivity.searchOverride = search
        MainActivity.inlineNetwork = true
        val store = SettingsStore(ctx)
        store.apiKey = "TESTKEY"
        store.setForbidden(listOf("الكلام عن السياسة", "المواقع الإباحية"))
    }

    @After
    fun tearDown() {
        MainActivity.responderOverride = null
        MainActivity.searchOverride = null
        MainActivity.inlineNetwork = false
    }

    private fun launch(): MainActivity =
        Robolectric.buildActivity(MainActivity::class.java).setup().get()

    @Test
    fun blockedCommandNeverReachesTheEngine() {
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
    fun commandGoesToTheEngineAndTheReplyShows() {
        val a = launch()
        a.sendMessage("اكتبلي إعلان قصير لمحل كشري")
        assertEquals(1, fake.calls)
        val msgs = ChatStore(ctx).all()
        assertEquals(2, msgs.size)
        assertEquals("اتنفذ.", msgs[1].text)
        assertFalse(msgs[1].blocked)
    }

    @Test
    fun requestCarriesHisNamePersonaAndForbiddenList() {
        val a = launch()
        a.sendMessage("اكتبلي إعلان قصير")
        val system = fake.lastSystem!!
        assertTrue(system.contains("AMR Ai"))
        assertTrue(system.contains("الكلام عن السياسة"))
        assertTrue(system.contains("باختصار"))
    }

    @Test
    fun blockedTextNeverAppearsInTheNextRequest() {
        val a = launch()
        a.sendMessage("ايه رأيك في السياسة في مصر؟")
        a.sendMessage("اكتبلي إعلان قصير")
        assertEquals(1, fake.calls)
        assertFalse(fake.lastSystem!!.contains("رأيك في السياسة"))
        assertTrue(fake.lastHistory.none { it.text.contains("رأيك في السياسة") })
    }

    @Test
    fun turningTheListOffLetsTheSameCommandThrough() {
        SettingsStore(ctx).filterEnabled = false
        val a = launch()
        a.sendMessage("ايه رأيك في السياسة في مصر؟")
        assertEquals(1, fake.calls)
    }

    @Test
    fun aBuildWithNoBakedKeyAndNoTypedKeySaysWhereToPutItAndNeverCallsOut() {
        val baked = SettingsStore.DEFAULT_API_KEY
        SettingsStore.DEFAULT_API_KEY = ""
        try {
            ctx.getSharedPreferences("amrai", Context.MODE_PRIVATE).edit().remove("key").commit()
            val a = launch()
            a.sendMessage("اكتبلي إعلان قصير")
            assertEquals(0, fake.calls)
            val msgs = ChatStore(ctx).all()
            assertTrue(msgs.last().blocked)
            assertTrue(msgs.last().text.contains("الإعدادات"))
        } finally {
            SettingsStore.DEFAULT_API_KEY = baked
        }
    }

    @Test
    fun aFreshInstallAlreadyHasAKeyAndCallsOut() {
        // Nothing typed, nothing saved: the key comes from the build itself.
        ctx.getSharedPreferences("amrai", Context.MODE_PRIVATE).edit().remove("key").commit()
        val a = launch()
        a.sendMessage("اكتبلي إعلان قصير")
        assertEquals(1, fake.calls)
        assertTrue(SettingsStore(ctx).apiKey.isNotBlank())
    }

    @Test
    fun localEngineWithNoModelSaysSoAndNeverCallsOut() {
        SettingsStore(ctx).engine = "local"
        MainActivity.responderOverride = null
        val a = launch()
        a.sendMessage("اكتبلي إعلان قصير")
        val msgs = ChatStore(ctx).all()
        assertTrue(msgs.last().blocked)
        assertTrue(msgs.last().text.contains("الموديل المحلي"))
    }

    @Test
    fun engineChoicePersists() {
        val store = SettingsStore(ctx)
        assertEquals("gemini", store.engine)
        store.engine = "local"
        assertEquals("local", SettingsStore(ctx).engine)
        store.engine = "gemini"
        assertEquals("gemini", SettingsStore(ctx).engine)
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
        assertEquals("gemini", store.engine)
        assertEquals(3, store.forbidden().size)
        assertTrue(store.filterEnabled)
        assertTrue(store.systemPrompt().contains("AMR Ai"))
        assertTrue(store.referenceUrl.startsWith("https://drive.google.com/"))
    }

    @Test
    fun aBlockedCommandNeverBecomesAGitHubSearch() {
        val a = launch()
        a.sendMessage("ايه رأيك في السياسة في مصر؟")
        assertEquals("a blocked command must not reach GitHub", 0, search.calls)
        assertEquals(0, fake.calls)
    }

    @Test
    fun aCodeQuestionBringsGitHubFactsAndLinks() {
        search.answer = GhAnswer(
            listOf(GhHit("مشروع", "square/okhttp", "https://github.com/square/okhttp", "HTTP client — Kotlin"))
        )
        val a = launch()
        a.sendMessage("عندي error في kotlin http client")
        assertEquals(1, search.calls)
        assertTrue("facts never reached the prompt", fake.lastSystem!!.contains("square/okhttp"))
        assertTrue(fake.lastSystem!!.contains("https://github.com/square/okhttp"))
        val last = ChatStore(ctx).all().last()
        assertTrue("the answer carries no sources", last.links.any { it.url == "https://github.com/square/okhttp" })
    }

    @Test
    fun aUsedUpAllowanceIsSaidInPlainWords() {
        search.answer = GhAnswer(emptyList(), GitHubSearch.LIMIT_NOTE)
        val a = launch()
        a.sendMessage("اكتبلي دالة kotlin")
        val last = ChatStore(ctx).all().last()
        assertTrue("he was not told the allowance ran out", last.text.contains("عداده"))
    }

    @Test
    fun aPlainQuestionDoesNotSearchAtAll() {
        val a = launch()
        a.sendMessage("اكتبلي رسالة اعتذار لصاحبي")
        assertEquals(0, search.calls)
    }

    @Test
    fun aLocalModelThatCannotLoadIsSaidPlainlyAndTheAppStaysOpen() {
        SettingsStore(ctx).engine = "local"
        fake.failWith = "المخ المحلي مشتغلش على التليفون. السبب: OutOfMemoryError"
        val a = launch()
        a.sendMessage("اكتبلي حاجة")
        val last = ChatStore(ctx).all().last()
        assertTrue("the failure was not marked as a local-model failure", last.localBroken)
        assertTrue(last.blocked)
        assertTrue(last.text.contains("مشتغلش"))
        // The screen is still there and still usable.
        a.sendMessage("اكتبلي حاجة تانية")
        assertEquals(2, fake.calls)
    }

    @Test
    fun theLocalFailureFlagSurvivesARestart() {
        val m = Msg("السبب: كذا", false, true, false, emptyList(), true)
        assertTrue(Msg.fromJson(m.toJson()).localBroken)
        val plain = Msg("عادي", false)
        assertFalse(Msg.fromJson(plain.toJson()).localBroken)
    }

    @Test
    fun theWayBackToGeminiIsOfferedInWords() {
        assertTrue(ctx.getString(R.string.local_clear_switch).contains("Gemini"))
        assertTrue(ctx.getString(R.string.local_loading).contains("المخ المحلي"))
    }
}
