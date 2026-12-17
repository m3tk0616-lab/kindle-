package com.example.simsignalwidget

import android.content.Context

object Prefs {
    private const val NAME = "settings"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
    fun setEnabled(c: Context, v: Boolean) =
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, v).apply()
}
