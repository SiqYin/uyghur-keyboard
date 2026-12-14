package com.siqyin.uyghurkeyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.siqyin.uyghurkeyboard.engine.Candidate
import com.siqyin.uyghurkeyboard.engine.InputLogic
import com.siqyin.uyghurkeyboard.engine.KenLmScorer
import com.siqyin.uyghurkeyboard.engine.UyghurDictionary
import com.siqyin.uyghurkeyboard.engine.Transliterator
import com.siqyin.uyghurkeyboard.keyboard.EmojiPanelView
import com.siqyin.uyghurkeyboard.keyboard.KeyDef
import com.siqyin.uyghurkeyboard.keyboard.KeyboardLayouts
import com.siqyin.uyghurkeyboard.keyboard.KeyboardView
import com.siqyin.uyghurkeyboard.settings.SettingsActivity
import com.siqyin.uyghurkeyboard.settings.SettingsStore
import com.siqyin.uyghurkeyboard.ui.AppTheme
import com.siqyin.uyghurkeyboard.ui.Fonts
import com.siqyin.uyghurkeyboard.ui.Palette
import java.util.ArrayDeque

/**
 * Uyghur / Latin / English keyboard IME.
 *
 * Top bar shows a pre-edit + candidate row while composing, or quick chips (script toggle,
 * clipboard, settings) when idle. The function-row globe key switches Uyghur <-> English on
 * tap and opens the system keyboard picker on long-press.
 */
class UyghurImeService : InputMethodService(), KeyboardView.Listener, InputLogic.Host {

    private enum class Screen { UYGHUR, ENGLISH }
    private enum class Page { LETTERS, SYMBOLS, NUMBERS, EMOJI }
    private enum class Panel { CANDIDATES, CLIPBOARD }

    private lateinit var store: SettingsStore
    private lateinit var dictionary: UyghurDictionary
    private lateinit var logic: InputLogic

    private var rootLayout: LinearLayout? = null
    private var topBar: LinearLayout? = null
    private var quickScroll: HorizontalScrollView? = null
    private var scriptChip: TextView? = null
    private var clipChip: TextView? = null
    private var candidateBox: LinearLayout? = null
    private var preeditView: TextView? = null
    private var candidateRow: LinearLayout? = null
    private var dividerView: View? = null
    private var keyboard: KeyboardView? = null
    private var emojiPanel: EmojiPanelView? = null
    private var clipPanel: LinearLayout? = null
    private var clipList: LinearLayout? = null

    private var screen = Screen.UYGHUR
    private var scriptUly = false
    private var page = Page.LETTERS
    private var panel = Panel.CANDIDATES
    private var lastCandidates: List<Candidate> = emptyList()
    private var lastShiftTime = 0L
    private var capsLock = false

    private var clipboardManager: ClipboardManager? = null
    private val clipHistory = ArrayDeque<String>()
    private val contextWords = ArrayDeque<String>()

    private val punctuation = setOf("،", "؛", "؟", "۔", ",", ".", "!", "?", ";", ":", "…", "\"", "'")
    private val sentenceEnd = setOf("۔", "؟", "!", "?", ".")

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(this)
        dictionary = UyghurDictionary(this)
        logic = InputLogic(dictionary, this)
        KenLmScorer.loadAsync(this)
        setupClipboard()
    }

    override fun onCreateInputView(): View {
        val pal = AppTheme.palette(this, store.themeMode)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(pal.background)
        }
        rootLayout = root

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pal.barBackground)
        }
        topBar = top

        val quick = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(3), dp(6), dp(3))
        }
        scriptChip = makeChip(pal) { toggleScript() }
        clipChip = makeChip(pal) { toggleClipboard() }
        val settingsChip = makeChip(pal) {
            startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        settingsChip.text = "\u2699"
        quick.addView(scriptChip, chipLp())
        quick.addView(clipChip, chipLp())
        quick.addView(settingsChip, chipLp())
        quickScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(quick)
        }
        top.addView(quickScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        candidateBox = box
        preeditView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        box.addView(preeditView)
        candidateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val candScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(candidateRow)
        }
        box.addView(candScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        dividerView = View(this).apply { setBackgroundColor(pal.divider) }
        root.addView(dividerView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        keyboard = KeyboardView(this).apply {
            listener = this@UyghurImeService
            palette = pal
            typeface = Fonts.load(this@UyghurImeService, store.font)
            labelOverrides = mapOf(KeyDef.CODE_SPACE to getString(R.string.key_space))
        }
        root.addView(keyboard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        emojiPanel = EmojiPanelView(this).apply {
            visibility = View.GONE
            listener = object : EmojiPanelView.Listener {
                override fun onEmojiSelected(emoji: String) {
                    logic.commitPending()
                    logic.commitRaw(emoji)
                    feedback()
                }
                override fun onReturnToLetters() { page = Page.LETTERS; refreshRows(); feedback() }
                override fun onOpenSymbols() { page = Page.SYMBOLS; refreshRows(); feedback() }
                override fun onSpace() { logic.space(); feedback() }
                override fun onBackspace() { logic.backspace(); feedback() }
                override fun onEnter() { onEnter(); feedback() }
            }
        }
        root.addView(emojiPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        clipPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(pal.background)
        }.also { cp ->
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(4), dp(6), dp(4))
            }
            header.addView(
                TextView(this).apply {
                    text = "\u2190 " + getString(R.string.key_letters)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(pal.accent)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    setOnClickListener { hideClipboard(); feedback() }
                },
            )
            header.addView(
                TextView(this).apply {
                    text = getString(R.string.key_clipboard)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(pal.text)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            cp.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val scroll = android.widget.ScrollView(this).apply { isVerticalScrollBarEnabled = true }
            clipList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(4), dp(6), dp(4)) }
            scroll.addView(clipList, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            cp.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        root.addView(clipPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240)))

        applyThemeAndPrefs()
        refreshRows()
        showQuick()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        logic.reset()
        logic.autoSpace = store.autoSpace
        contextWords.clear()
        logic.autoCorrect = store.autoCorrect
        logic.rememberWords = store.rememberWords
        screen = Screen.UYGHUR
        scriptUly = store.defaultLayout == "uly"
        page = Page.LETTERS
        panel = Panel.CANDIDATES
        capsLock = false
        lastShiftTime = 0L
        logic.setShift(false)
        applyThemeAndPrefs()
        refreshRows()
        showQuick()
        // Auto-capitalise: "press Shift once" as the keyboard appears (Latin scripts only).
        if (store.autoCapitalize && canCapitalize()) logic.setShift(true)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        logic.commitPending()
        super.onFinishInputView(finishingInput)
    }

    private fun canCapitalize(): Boolean = screen == Screen.ENGLISH || (screen == Screen.UYGHUR && scriptUly)

    private fun applyThemeAndPrefs() {
        val pal = AppTheme.palette(this, store.themeMode)
        rootLayout?.setBackgroundColor(pal.background)
        topBar?.setBackgroundColor(pal.barBackground)
        dividerView?.setBackgroundColor(pal.divider)
        preeditView?.setTextColor(pal.accent)
        keyboard?.apply {
            palette = pal
            typeface = Fonts.load(this@UyghurImeService, store.font)
            labelOverrides = mapOf(KeyDef.CODE_SPACE to getString(R.string.key_space))
        }
        emojiPanel?.applyPalette(pal)
        updateChips(pal)
    }

    private fun updateChips(pal: Palette) {
        scriptChip?.apply {
            text = if (scriptUly) "ULY" else "UEY"
            visibility = if (screen == Screen.UYGHUR && page == Page.LETTERS) View.VISIBLE else View.GONE
            setTextColor(pal.accent)
            background = pill(pal.chipBackground, dp(14).toFloat())
        }
        clipChip?.apply {
            text = "\uD83D\uDCCB"
            setTextColor(pal.accent)
            background = pill(pal.chipBackground, dp(14).toFloat())
        }
    }

    private fun refreshRows() {
        val kv = keyboard ?: return
        val ep = emojiPanel
        val rowCount = 4
        ep?.setPanelHeight(dp(52 * rowCount + 5 * 4))
        if (page == Page.EMOJI) {
            kv.visibility = View.GONE
            ep?.visibility = View.VISIBLE
            return
        }
        ep?.visibility = View.GONE
        kv.visibility = View.VISIBLE
        logic.script = when {
            screen == Screen.ENGLISH -> InputLogic.Script.WESTERN
            scriptUly -> InputLogic.Script.ULY
            else -> InputLogic.Script.UEY
        }
        kv.rows = when (page) {
            Page.SYMBOLS -> KeyboardLayouts.SYMBOLS
            Page.NUMBERS -> KeyboardLayouts.NUMBERS
            else -> when (screen) {
                Screen.ENGLISH -> KeyboardLayouts.EN
                Screen.UYGHUR -> if (scriptUly) KeyboardLayouts.ULY else KeyboardLayouts.UEY
            }
        }
        kv.shifted = logic.isShifted()
    }

    override fun onKeyTap(key: KeyDef) {
        when (key.code) {
            KeyDef.CODE_SHIFT -> handleShift()
            KeyDef.CODE_DELETE -> logic.backspace()
            KeyDef.CODE_SPACE -> logic.space()
            KeyDef.CODE_ENTER -> onEnter()
            KeyDef.CODE_SYMBOLS -> { logic.commitPending(); page = Page.SYMBOLS; refreshRows() }
            KeyDef.CODE_NUMBERS -> { logic.commitPending(); page = Page.NUMBERS; refreshRows() }
            KeyDef.CODE_ABC -> { logic.commitPending(); page = Page.LETTERS; refreshRows() }
            KeyDef.CODE_SYMBOL_COMMA -> handleChar("،")
            KeyDef.CODE_ZWNJ -> logic.commitRaw("\u200c")
            KeyDef.CODE_LANG -> handleGlobeShort()
            KeyDef.CODE_EMOJI -> { logic.commitPending(); page = if (page == Page.EMOJI) Page.LETTERS else Page.EMOJI; refreshRows() }
            else -> handleCharacterKey(key)
        }
        feedback()
    }

    override fun onKeyLongPress(key: KeyDef): Boolean {
        if (key.code == KeyDef.CODE_LANG) {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
            feedback()
            return true
        }
        return false
    }

    private fun handleShift() {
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

    private fun handleGlobeShort() {
        logic.commitPending()
        screen = if (screen == Screen.UYGHUR) Screen.ENGLISH else Screen.UYGHUR
        page = Page.LETTERS
        capsLock = false
        logic.setShift(false)
        refreshRows()
        showQuick()
    }

    private fun toggleScript() {
        logic.commitPending()
        scriptUly = !scriptUly
        refreshRows()
        showQuick()
    }

    private fun handleCharacterKey(key: KeyDef) {
        if (page == Page.SYMBOLS || page == Page.NUMBERS) {
            handleChar(key.output)
            return
        }
        if (screen == Screen.ENGLISH) {
            val text = if (logic.isShifted() && key.upper != null) key.upper else key.output
            currentInputConnection?.commitText(text, 1)
            if (logic.isShifted() && !capsLock) logic.setShift(false)
            return
        }
        // Uyghur letters
        val text = if (store.fastUyghur && key.fastOutput != null && logic.script == InputLogic.Script.UEY) {
            key.fastOutput
        } else {
            key.output
        }
        logic.typeLetter(text)
        if (logic.isShifted() && !capsLock) logic.setShift(false)
    }

    private fun handleChar(text: String) {
        if (text.length == 1 && text in punctuation) {
            logic.punctuation(text, text in sentenceEnd)
        } else {
            logic.commitRaw(text)
        }
    }

    private fun onEnter() {
        logic.commitPending()
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
        val conn = currentInputConnection ?: return
        if (action != null && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            conn.performEditorAction(action)
        } else {
            conn.commitText("\n", 1)
        }
    }

    override fun inputConnection(): android.view.inputmethod.InputConnection? = currentInputConnection

    override fun onShiftChanged(shifted: Boolean) {
        keyboard?.shifted = shifted
    }

    override fun onWordCommitted(word: String) {
        if (screen != Screen.UYGHUR) return
        val uey = if (scriptUly) Transliterator.toUyghur(word) else word
        if (uey.isNotBlank()) {
            contextWords.addLast(uey)
            while (contextWords.size > 4) contextWords.removeFirst()
        }
    }

    override fun onCandidatesChanged(items: List<Candidate>) {
        lastCandidates = items
        if (!logic.hasComposing()) {
            refreshPredictions()
            return
        }
        panel = Panel.CANDIDATES
        renderCandidates()
    }

    private fun showQuick() {
        candidateBox?.visibility = View.GONE
        updateChips(AppTheme.palette(this, store.themeMode))
        refreshPredictions()
    }

    private fun renderCandidates() {
        val row = candidateRow ?: return
        candidateBox?.visibility = View.VISIBLE
        row.removeAllViews()
        preeditView?.apply {
            text = logic.currentRaw()
            visibility = if (logic.currentRaw().isEmpty()) View.GONE else View.VISIBLE
        }
        val pal = AppTheme.palette(this, store.themeMode)
        for ((index, item) in lastCandidates.withIndex()) {
            val tv = TextView(this).apply {
                text = item.display
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                setTextColor(if (index == 0) pal.accent else pal.text)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                if (index == 0) background = pill(pal.chipBackground, dp(10).toFloat())
                setOnClickListener {
                    logic.commitCandidate(item)
                    if (logic.isShifted() && !capsLock) logic.setShift(false)
                }
            }
            row.addView(tv)
        }
    }

    private fun refreshPredictions() {
        val box = candidateBox ?: return
        if (logic.hasComposing()) return
        if (!KenLmScorer.isReady() || contextWords.isEmpty()) {
            box.visibility = View.GONE
            return
        }
        val pool = dictionary.topWords(2500)
        val preds = KenLmScorer.predict(contextWords.toList(), pool).take(8)
        if (preds.isEmpty()) {
            box.visibility = View.GONE
            return
        }
        val row = candidateRow ?: return
        box.visibility = View.VISIBLE
        preeditView?.visibility = View.GONE
        row.removeAllViews()
        val pal = AppTheme.palette(this, store.themeMode)
        for ((index, pair) in preds.withIndex()) {
            val display = if (scriptUly) Transliterator.toLatin(pair.first) else pair.first
            val tv = TextView(this).apply {
                text = display
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                setTextColor(if (index == 0) pal.accent else pal.text)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                if (index == 0) background = pill(pal.chipBackground, dp(10).toFloat())
                setOnClickListener { commitPrediction(pair.first) }
            }
            row.addView(tv)
        }
    }

    private fun commitPrediction(ueyWord: String) {
        val display = if (scriptUly) Transliterator.toLatin(ueyWord) else ueyWord
        currentInputConnection?.commitText("$display ", 1)
        contextWords.addLast(ueyWord)
        while (contextWords.size > 4) contextWords.removeFirst()
        refreshPredictions()
        feedback()
    }

    private fun toggleClipboard() {
        if (clipPanel?.visibility == View.VISIBLE) {
            hideClipboard()
            return
        }
        logic.commitPending()
        keyboard?.visibility = View.GONE
        emojiPanel?.visibility = View.GONE
        candidateBox?.visibility = View.GONE

        clipPanel?.visibility = View.VISIBLE
        renderClipboard()
    }

    private fun hideClipboard() {
        clipPanel?.visibility = View.GONE
        page = Page.LETTERS
        refreshRows()
        showQuick()
    }

    private fun renderClipboard() {
        val list = clipList ?: return
        list.removeAllViews()
        val pal = AppTheme.palette(this, store.themeMode)
        if (clipHistory.isEmpty()) {
            list.addView(
                TextView(this).apply {
                    text = "\u2014"
                    setTextColor(pal.text)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                },
            )
        } else {
            for (clip in clipHistory) {
                list.addView(
                    TextView(this).apply {
                        text = clip
                        setTextColor(pal.text)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        setPadding(dp(14), dp(10), dp(14), dp(10))
                        background = pill(pal.key, dp(8).toFloat())
                        setOnClickListener {
                            currentInputConnection?.commitText(clip, 1)
                            hideClipboard()
                        }
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { topMargin = dp(4) },
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun setupClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboardManager = cm
        val raw = getSharedPreferences("clip", Context.MODE_PRIVATE).getString("history", "") ?: ""
        clipHistory.clear()
        if (raw.isNotEmpty()) for (part in raw.split("\u0001")) if (part.isNotBlank()) clipHistory.addLast(part)
        cm.addPrimaryClipChangedListener {
            val clip = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0).coerceToText(this).toString()
                if (text.isNotBlank()) {
                    clipHistory.remove(text)
                    clipHistory.addFirst(text)
                    while (clipHistory.size > 20) clipHistory.removeLast()
                    getSharedPreferences("clip", Context.MODE_PRIVATE).edit()
                        .putString("history", clipHistory.joinToString("\u0001")).apply()
                }
            }
        }
    }

    private fun makeChip(pal: Palette, onClick: () -> Unit): TextView = TextView(this).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(pal.text)
        setPadding(dp(12), dp(5), dp(12), dp(5))
        setOnClickListener { onClick() }
    }

    private fun chipLp(): LinearLayout.LayoutParams = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { marginEnd = dp(8) }

    private fun pill(color: Int, radius: Float): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius = radius }

    @Suppress("DEPRECATION")
    private fun feedback() {
        if (store.vibrate) {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (v != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(10L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    v.vibrate(10L)
                }
            }
        }
        if (store.sound) {
            (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.5f)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}