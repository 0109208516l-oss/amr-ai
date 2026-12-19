package com.manhazem.amrai

import org.json.JSONObject

data class Msg(
    val text: String,
    val fromUser: Boolean,
    val blocked: Boolean = false,
    val output: Boolean = false
) {
    fun toJson(): String = JSONObject()
        .put("t", text)
        .put("u", fromUser)
        .put("b", blocked)
        .put("o", output)
        .toString()

    companion object {
        fun fromJson(s: String): Msg {
            val o = JSONObject(s)
            return Msg(o.optString("t"), o.optBoolean("u"), o.optBoolean("b"), o.optBoolean("o"))
        }
    }
}
