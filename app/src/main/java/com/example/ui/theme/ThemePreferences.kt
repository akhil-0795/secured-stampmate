package com.example.ui.theme

import android.content.Context

private const val THEME_PREFS_NAME = "stampmate_theme_prefs"
private const val KEY_DARK_THEME = "dark_theme_enabled"

object ThemePreferences {
    fun isDarkTheme(context: Context): Boolean =
        context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DARK_THEME, true)

    fun setDarkTheme(context: Context, darkTheme: Boolean) {
        context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DARK_THEME, darkTheme)
            .apply()
    }
}
