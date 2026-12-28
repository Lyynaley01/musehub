package com.rizz.musehub

import android.content.Context

object WatchStore {
    private const val PREFS = "watch"
    private const val KEY = "items"

    fun key(accountId: String, url: String): String =
        accountId + "|" + url.substringBefore('#')

    fun all(ctx: Context): Set<String> =
        HashSet(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet()) ?: emptySet())

    fun has(ctx: Context, key: String): Boolean = key in all(ctx)

    fun add(ctx: Context, key: String) = write(ctx, all(ctx) + key)

    fun remove(ctx: Context, key: String) = write(ctx, all(ctx) - key)

    private fun write(ctx: Context, set: Set<String>) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY, set).apply()
    }
}
