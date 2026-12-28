package com.siqyin.uyghurkeyboard.ui

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate

/**
 * Resolves light/dark/eyecare/system-dynamic appearance from user preference.
 * Matches Anar Dictionary's Pomegranate Crimson Material You palette when dynamic
 * colors are disabled or on Android 11 and below.
 */
object AppTheme {
    const val MODE_SYSTEM = "system"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"
    const val MODE_EYECARE = "eyecare"

    fun isDark(context: Context, mode: String): Boolean = when (mode) {
        MODE_DARK -> true
        MODE_LIGHT, MODE_EYECARE -> false
        else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    fun palette(context: Context, mode: String, useDynamicColor: Boolean = true): Palette = when (mode) {
        MODE_EYECARE -> Palette.eyecare()
        MODE_DARK -> if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Palette.dynamic(context, dark = true)
        } else {
            Palette.dark()
        }
        MODE_LIGHT -> if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Palette.dynamic(context, dark = false)
        } else {
            Palette.light()
        }
        else -> {
            val dark = isDark(context, MODE_SYSTEM)
            if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Palette.dynamic(context, dark)
            } else if (dark) {
                Palette.dark()
            } else {
                Palette.light()
            }
        }
    }

    fun nightMode(mode: String): Int = when (mode) {
        MODE_DARK -> AppCompatDelegate.MODE_NIGHT_YES
        MODE_LIGHT, MODE_EYECARE -> AppCompatDelegate.MODE_NIGHT_NO
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

    fun apply(mode: String) {
        AppCompatDelegate.setDefaultNightMode(nightMode(mode))
    }
}
