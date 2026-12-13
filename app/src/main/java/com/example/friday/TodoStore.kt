package com.example.friday

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import androidx.core.content.edit

object TodoStore {
    private fun prefs(c: Context) = c.getSharedPreferences("todo", Context.MODE_PRIVATE)

    fun load(c: Context): List<TodoItem> {
        val raw = prefs(c).getString("items", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            List(a.length()) { i -> a.getJSONObject(i).let { TodoItem(it.getString("t"), it.optBoolean("d")) } }
        } catch (e: Exception) { emptyList() }
    }

    fun save(c: Context, items: List<TodoItem>) {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("t", it.text).put("d", it.done)) }
        prefs(c).edit { putString("items", a.toString()) }
    }
}