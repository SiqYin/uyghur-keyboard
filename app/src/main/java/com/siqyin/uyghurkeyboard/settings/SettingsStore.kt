package com.siqyin.uyghurkeyboard.settings

import android.content.Context

class SettingsStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("uyghur_keyboard", Context.MODE_PRIVATE)

    var theme: String
        get() = prefs.getString("theme", "light") ?: "light"
        set(value) {
            prefs.edit().putString("theme", value).apply()
        }

    /** Appearance mode: "system" (follow system, default), "light" or "dark". */
    var themeMode: String
        get() = prefs.getString("theme_mode", "system") ?: "system"
        set(value) {
            prefs.edit().putString("theme_mode", value).apply()
        }

    var defaultLayout: String
        get() = prefs.getString("default_layout", "uey") ?: "uey"
        set(value) {
            prefs.edit().putString("default_layout", value).apply()
        }

    var fastUyghur: Boolean
        get() = prefs.getBoolean("fast_uyghur", true)
        set(value) {
            prefs.edit().putBoolean("fast_uyghur", value).apply()
        }

    var autoSpace: Boolean
        get() = prefs.getBoolean("auto_space", true)
        set(value) {
            prefs.edit().putBoolean("auto_space", value).apply()
        }

    var autoCapitalize: Boolean
        get() = prefs.getBoolean("auto_capitalize", true)
        set(value) {
            prefs.edit().putBoolean("auto_capitalize", value).apply()
        }

    var autoCorrect: Boolean
        get() = prefs.getBoolean("auto_correct", true)
        set(value) {
            prefs.edit().putBoolean("auto_correct", value).apply()
        }

    var rememberWords: Boolean
        get() = prefs.getBoolean("remember_words", true)
        set(value) {
            prefs.edit().putBoolean("remember_words", value).apply()
        }

    var vibrate: Boolean
        get() = prefs.getBoolean("vibrate", true)
        set(value) {
            prefs.edit().putBoolean("vibrate", value).apply()
        }

    var sound: Boolean
        get() = prefs.getBoolean("sound", false)
        set(value) {
            prefs.edit().putBoolean("sound", value).apply()
        }

    var showNumberRow: Boolean
        get() = prefs.getBoolean("number_row", false)
        set(value) {
            prefs.edit().putBoolean("number_row", value).apply()
        }

    var font: String
        get() = prefs.getString("font", "system") ?: "system"
        set(value) {
            prefs.edit().putString("font", value).apply()
        }

    /** Clear the learned user dictionary (shared prefs "user_dict"). */
    fun clearUserDict() {
        appContext.getSharedPreferences("user_dict", Context.MODE_PRIVATE).edit().clear().apply()
    }
}