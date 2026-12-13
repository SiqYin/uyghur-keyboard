package com.siqyin.uyghurkeyboard.ui

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate

/**
 * Resolves the light/dark appearance from the user's theme mode.
 *
 *  - "system" follows the device night setting (default);
 *  - "light" / "dark" force it.
 *
 * Both the settings app and the keyboard use [isDark]/[palette] so the keyboard
 * always follows the app's appearance.
 */
object AppTheme {
    const val MODE_SYSTEM = "system"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"

    fun isDark(context: Context, mode: String): Boolean = when (mode) {
        MODE_DARK -> true
        MODE_LIGHT -> false
        else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    fun palette(context: Context, mode: String): Palette =
        if (isDark(context, mode)) Palette.dark() else Palette.light()

    fun nightMode(mode: String): Int = when (mode) {
        MODE_DARK -> AppCompatDelegate.MODE_NIGHT_YES
        MODE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

    /** Apply the mode to the app (SettingsActivity). The keyboard resolves itself via [palette]. */
    fun apply(mode: String) {
        AppCompatDelegate.setDefaultNightMode(nightMode(mode))
    }
}