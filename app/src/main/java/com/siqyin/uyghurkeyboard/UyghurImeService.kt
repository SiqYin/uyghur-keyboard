package com.siqyin.uyghurkeyboard

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.view.inputmethod.EditorInfo
import com.siqyin.uyghurkeyboard.keyboard.KeyDef
import com.siqyin.uyghurkeyboard.keyboard.KeyboardLayouts
import com.siqyin.uyghurkeyboard.keyboard.KeyboardView
import com.siqyin.uyghurkeyboard.settings.SettingsStore
import com.siqyin.uyghurkeyboard.ui.Fonts
import com.siqyin.uyghurkeyboard.ui.Palette

class UyghurImeService : InputMethodService(), KeyboardView.Listener {

    private enum class Mode { UEY, ULY }

    private enum class Page { LETTERS, SYMBOLS, NUMBERS }

    private lateinit var store: SettingsStore
    private var keyboard: KeyboardView? = null
    private var mode = Mode.UEY
    private var page = Page.LETTERS
    private var shifted = false

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(this)
    }

    override fun onCreateInputView(): View {
        val view = KeyboardView(this)
        view.listener = this
        view.palette = Palette.of(store.theme)
        view.fastUyghur = store.fastUyghur
        view.typeface = Fonts.load(this, store.font)
        mode = if (store.defaultLayout == "uly") Mode.ULY else Mode.UEY
        page = Page.LETTERS
        keyboard = view
        refresh(view)
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        shifted = false
        val view = keyboard ?: return
        view.palette = Palette.of(store.theme)
        view.fastUyghur = store.fastUyghur
        view.typeface = Fonts.load(this, store.font)
        refresh(view)
    }

    private fun refresh(target: KeyboardView? = keyboard) {
        val view = target ?: return
        view.shifted = shifted
        view.rows = when (page) {
            Page.SYMBOLS -> KeyboardLayouts.SYMBOLS
            Page.NUMBERS -> KeyboardLayouts.NUMBERS
            Page.LETTERS -> if (mode == Mode.UEY) KeyboardLayouts.UEY else KeyboardLayouts.ULY
        }
    }

    override fun onKey(key: KeyDef) {
        when (key.code) {
            KeyDef.CODE_DELETE -> delete()
            KeyDef.CODE_ENTER -> enter()
            KeyDef.CODE_SPACE -> commit(" ")
            KeyDef.CODE_SHIFT -> {
                shifted = !shifted
                refresh()
            }
            KeyDef.CODE_SYMBOLS -> {
                page = Page.SYMBOLS
                refresh()
            }
            KeyDef.CODE_NUMBERS -> {
                page = Page.NUMBERS
                refresh()
            }
            KeyDef.CODE_SYMBOL_COMMA -> {
                page = Page.SYMBOLS
                refresh()
            }
            KeyDef.CODE_ABC -> {
                page = Page.LETTERS
                refresh()
            }
            KeyDef.CODE_LANG -> {
                mode = if (mode == Mode.UEY) Mode.ULY else Mode.UEY
                page = Page.LETTERS
                shifted = false
                refresh()
            }
            else -> {
                if (key.isText) commit(textFor(key))
            }
        }
        feedback()
    }

    private fun textFor(key: KeyDef): String {
        if (mode == Mode.ULY && shifted && key.label.length == 1 && key.label[0] in 'a'..'z') {
            return key.label.uppercase()
        }
        if (mode == Mode.UEY && store.fastUyghur && key.fastOutput != null) {
            return key.fastOutput
        }
        return key.output
    }

    private fun commit(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    private fun delete() {
        val connection = currentInputConnection ?: return
        if (connection.getSelectedText(0).isNullOrEmpty()) {
            connection.deleteSurroundingText(1, 0)
        } else {
            connection.commitText("", 1)
        }
    }

    private fun enter() {
        val connection = currentInputConnection ?: return
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
        if (action != null && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            connection.performEditorAction(action)
        } else {
            connection.commitText("\n", 1)
        }
    }

    @Suppress("DEPRECATION")
    private fun feedback() {
        if (store.vibrate) {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    vibrator.vibrate(18)
                }
            }
        }
        if (store.sound) {
            val audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audio?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
        }
    }
}