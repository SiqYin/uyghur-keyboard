package com.siqyin.uyghurkeyboard.settings

import android.content.Context

class SettingsStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("uyghur_keyboard", Context.MODE_PRIVATE)

    /** Appearance mode: "system" (default Material You), "light", "dark", "eyecare". */
    var themeMode: String
        get() = prefs.getString("theme_mode", "system") ?: "system"
        set(value) { prefs.edit().putString("theme_mode", value).apply() }

    /** Android 12+ wallpaper-based Material You dynamic color palette toggle. */
    var useDynamicColor: Boolean
        get() = prefs.getBoolean("use_dynamic_color", true)
        set(value) { prefs.edit().putBoolean("use_dynamic_color", value).apply() }

    /** "uey" (Traditional Uyghur, default) or "uly" (Latin Uyghur). */
    var defaultLayout: String
        get() = prefs.getString("default_layout", "uey") ?: "uey"
        set(value) { prefs.edit().putString("default_layout", value).apply() }

    /** 0..4: Compact (0.85), Short (0.92), Standard (1.00, default), Tall (1.08), Extra Tall (1.15). */
    var keyboardHeightIndex: Int
        get() = prefs.getInt("keyboard_height_index", 2).coerceIn(0, 4)
        set(value) { prefs.edit().putInt("keyboard_height_index", value.coerceIn(0, 4)).apply() }

    fun keyboardHeightScale(): Float = HEIGHT_SCALES[keyboardHeightIndex]

    var font: String
        get() = prefs.getString("font", "system") ?: "system"
        set(value) { prefs.edit().putString("font", value).apply() }

    var showNumberRow: Boolean
        get() = prefs.getBoolean("number_row", false)
        set(value) { prefs.edit().putBoolean("number_row", value).apply() }

    var keyPopupPreview: Boolean
        get() = prefs.getBoolean("key_popup_preview", true)
        set(value) { prefs.edit().putBoolean("key_popup_preview", value).apply() }

    var fastUyghur: Boolean
        get() = prefs.getBoolean("fast_uyghur", true)
        set(value) { prefs.edit().putBoolean("fast_uyghur", value).apply() }

    var autoSpace: Boolean
        get() = prefs.getBoolean("auto_space", true)
        set(value) { prefs.edit().putBoolean("auto_space", value).apply() }

    var smartSpaceFix: Boolean
        get() = prefs.getBoolean("smart_space_fix", true)
        set(value) { prefs.edit().putBoolean("smart_space_fix", value).apply() }

    var doubleSpacePeriod: Boolean
        get() = prefs.getBoolean("double_space_period", true)
        set(value) { prefs.edit().putBoolean("double_space_period", value).apply() }

    var autoCapitalize: Boolean
        get() = prefs.getBoolean("auto_capitalize", true)
        set(value) { prefs.edit().putBoolean("auto_capitalize", value).apply() }

    var autoCorrect: Boolean
        get() = prefs.getBoolean("auto_correct", true)
        set(value) { prefs.edit().putBoolean("auto_correct", value).apply() }

    var nextWordPrediction: Boolean
        get() = prefs.getBoolean("next_word_prediction", true)
        set(value) { prefs.edit().putBoolean("next_word_prediction", value).apply() }

    var suffixSuggestion: Boolean
        get() = prefs.getBoolean("suffix_suggestion", true)
        set(value) { prefs.edit().putBoolean("suffix_suggestion", value).apply() }

    var rememberWords: Boolean
        get() = prefs.getBoolean("remember_words", true)
        set(value) { prefs.edit().putBoolean("remember_words", value).apply() }

    var vibrate: Boolean
        get() = prefs.getBoolean("vibrate", true)
        set(value) { prefs.edit().putBoolean("vibrate", value).apply() }

    var sound: Boolean
        get() = prefs.getBoolean("sound", false)
        set(value) { prefs.edit().putBoolean("sound", value).apply() }

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean("auto_check_updates", true)
        set(value) { prefs.edit().putBoolean("auto_check_updates", value).apply() }

    var updateNotifiedFor: String
        get() = prefs.getString("update_notified_for", "") ?: ""
        set(value) { prefs.edit().putString("update_notified_for", value).apply() }

    var updateDismissedFor: String
        get() = prefs.getString("update_dismissed_for", "") ?: ""
        set(value) { prefs.edit().putString("update_dismissed_for", value).apply() }

    var notificationPermissionPrompted: Boolean
        get() = prefs.getBoolean("notification_permission_prompted", false)
        set(value) { prefs.edit().putBoolean("notification_permission_prompted", value).apply() }

    /** Reset all keyboard settings to factory defaults (keeps user_dict intact). */
    fun resetToDefaults() {
        prefs.edit()
            .putString("theme_mode", "system")
            .putBoolean("use_dynamic_color", true)
            .putString("default_layout", "uey")
            .putInt("keyboard_height_index", 2)
            .putString("font", "system")
            .putBoolean("number_row", false)
            .putBoolean("key_popup_preview", true)
            .putBoolean("fast_uyghur", true)
            .putBoolean("auto_space", true)
            .putBoolean("smart_space_fix", true)
            .putBoolean("double_space_period", true)
            .putBoolean("auto_capitalize", true)
            .putBoolean("auto_correct", true)
            .putBoolean("next_word_prediction", true)
            .putBoolean("suffix_suggestion", true)
            .putBoolean("remember_words", true)
            .putBoolean("vibrate", true)
            .putBoolean("sound", false)
            .putBoolean("auto_check_updates", true)
            .putString("update_dismissed_for", "")
            .apply()
    }

    /** Clear the learned user dictionary (shared prefs "user_dict"). */
    fun clearUserDict() {
        appContext.getSharedPreferences("user_dict", Context.MODE_PRIVATE).edit().clear().apply()
    }

    companion object {
        val THEME_MODES = listOf("system", "light", "dark", "eyecare")
        val HEIGHT_SCALES = floatArrayOf(0.85f, 0.92f, 1.00f, 1.08f, 1.15f)
    }
}
