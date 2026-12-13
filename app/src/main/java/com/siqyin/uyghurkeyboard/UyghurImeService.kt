package com.siqyin.uyghurkeyboard

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.siqyin.uyghurkeyboard.engine.Candidate
import com.siqyin.uyghurkeyboard.engine.InputLogic
import com.siqyin.uyghurkeyboard.engine.KenLmScorer
import com.siqyin.uyghurkeyboard.engine.UyghurDictionary
import com.siqyin.uyghurkeyboard.keyboard.KeyDef
import com.siqyin.uyghurkeyboard.keyboard.KeyboardLayouts
import com.siqyin.uyghurkeyboard.keyboard.KeyboardView
import com.siqyin.uyghurkeyboard.settings.SettingsStore
import com.siqyin.uyghurkeyboard.ui.AppTheme

import com.siqyin.uyghurkeyboard.ui.Fonts
import com.siqyin.uyghurkeyboard.ui.Palette

class UyghurImeService : InputMethodService(), KeyboardView.Listener, InputLogic.Host {

    private enum class Lang { UEY, ULY, EN, FR }

    private enum class Page { LETTERS, SYMBOLS, NUMBERS }

    private lateinit var store: SettingsStore
    private lateinit var dictionary: UyghurDictionary
    private lateinit var logic: InputLogic

    private var keyboard: KeyboardView? = null
    private var candidateBar: LinearLayout? = null
    private var candidateScroll: HorizontalScrollView? = null
    private var rootView: LinearLayout? = null

    private var lastShiftTime = 0L
    private var capsLock = false

    private var lang = Lang.UEY
    private var page = Page.LETTERS

    private val punctuation = setOf("،", "؛", "؟", "۔", ",", ".", "!", "?", ";", ":", "…", "\"", "'")
    private val sentenceEnd = setOf("۔", "؟", "!", "?", ".")

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(this)
        dictionary = UyghurDictionary(this)
        logic = InputLogic(dictionary, this)
        logic.autoSpace = store.autoSpace
        logic.autoCapitalize = store.autoCapitalize
        logic.autoCorrect = store.autoCorrect
        logic.rememberWords = store.rememberWords
        KenLmScorer.loadAsync(this)
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AppTheme.palette(this@UyghurImeService, store.themeMode).background)
        }
        rootView = root


        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            visibility = View.GONE
        }
        candidateBar = bar
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(bar)
        }
        candidateScroll = scroll
        root.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )

        val view = KeyboardView(this)
        view.listener = this
        view.palette = AppTheme.palette(this, store.themeMode)
        view.fastUyghur = store.fastUyghur
        view.typeface = Fonts.load(this, store.font)
        keyboard = view
        root.addView(
            view,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )

        lang = when (store.defaultLayout) {
            "uly" -> Lang.ULY
            "en" -> Lang.EN
            "fr" -> Lang.FR
            else -> Lang.UEY
        }
        page = Page.LETTERS
        applyLanguage(view)
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        logic.reset()
        logic.autoSpace = store.autoSpace
        logic.autoCapitalize = store.autoCapitalize
        logic.autoCorrect = store.autoCorrect
        logic.rememberWords = store.rememberWords
        val view = keyboard ?: return
        val pal = AppTheme.palette(this, store.themeMode)
        view.palette = pal
        view.invalidate()
        rootView?.setBackgroundColor(pal.background)
        view.fastUyghur = store.fastUyghur
        view.typeface = Fonts.load(this, store.font)
        page = Page.LETTERS
        applyLanguage(view)
    }

    private fun applyLanguage(view: KeyboardView) {
        when (lang) {
            Lang.UEY -> {
                logic.script = InputLogic.Script.UEY
                view.rows = KeyboardLayouts.UEY
            }
            Lang.ULY -> {
                logic.script = InputLogic.Script.ULY
                view.rows = KeyboardLayouts.ULY
            }
            Lang.EN -> {
                logic.script = InputLogic.Script.WESTERN
                view.rows = KeyboardLayouts.EN
            }
            Lang.FR -> {
                logic.script = InputLogic.Script.WESTERN
                view.rows = KeyboardLayouts.FR
            }
        }
        view.fastUyghur = store.fastUyghur
        logic.setShift(false)
    }

    private fun refresh() {
        val view = keyboard ?: return
        view.shifted = logic.isShifted()
        view.rows = when (page) {
            Page.SYMBOLS -> KeyboardLayouts.SYMBOLS
            Page.NUMBERS -> KeyboardLayouts.NUMBERS
            Page.LETTERS -> when (lang) {
                Lang.UEY -> KeyboardLayouts.UEY
                Lang.ULY -> KeyboardLayouts.ULY
                Lang.EN -> KeyboardLayouts.EN
                Lang.FR -> KeyboardLayouts.FR
            }
        }
    }

    override fun onKey(key: KeyDef) {
        when (key.code) {
            KeyDef.CODE_DELETE -> logic.backspace()
            KeyDef.CODE_SPACE -> logic.space()
            KeyDef.CODE_ENTER -> onEnter()
            KeyDef.CODE_SHIFT -> {
                val now = System.currentTimeMillis()
                if (now - lastShiftTime in 1..350) {
                    capsLock = !capsLock
                    logic.setShift(capsLock)
                } else if (capsLock) {
                    capsLock = false
                    logic.setShift(false)
                } else {
                    logic.setShift(!logic.isShifted())
                }
                lastShiftTime = now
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
            KeyDef.CODE_ZWNJ -> logic.commitRaw("\u200c")
            KeyDef.CODE_LANG -> cycleLanguage()
            else -> if (key.isText) handleText(textFor(key))
        }
        feedback()
    }

    private fun handleText(raw: String) {
        if (page != Page.LETTERS) {
            if (raw in punctuation) {
                logic.punctuation(raw, raw in sentenceEnd)
            } else {
                logic.commitRaw(raw)
            }
            return
        }
        logic.typeLetter(raw)
    }

    private fun textFor(key: KeyDef): String {
        if (lang == Lang.UEY && store.fastUyghur && key.fastOutput != null) {
            return key.fastOutput
        }
        return key.output
    }

    private fun cycleLanguage() {
        lang = when (lang) {
            Lang.UEY -> Lang.ULY
            Lang.ULY -> Lang.EN
            Lang.EN -> Lang.FR
            Lang.FR -> Lang.UEY
        }
        page = Page.LETTERS
        keyboard?.let { applyLanguage(it) }
        logic.reset()
    }

    private fun onEnter() {
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
        logic.enter()
        val connection = currentInputConnection ?: return
        if (action != null && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            connection.performEditorAction(action)
        } else {
            connection.commitText("\n", 1)
        }
    }

    override fun inputConnection(): InputConnection? = currentInputConnection

    override fun onCandidatesChanged(items: List<Candidate>) {
        val bar = candidateBar ?: return
        bar.removeAllViews()
        candidateScroll?.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        val color = AppTheme.palette(this, store.themeMode).text
        for (item in items) {
            val view = TextView(this)
            view.text = item.display
            view.textSize = 18f
            view.setTextColor(color)
            view.setPadding(dp(12), dp(6), dp(12), dp(6))
            view.setOnClickListener { logic.commitCandidate(item) }
            bar.addView(view)
        }
    }

    override fun onShiftChanged(shifted: Boolean) {
        keyboard?.shifted = shifted
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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