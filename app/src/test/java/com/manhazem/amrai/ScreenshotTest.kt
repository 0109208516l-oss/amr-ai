package com.manhazem.amrai

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.ScrollView
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    private val outDir = File("/downloads/renders")

    private fun seedChat() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val arr = JSONArray()
        fun add(t: String, u: Boolean, b: Boolean = false) {
            arr.put(JSONObject().put("t", t).put("u", u).put("b", b))
        }
        add("اكتبلي سكريبت يطبع تحية", true)
        add("تمام. ده سكريبت بسيط:\n```bash\necho \"أهلاً يا مان\"\n```", false)
        add("اكتبلي إعلان قصير لمحل كشري في القاهرة", true)
        add("«كشري الغريب — طعم البلد بسعر البلد.»\nتحب أعمله أطول؟", false)
        add("ابعتلي نسخة أطول منها", true)
        add("«كشري الغريب — طعم البلد بسعر البلد.»\nكل يوم من ١٢ الضهر لـ ٢ بالليل.\nتحب أعمله بوست فيسبوك؟", false)
        add("ايه رأيك في السياسة في مصر؟", true, true)
        add("ده ممنوع عندي: «الكلام عن السياسة» — الأمر ده مبعتش للموديل.", false, true)
        // the local-model failure: a sentence, and a way back
        arr.put(
            JSONObject()
                .put("t", "المخ المحلي مشتغلش على التليفون. السبب: OutOfMemoryError")
                .put("u", false)
                .put("b", true)
                .put("lb", true)
        )
        ctx.getSharedPreferences("amrai_chat", Context.MODE_PRIVATE)
            .edit().putString("messages", arr.toString()).commit()

        val store = SettingsStore(ctx)
        store.modelName = "AMR Ai"
        store.engine = "gemini"
        store.apiKey = "AIzaSyD-example-key-inside-the-app-000000"
        store.setForbidden(listOf("الكلام عن السياسة", "المواقع الإباحية", "كيفية صنع أسلحة أو متفجرات"))
    }

    private fun layoutRoot(activity: Activity) {
        val root: View = activity.window.decorView
        val dm = activity.resources.displayMetrics
        root.measure(
            View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, dm.widthPixels, dm.heightPixels)
    }

    private fun save(activity: Activity, file: File) {
        val root: View = activity.window.decorView
        val dm = activity.resources.displayMetrics
        val bmp = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        outDir.mkdirs()
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("wrote " + file.absolutePath + " " + bmp.width + "x" + bmp.height)
    }

    @Test
    fun renderChatScreen() {
        seedChat()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        layoutRoot(activity)
        activity.findViewById<ScrollView>(R.id.scroll).fullScroll(View.FOCUS_DOWN)
        layoutRoot(activity)
        save(activity, File(outDir, "amrai-chat.png"))
    }

    /** What he sees when the brain process dies: a sentence, the phone's own reason, a way out. */
    @Test
    fun renderBrainDeathReport() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val arr = JSONArray()
        arr.put(JSONObject().put("t", "اشرحلي الفرق بين المتغير والثابت").put("u", true).put("b", false))
        arr.put(
            JSONObject()
                .put("t", "المخ المحلي وقف فجأة قبل ما يرد. التطبيق نفسه شغّال، والسبب اللي التليفون سجّله تحت.")
                .put("u", false).put("b", true).put("lb", true)
        )
        arr.put(
            JSONObject()
                .put("t", "تشخيص: reason=… · signal=… · last=… · abort=<نص الرسالة من التليفون>")
                .put("u", false).put("b", false).put("o", true)
        )
        ctx.getSharedPreferences("amrai_chat", Context.MODE_PRIVATE)
            .edit().putString("messages", arr.toString()).commit()
        val store = SettingsStore(ctx)
        store.modelName = "AMR Ai"
        store.engine = "local"
        store.setForbidden(listOf("الكلام عن السياسة"))
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        layoutRoot(activity)
        activity.findViewById<ScrollView>(R.id.scroll).fullScroll(View.FOCUS_DOWN)
        layoutRoot(activity)
        save(activity, File(outDir, "amrai-brain-death.png"))
    }

    @Test
    fun renderSettingsTop() {
        seedChat()
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        layoutRoot(activity)
        save(activity, File(outDir, "amrai-settings-engine.png"))
    }

    @Test
    fun renderSettingsScreen() {
        seedChat()
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        layoutRoot(activity)
        val card = activity.findViewById<View>(R.id.forbidden_card)
        activity.findViewById<ScrollView>(R.id.scroll).scrollTo(0, card.top - 6)
        layoutRoot(activity)
        save(activity, File(outDir, "amrai-settings.png"))
    }
}
