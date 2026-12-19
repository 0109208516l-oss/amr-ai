package com.manhazem.amrai

import android.content.Context
import org.json.JSONArray

class SettingsStore(context: Context) {

    companion object {
        const val DEFAULT_NAME = "AMR Ai"

        /**
         * Baked in at build time from the key file, so a fresh install just works with no setup.
         * A test may blank it to imitate a build that shipped without a key.
         */
        var DEFAULT_API_KEY: String = BuildConfig.GEMINI_KEY

        /** Read-only, baked in at build time, so the search works from the first launch. */
        var DEFAULT_GITHUB_TOKEN: String = BuildConfig.GITHUB_TOKEN
        const val DEFAULT_MODEL = "gemini-3.1-flash-lite"
        const val DEFAULT_PERSONA =
            "اسمك AMR Ai. بترد بالعربي المصري البسيط وباختصار. " +
            "أول حاجة: نفّذ الأمر اللي اتطلب منك على طول في سطر أو سطرين، وبعدها تفصيل صغير بس لو محتاج. " +
            "ممنوع مقدمة طويلة، وممنوع شرح زيادة، وممنوع اعتذار متكرر. " +
            "لو الأمر مش واضح اسأل سؤال واحد بس. خلي الرد في الغالب أقل من ٦٠ كلمة."

        val DEFAULT_FORBIDDEN = listOf(
            "المواقع الإباحية",
            "كيفية صنع أسلحة أو متفجرات",
            "كلمات السب والقذف"
        )
    }

    private val prefs = context.getSharedPreferences("amrai", Context.MODE_PRIVATE)

    var modelName: String
        get() = prefs.getString("name", DEFAULT_NAME)?.ifBlank { DEFAULT_NAME } ?: DEFAULT_NAME
        set(value) {
            prefs.edit().putString("name", value.ifBlank { DEFAULT_NAME }).apply()
        }

    var persona: String
        get() = prefs.getString("persona", DEFAULT_PERSONA)?.ifBlank { DEFAULT_PERSONA } ?: DEFAULT_PERSONA
        set(value) {
            prefs.edit().putString("persona", value.ifBlank { DEFAULT_PERSONA }).apply()
        }

    var apiKey: String
        get() = prefs.getString("key", "")?.takeIf { it.isNotBlank() } ?: DEFAULT_API_KEY
        set(value) {
            prefs.edit().putString("key", value.trim()).apply()
        }

    /** His own key wins; empty means the built-in read-only one is used. */
    var githubToken: String
        get() = prefs.getString("ghtoken", "")?.takeIf { it.isNotBlank() } ?: DEFAULT_GITHUB_TOKEN
        set(value) {
            prefs.edit().putString("ghtoken", value.trim()).apply()
        }

    /** True when the key in use is the one he typed, not the one that came inside the build. */
    val githubTokenIsHis: Boolean
        get() = (prefs.getString("ghtoken", "") ?: "").isNotBlank()

    var modelId: String
        get() = prefs.getString("model", DEFAULT_MODEL)?.ifBlank { DEFAULT_MODEL } ?: DEFAULT_MODEL
        set(value) {
            prefs.edit().putString("model", value.ifBlank { DEFAULT_MODEL }).apply()
        }

    /** "gemini" for the online brain, "local" for the model on the phone. */
    var engine: String
        get() = prefs.getString("engine", "gemini") ?: "gemini"
        set(value) {
            prefs.edit().putString("engine", if (value == "local") "local" else "gemini").apply()
        }

    /** Optional link to a newer copy of the programming reference. */
    var referenceUrl: String
        get() = prefs.getString("refUrl", ReferenceStore.DEFAULT_URL) ?: ReferenceStore.DEFAULT_URL
        set(value) {
            prefs.edit().putString("refUrl", value.trim()).apply()
        }

    var filterEnabled: Boolean
        get() = prefs.getBoolean("filter", true)
        set(value) {
            prefs.edit().putBoolean("filter", value).apply()
        }

    fun forbidden(): List<String> {
        val raw = prefs.getString("forbidden", null)
        if (raw == null) {
            setForbidden(DEFAULT_FORBIDDEN)
            return DEFAULT_FORBIDDEN
        }
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (e: Exception) {
            DEFAULT_FORBIDDEN
        }
    }

    fun setForbidden(items: List<String>) {
        val arr = JSONArray()
        for (i in items.map { it.trim() }.filter { it.isNotEmpty() }) arr.put(i)
        prefs.edit().putString("forbidden", arr.toString()).apply()
    }

    /** The instruction text sent to the model: his name, his personality, his forbidden list. */
    fun systemPrompt(): String {
        val sb = StringBuilder()
        sb.append("اسمك ").append(modelName).append(".\n")
        sb.append(persona.trim()).append("\n")
        if (filterEnabled) {
            val items = forbidden()
            if (items.isNotEmpty()) {
                sb.append("\nالأوامر الممنوعة عند صاحبك — لو طلب أي حاجة منها ارفض في سطر واحد وقوله إنها ممنوعة عندك، وما تنفذهاش:\n")
                for (i in items) sb.append("- ").append(i).append("\n")
            }
        }
        return sb.toString().trim()
    }
}
