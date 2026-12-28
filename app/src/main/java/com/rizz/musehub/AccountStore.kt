package com.rizz.musehub

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Account(val id: String, val name: String)

class AccountStore(context: Context) {

    private val prefs = context.getSharedPreferences("hub", Context.MODE_PRIVATE)

    fun load(): MutableList<Account> {
        val arr = JSONArray(prefs.getString("accounts", "[]") ?: "[]")
        return MutableList(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Account(o.getString("id"), o.getString("name"))
        }
    }

    fun save(list: List<Account>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name)) }
        prefs.edit().putString("accounts", arr.toString()).apply()
    }

   var busySel: String
    get() = prefs.getString("busySel", "") ?: ""
    set(value) { prefs.edit().putString("busySel", value).apply() }

    var baseUrl: String
        get() = prefs.getString("url", DEFAULT_URL) ?: DEFAULT_URL
        set(value) { prefs.edit().putString("url", value).apply() }

    companion object {
        const val DEFAULT_URL = "https://muse.example.com" // ganti lewat menu setting
    }
}
