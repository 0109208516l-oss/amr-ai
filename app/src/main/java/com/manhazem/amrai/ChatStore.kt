package com.manhazem.amrai

import android.content.Context
import org.json.JSONArray

class ChatStore(context: Context) {
    private val prefs = context.getSharedPreferences("amrai_chat", Context.MODE_PRIVATE)

    fun all(): List<Msg> {
        val raw = prefs.getString("messages", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { Msg.fromJson(arr.getString(it)) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(m: Msg) {
        val list = all().toMutableList()
        list.add(m)
        val arr = JSONArray()
        for (x in list.takeLast(200)) arr.put(x.toJson())
        prefs.edit().putString("messages", arr.toString()).apply()
    }

    fun clear() {
        prefs.edit().remove("messages").apply()
    }
}
