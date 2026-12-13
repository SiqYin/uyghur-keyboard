package com.siqyin.uyghurkeyboard

import android.content.ClipboardManager
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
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

    private enum class Panel { CANDIDATES, CLIPBOARD, EDIT }

    private lateinit var store: SettingsStore
    private lateinit var dictionary: UyghurDictionary
    private lateinit var logic: InputLogic

    private var keyboard: KeyboardView? = null
    private var candidateBar: LinearLayout? = null
    private var candidateScroll: HorizontalScrollView? = null
    private var rootView: LinearLayout? = null

    private var lastShiftTime = 0L
    private var capsLock = false

    private var clipboardManager: ClipboardManager? = null
    private val clipHistory = ArrayDeque<String>()
    private var lastCandidates: List<Candidate> = emptyList()
    private var panel = Panel.CANDIDATES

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
        setupClipboard()
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AppTheme.palette(this@UyghurImeService, store.themeMode).background)
        }
        rootView = root

        val toolRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(2), dp(8), dp(2))
        }
        toolRow.addView(toolButton("\uD83D\uDCCB") { togglePanel(Panel.CLIPBOARD) })
        toolRow.addView(toolButton("\u270F") { togglePanel(Panel.EDIT) })
        root.addView(
            toolRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )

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
        panel = Panel.CANDIDATES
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
        lastCandidates = items
        if (panel == Panel.CANDIDATES) renderCandidates()
    }

    private fun renderCandidates() {
        val bar = candidateBar ?: return
        bar.removeAllViews()
        candidateScroll?.visibility = if (lastCandidates.isEmpty()) View.GONE else View.VISIBLE
        val color = AppTheme.palette(this, store.themeMode).text
        for (item in lastCandidates) {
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

    @Suppress("DEPRECATION")
    private fun setupClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboardManager = cm
        loadClipHistory()
        cm.addPrimaryClipChangedListener {
            val clip = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0).coerceToText(this).toString()
                if (text.isNotBlank()) addClip(text)
            }
        }
    }

    private fun loadClipHistory() {
        val raw = getSharedPreferences("clip", Context.MODE_PRIVATE).getString("history", "") ?: ""
        clipHistory.clear()
        if (raw.isNotEmpty()) {
            for (part in raw.split("\u0001")) if (part.isNotBlank()) clipHistory.addLast(part)
        }
    }

    private fun addClip(text: String) {
        clipHistory.remove(text)
        clipHistory.addFirst(text)
        while (clipHistory.size > 20) clipHistory.removeLast()
        getSharedPreferences("clip", Context.MODE_PRIVATE).edit()
            .putString("history", clipHistory.joinToString("\u0001")).apply()
    }

    private fun togglePanel(target: Panel) {
        panel = if (panel == target) Panel.CANDIDATES else target
        renderPanel()
    }

    private fun renderPanel() {
        val bar = candidateBar ?: return
        val color = AppTheme.palette(this, store.themeMode).text
        bar.removeAllViews()
        when (panel) {
            Panel.CANDIDATES -> renderCandidates()
            Panel.CLIPBOARD -> {
                candidateScroll?.visibility = View.VISIBLE
                if (clipHistory.isEmpty()) {
                    bar.addView(labelView("\u2014", color))
                } else {
                    for (clip in clipHistory) {
                        val tv = labelView(clip.replace("\n", " "), color)
                        tv.maxLines = 1
                        tv.setOnClickListener { pasteText(clip) }
                        bar.addView(tv)
                    }
                }
            }
            Panel.EDIT -> {
                candidateScroll?.visibility = View.VISIBLE
                bar.addView(toolButton("\u2190") { sendKey(KeyEvent.KEYCODE_DPAD_LEFT) })
                bar.addView(toolButton("\u2192") { sendKey(KeyEvent.KEYCODE_DPAD_RIGHT) })
                bar.addView(toolButton("Copy") { contextAction(android.R.id.copy) })
                bar.addView(toolButton("Cut") { contextAction(android.R.id.cut) })
                bar.addView(toolButton("Paste") { contextAction(android.R.id.paste) })
                bar.addView(toolButton("All") { contextAction(android.R.id.selectAll) })
            }
        }
    }

    private fun pasteText(text: String) {
        currentInputConnection?.commitText(text, 1)
        panel = Panel.CANDIDATES
        renderPanel()
    }

    private fun contextAction(id: Int) {
        currentInputConnection?.performContextMenuAction(id)
    }

    private fun sendKey(keyCode: Int) {
        val conn = currentInputConnection ?: return
        conn.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        conn.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun labelView(text: String, color: Int): TextView = TextView(this).apply {
        this.text = text
        textSize = 16f
        setTextColor(color)
        setPadding(dp(12), dp(6), dp(12), dp(6))
    }

    private fun toolButton(text: String, onClick: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        setTextColor(AppTheme.palette(this@UyghurImeService, store.themeMode).text)
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setOnClickListener { onClick() }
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