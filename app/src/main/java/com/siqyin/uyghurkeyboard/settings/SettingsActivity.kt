package com.siqyin.uyghurkeyboard.settings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.Switch
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.siqyin.uyghurkeyboard.R
import com.siqyin.uyghurkeyboard.ui.AppTheme
import com.siqyin.uyghurkeyboard.ui.Fonts

class SettingsActivity : AppCompatActivity() {

    private lateinit var store: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SettingsStore(this)
        AppTheme.apply(store.themeMode)
        setContentView(R.layout.activity_settings)

        // Uyghur (rtl) mirrors the settings UI; the keyboard view is self-drawn and is
        // intentionally NOT mirrored, so this only affects the settings screen.
        @Suppress("DEPRECATION")
        val langCode = resources.configuration.locale?.language ?: "en"
        if (langCode == "ug") {
            window.decorView.layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
        }

        val themeSpinner = findViewById<Spinner>(R.id.spTheme)
        val layouts = listOf(
            getString(R.string.settings_theme_system),
            getString(R.string.settings_theme_light),
            getString(R.string.settings_theme_dark),
        )
        val themeValues = listOf("system", "light", "dark")
        themeSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, layouts)
        themeSpinner.setSelection(themeValues.indexOf(store.themeMode).coerceAtLeast(0))
        themeSpinner.onItemSelectedListener = SimpleItemSelected { position ->
            val mode = themeValues.getOrElse(position) { "system" }
            if (mode != store.themeMode) {
                store.themeMode = mode
                AppTheme.apply(mode)
            }
        }

        val fontSpinner = findViewById<Spinner>(R.id.spFont)
        fontSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            Fonts.ALL.map { it.label },
        )
        fontSpinner.setSelection(Fonts.ALL.indexOfFirst { it.id == store.font }.coerceAtLeast(0))
        fontSpinner.onItemSelectedListener = SimpleItemSelected { position ->
            store.font = Fonts.ALL.getOrElse(position) { Fonts.ALL[0] }.id
        }

        val layoutSpinner = findViewById<Spinner>(R.id.spLayout)
        val layoutNames = listOf(
            getString(R.string.settings_layout_uey),
            getString(R.string.settings_layout_uly),
        )
        val layoutValues = listOf("uey", "uly")
        layoutSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, layoutNames)
        layoutSpinner.setSelection(layoutValues.indexOf(store.defaultLayout).coerceAtLeast(0))
        layoutSpinner.onItemSelectedListener = SimpleItemSelected { position ->
            store.defaultLayout = layoutValues.getOrElse(position) { "uey" }
        }

        val fast = findViewById<Switch>(R.id.swFastUyghur)
        fast.isChecked = store.fastUyghur
        fast.setOnCheckedChangeListener { _, checked -> store.fastUyghur = checked }

        val vibrate = findViewById<Switch>(R.id.swVibrate)
        vibrate.isChecked = store.vibrate
        vibrate.setOnCheckedChangeListener { _, checked -> store.vibrate = checked }

        val autoSpace = findViewById<Switch>(R.id.swAutoSpace)
        autoSpace.isChecked = store.autoSpace
        autoSpace.setOnCheckedChangeListener { _, checked -> store.autoSpace = checked }

        val autoCap = findViewById<Switch>(R.id.swAutoCapitalize)
        autoCap.isChecked = store.autoCapitalize
        autoCap.setOnCheckedChangeListener { _, checked -> store.autoCapitalize = checked }

        val autoCorrect = findViewById<Switch>(R.id.swAutoCorrect)
        autoCorrect.isChecked = store.autoCorrect
        autoCorrect.setOnCheckedChangeListener { _, checked -> store.autoCorrect = checked }

        val sound = findViewById<Switch>(R.id.swSound)
        sound.isChecked = store.sound
        sound.setOnCheckedChangeListener { _, checked -> store.sound = checked }

        val numberRow = findViewById<Switch>(R.id.swNumberRow)
        numberRow.isChecked = store.showNumberRow
        numberRow.setOnCheckedChangeListener { _, checked -> store.showNumberRow = checked }

        val remember = findViewById<Switch>(R.id.swRememberWords)
        remember.isChecked = store.rememberWords
        remember.setOnCheckedChangeListener { _, checked -> store.rememberWords = checked }

        findViewById<Button>(R.id.btnClearUserDict).setOnClickListener {
            store.clearUserDict()
            Toast.makeText(this, R.string.settings_clear_done, Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnEnableIme).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
    }
}

private class SimpleItemSelected(
    private val onSelected: (Int) -> Unit,
) : android.widget.AdapterView.OnItemSelectedListener {
    override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
        onSelected(position)
    }

    override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
}