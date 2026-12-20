package com.manhazem.amrai

import org.json.JSONArray
import org.json.JSONObject

/** A place the answer came from, shown under it as a link he can tap. */
data class Link(val label: String, val url: String)

data class Msg(
    val text: String,
    val fromUser: Boolean,
    val blocked: Boolean = false,
    val output: Boolean = false,
    val links: List<Link> = emptyList(),
    /** The local model could not run; the chat offers to delete it and go back to Gemini. */
    val localBroken: Boolean = false
) {
    fun toJson(): String {
        val arr = JSONArray()
        for (l in links) arr.put(JSONArray().put(l.label).put(l.url))
        return JSONObject()
            .put("t", text)
            .put("u", fromUser)
            .put("b", blocked)
            .put("o", output)
            .put("k", arr)
            .put("lb", localBroken)
            .toString()
    }

    companion object {
        fun fromJson(s: String): Msg {
            val o = JSONObject(s)
            val links = ArrayList<Link>()
            val arr = o.optJSONArray("k")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val pair = arr.optJSONArray(i) ?: continue
                    val label = pair.optString(0)
                    val url = pair.optString(1)
                    if (url.isNotBlank()) links.add(Link(label, url))
                }
            }
            return Msg(
                o.optString("t"),
                o.optBoolean("u"),
                o.optBoolean("b"),
                o.optBoolean("o"),
                links,
                o.optBoolean("lb")
            )
        }
    }
}
