package com.example.simsignalwidget

import android.content.Context

object Prefs {
    private const val NAME = "settings"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
    fun setEnabled(c: Context, v: Boolean) =
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, v).apply()
}

object WifiPrefs {
    private const val NAME = "settings"
    private const val KEY = "wifi_prefixes"

    /** 例: ["uro", "9c"]（端末内にのみ保存。コードには書かない） */
    fun get(c: Context): List<String> =
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
            .split("\n").map { it.trim() }.filter { it.isNotEmpty() }.take(2)

    fun set(c: Context, list: List<String>) =
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY, list.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")).apply()
}
