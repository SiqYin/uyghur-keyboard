package com.siqyin.uyghurkeyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.util.TypedValue
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.siqyin.uyghurkeyboard.engine.Candidate
import com.siqyin.uyghurkeyboard.engine.InputLogic
import com.siqyin.uyghurkeyboard.engine.KenLmScorer
import com.siqyin.uyghurkeyboard.engine.Transliterator
import com.siqyin.uyghurkeyboard.engine.UyghurDictionary
import com.siqyin.uyghurkeyboard.engine.UyghurSuffixes
import com.siqyin.uyghurkeyboard.keyboard.ClipboardEntry
import com.siqyin.uyghurkeyboard.keyboard.ClipboardPanelView
import com.siqyin.uyghurkeyboard.keyboard.ClipboardStore
import com.siqyin.uyghurkeyboard.keyboard.EmojiPanelView
import com.siqyin.uyghurkeyboard.keyboard.KbdToolbarView
import com.siqyin.uyghurkeyboard.keyboard.KeyDef
import com.siqyin.uyghurkeyboard.keyboard.KeyboardLayouts
import com.siqyin.uyghurkeyboard.keyboard.KeyboardView
import com.siqyin.uyghurkeyboard.keyboard.TextEditingPanelView
import com.siqyin.uyghurkeyboard.settings.SettingsActivity
import com.siqyin.uyghurkeyboard.settings.SettingsStore
import com.siqyin.uyghurkeyboard.ui.AppTheme
import com.siqyin.uyghurkeyboard.ui.Fonts
import com.siqyin.uyghurkeyboard.ui.Palette
import com.siqyin.uyghurkeyboard.update.UpdateChecker
import com.siqyin.uyghurkeyboard.update.UpdateNotifier
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Main IME Service for Anar Keyboard (v2.0.0).
 *
 * Coordinates:
 *  - Toolbar ([KbdToolbarView]): script toggle, tool icons, candidate bar, KenLM predictions
 *  - Keyboard ([KeyboardView]): UEY, ULY, EN, Numbers, Symbols with Material You themes & popups
 *  - Secondary panels: Emoji picker, Clipboard manager, Text editing pad, Expanded candidate grid
 *  - Input state machine ([InputLogic]): smart hamza, apostrophe joining, 75ms space fix, auto-cap
 */
class UyghurImeService : InputMethodService(), KeyboardView.Listener, InputLogic.Host {

    private enum class Screen { UYGHUR, ENGLISH }
    private enum class Page { LETTERS, SYMBOLS, NUMBERS, EMOJI, CLIPBOARD, EDITING }

    private lateinit var store: SettingsStore
    private lateinit var dictionary: UyghurDictionary
    private lateinit var clipboardStore: ClipboardStore
    private lateinit var logic: InputLogic

    private var rootLayout: LinearLayout? = null
    private var toolbar: KbdToolbarView? = null
    private var bodyContainer: FrameLayout? = null
    private var keyboard: KeyboardView? = null
    private var emojiPanel: EmojiPanelView? = null
    private var clipboardPanel: ClipboardPanelView? = null
    private var editingPanel: TextEditingPanelView? = null
    private var expandedCandidatesGrid: RecyclerView? = null

    private var screen = Screen.UYGHUR
    private var scriptUly = false
    private var page = Page.LETTERS
    private var candidatesExpanded = false
    private var suppressPredictionsForTools = false

    private var lastCandidates: List<Candidate> = emptyList()
    private var lastShiftTime = 0L
    private var clipboardManager: ClipboardManager? = null
    private val contextWords = ArrayDeque<String>()
    private var lastUpdateCheckElapsedMs = 0L
    private val updateExecutor = Executors.newSingleThreadExecutor()
    private val predictExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val predictGen = AtomicLong(0L)

    private val punctuationSet = setOf("،", "؛", "؟", "۔", ",", ".", "!", "?", ";", ":", "…", "\"")
    private val sentenceEnd = setOf("۔", "؟", "!", "?", ".")

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(this)
        dictionary = UyghurDictionary(this)
        clipboardStore = ClipboardStore(this)
        logic = InputLogic(dictionary, this).apply {
            contextWordsProvider = { contextWords.toList() }
        }
        KenLmScorer.loadAsync(this)
        setupClipboardListener()
    }

    override fun onCreateInputView(): View {
        val pal = AppTheme.palette(this, store.themeMode, store.useDynamicColor)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(pal.background)
        }
        rootLayout = root

        val tb = KbdToolbarView(this).apply {
            listener = object : KbdToolbarView.Listener {
                override fun onToggleScript() {
                    if (screen == Screen.ENGLISH) handleGlobeShort() else toggleScript()
                    feedback()
                }

                override fun onOpenEmoji() {
                    togglePanel(Page.EMOJI)
                    feedback()
                }

                override fun onOpenClipboard() {
                    togglePanel(Page.CLIPBOARD)
                    feedback()
                }

                override fun onOpenEditing() {
                    togglePanel(Page.EDITING)
                    feedback()
                }

                override fun onOpenSettings() {
                    startActivity(
                        Intent(this@UyghurImeService, SettingsActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    feedback()
                }

                override fun onPickCandidate(candidate: Candidate) {
                    candidatesExpanded = false
                    suppressPredictionsForTools = false
                    logic.commitCandidate(candidate)
                    showActivePanel()
                    feedback()
                }

                override fun onPickPrediction(candidate: Candidate) {
                    if (candidate.isSuffix) {
                        candidatesExpanded = false
                        logic.commitCandidate(candidate)
                        showActivePanel()
                        feedback()
                    } else {
                        commitPrediction(candidate.commit)
                    }
                }

                override fun onToggleCandidateExpand() {
                    if (lastCandidates.isEmpty()) return
                    candidatesExpanded = !candidatesExpanded
                    toolbar?.setExpanded(candidatesExpanded)
                    if (candidatesExpanded) renderExpandedGrid(lastCandidates)
                    showActivePanel()
                    feedback()
                }

                override fun onBackToTools() {
                    candidatesExpanded = false
                    suppressPredictionsForTools = true
                    toolbar?.showTools()
                    showActivePanel()
                    feedback()
                }
            }
        }
        toolbar = tb
        root.addView(tb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val body = FrameLayout(this)
        bodyContainer = body

        val kv = KeyboardView(this).apply {
            listener = this@UyghurImeService
            palette = pal
            typeface = Fonts.load(this@UyghurImeService, store.font)
            labelOverrides = mapOf(KeyDef.CODE_SPACE to getString(R.string.key_space))
        }
        keyboard = kv
        body.addView(kv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val ep = EmojiPanelView(this).apply {
            visibility = View.GONE
            listener = object : EmojiPanelView.Listener {
                override fun onEmojiSelected(emoji: String) {
                    logic.commitPending()
                    logic.commitRaw(emoji)
                    feedback()
                }

                override fun onReturnToLetters() {
                    page = Page.LETTERS
                    refreshRows()
                    feedback()
                }

                override fun onOpenNumbers() {
                    page = Page.NUMBERS
                    refreshRows()
                    feedback()
                }

                override fun onSpace() { logic.space(); feedback() }
                override fun onBackspace() { logic.backspace(); feedback() }
                override fun onEnter() { handleEnter(); feedback() }
            }
        }
        emojiPanel = ep
        body.addView(ep, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val cp = ClipboardPanelView(this).apply {
            visibility = View.GONE
            listener = object : ClipboardPanelView.Listener {
                override fun onPasteEntry(text: String) {
                    currentInputConnection?.commitText(text, 1)
                    clipboardStore.add(text)
                    page = Page.LETTERS
                    refreshRows()
                    feedback()
                }

                override fun onBackToKeyboard() {
                    page = Page.LETTERS
                    refreshRows()
                    feedback()
                }

                override fun onTogglePin(entry: ClipboardEntry) {
                    clipboardStore.togglePin(entry)
                    submitEntries(clipboardStore.list())
                    feedback()
                }

                override fun onDeleteEntry(entry: ClipboardEntry) {
                    clipboardStore.remove(entry)
                    submitEntries(clipboardStore.list())
                    feedback()
                }

                override fun onClearUnpinned() {
                    clipboardStore.clearUnpinned()
                    submitEntries(clipboardStore.list())
                    feedback()
                }
            }
        }
        clipboardPanel = cp
        body.addView(cp, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val tp = TextEditingPanelView(this).apply {
            visibility = View.GONE
            listener = object : TextEditingPanelView.Listener {
                override fun onMoveLeft(select: Boolean) { moveDpad(KeyEvent.KEYCODE_DPAD_LEFT, select); feedback() }
                override fun onMoveRight(select: Boolean) { moveDpad(KeyEvent.KEYCODE_DPAD_RIGHT, select); feedback() }
                override fun onJumpLeft(select: Boolean) { jumpToEdge(toEnd = false, select = select); feedback() }
                override fun onJumpRight(select: Boolean) { jumpToEdge(toEnd = true, select = select); feedback() }
                override fun onMoveUp(select: Boolean) { moveDpad(KeyEvent.KEYCODE_DPAD_UP, select); feedback() }
                override fun onMoveDown(select: Boolean) { moveDpad(KeyEvent.KEYCODE_DPAD_DOWN, select); feedback() }
                override fun onSelectAll() {
                    currentInputConnection?.performContextMenuAction(android.R.id.selectAll)
                    feedback()
                }
                override fun onCut() {
                    currentInputConnection?.performContextMenuAction(android.R.id.cut)
                    resetSelectMode()
                    feedback()
                }
                override fun onCopy() {
                    currentInputConnection?.performContextMenuAction(android.R.id.copy)
                    resetSelectMode()
                    feedback()
                }
                override fun onPaste() {
                    currentInputConnection?.performContextMenuAction(android.R.id.paste)
                    resetSelectMode()
                    feedback()
                }
                override fun onBackspace() {
                    logic.backspace()
                    feedback()
                }
                override fun onBackToKeyboard() {
                    page = Page.LETTERS
                    refreshRows()
                    feedback()
                }
            }
        }
        editingPanel = tp
        body.addView(tp, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val expGrid = RecyclerView(this).apply {
            visibility = View.GONE
            layoutManager = GridLayoutManager(context, 4)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            clipToPadding = false
        }
        expandedCandidatesGrid = expGrid
        body.addView(expGrid, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        applyThemeAndPrefs()
        refreshRows()
        syncToolbar()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        logic.reset()
        logic.fastUyghur = store.fastUyghur
        logic.autoSpace = store.autoSpace
        logic.smartSpaceFix = store.smartSpaceFix
        logic.doubleSpacePeriod = store.doubleSpacePeriod
        logic.autoCapitalize = store.autoCapitalize
        logic.autoCorrect = store.autoCorrect
        logic.rememberWords = store.rememberWords
        logic.suffixSuggestion = store.suffixSuggestion
        contextWords.clear()

        screen = Screen.UYGHUR
        scriptUly = store.defaultLayout == "uly"
        page = Page.LETTERS
        candidatesExpanded = false
        suppressPredictionsForTools = false
        lastShiftTime = 0L

        keyboard?.imeAction = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        applyThemeAndPrefs()
        refreshRows()
        logic.refreshAutoCap()
        if (!KenLmScorer.isReady()) {
            KenLmScorer.reloadIfAvailable(this)
        }
        syncToolbar()
        maybeCheckUpdateInBackground()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if ((oldSelStart != newSelStart || oldSelEnd != newSelEnd) && !logic.hasComposing()) {
            logic.onCursorMoved()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        logic.commitPending()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        predictExecutor.shutdownNow()
        updateExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun maybeCheckUpdateInBackground() {
        if (!store.autoCheckUpdates) return
        val now = SystemClock.elapsedRealtime()
        if (lastUpdateCheckElapsedMs != 0L && now - lastUpdateCheckElapsedMs < UPDATE_CHECK_INTERVAL_MS) {
            return
        }
        lastUpdateCheckElapsedMs = now
        val appCtx = applicationContext
        runCatching {
            updateExecutor.execute {
                val update = runCatching { UpdateChecker.fetchLatestAvailable(appCtx) }.getOrNull()
                    ?: return@execute
                if (!UpdateChecker.shouldNotify(store, update.latestVersion)) return@execute
                if (!UpdateNotifier.canNotify(appCtx)) return@execute
                runCatching {
                    UpdateNotifier.show(appCtx, update.latestVersion, update.pageUrl)
                    UpdateChecker.markNotified(store, update.latestVersion)
                }
            }
        }
    }

    private fun applyThemeAndPrefs() {
        val pal = AppTheme.palette(this, store.themeMode, store.useDynamicColor)
        rootLayout?.setBackgroundColor(pal.background)
        toolbar?.applyPalette(pal)
        keyboard?.apply {
            palette = pal
            typeface = Fonts.load(this@UyghurImeService, store.font)
            heightScale = store.keyboardHeightScale()
            showNumberRow = store.showNumberRow
            showPreviewPopup = store.keyPopupPreview
            labelOverrides = mapOf(KeyDef.CODE_SPACE to getString(R.string.key_space))
        }
        emojiPanel?.applyPalette(pal)
        clipboardPanel?.applyPalette(pal)
        editingPanel?.applyPalette(pal)
        expandedCandidatesGrid?.setBackgroundColor(pal.background)
        syncToolbarState()
    }

    private fun syncToolbarState() {
        val tool = when (page) {
            Page.EMOJI -> KbdToolbarView.ActiveTool.EMOJI
            Page.CLIPBOARD -> KbdToolbarView.ActiveTool.CLIPBOARD
            Page.EDITING -> KbdToolbarView.ActiveTool.EDITING
            else -> KbdToolbarView.ActiveTool.NONE
        }
        toolbar?.setState(screen == Screen.UYGHUR, scriptUly, tool)
    }

    private fun refreshRows() {
        val kv = keyboard ?: return
        logic.script = when {
            screen == Screen.ENGLISH -> InputLogic.Script.WESTERN
            scriptUly -> InputLogic.Script.ULY
            else -> InputLogic.Script.UEY
        }
        val baseRows = when (page) {
            Page.SYMBOLS -> KeyboardLayouts.SYMBOLS
            Page.NUMBERS -> KeyboardLayouts.NUMBERS
            else -> when (screen) {
                Screen.ENGLISH -> KeyboardLayouts.EN_BASE
                Screen.UYGHUR -> if (scriptUly) KeyboardLayouts.ULY_BASE else KeyboardLayouts.UEY_BASE
            }
        }
        val finalRows = if (page == Page.LETTERS) {
            KeyboardLayouts.withOptionalNumberRow(baseRows, store.showNumberRow)
        } else {
            baseRows
        }
        kv.rows = finalRows
        kv.shifted = logic.isShifted()
        kv.capsLock = logic.isCapsLock()

        val panelH = kv.computeDesiredHeightPx()
        emojiPanel?.setPanelHeight(panelH)
        clipboardPanel?.setPanelHeight(panelH)
        editingPanel?.setPanelHeight(panelH)
        expandedCandidatesGrid?.layoutParams = (expandedCandidatesGrid?.layoutParams as? FrameLayout.LayoutParams)?.apply {
            height = panelH
        }

        if (page == Page.CLIPBOARD) {
            clipboardPanel?.submitEntries(clipboardStore.list())
        }
        if (page == Page.EDITING) {
            editingPanel?.resetSelectMode()
        }
        syncToolbarState()
        showActivePanel()
    }

    private fun showActivePanel() {
        val targetExpanded: Int
        val targetKeyboard: Int
        val targetEmoji: Int
        val targetClipboard: Int
        val targetEditing: Int

        if (candidatesExpanded && lastCandidates.isNotEmpty()) {
            targetExpanded = View.VISIBLE
            targetKeyboard = View.GONE
            targetEmoji = View.GONE
            targetClipboard = View.GONE
            targetEditing = View.GONE
        } else {
            targetExpanded = View.GONE
            targetKeyboard = if (page == Page.LETTERS || page == Page.SYMBOLS || page == Page.NUMBERS) View.VISIBLE else View.GONE
            targetEmoji = if (page == Page.EMOJI) View.VISIBLE else View.GONE
            targetClipboard = if (page == Page.CLIPBOARD) View.VISIBLE else View.GONE
            targetEditing = if (page == Page.EDITING) View.VISIBLE else View.GONE
        }

        val changed =
            (expandedCandidatesGrid != null && expandedCandidatesGrid?.visibility != targetExpanded) ||
                (keyboard != null && keyboard?.visibility != targetKeyboard) ||
                (emojiPanel != null && emojiPanel?.visibility != targetEmoji) ||
                (clipboardPanel != null && clipboardPanel?.visibility != targetClipboard) ||
                (editingPanel != null && editingPanel?.visibility != targetEditing)
        if (!changed) return

        bodyContainer?.let { bc ->
            val transition = TransitionSet().apply {
                ordering = TransitionSet.ORDERING_TOGETHER
                addTransition(Fade(Fade.IN or Fade.OUT))
                addTransition(ChangeBounds())
                duration = 150L
                interpolator = FastOutSlowInInterpolator()
            }
            TransitionManager.beginDelayedTransition(bc, transition)
        }
        expandedCandidatesGrid?.visibility = targetExpanded
        keyboard?.visibility = targetKeyboard
        emojiPanel?.visibility = targetEmoji
        clipboardPanel?.visibility = targetClipboard
        editingPanel?.visibility = targetEditing
    }

    private fun togglePanel(target: Page) {
        candidatesExpanded = false
        toolbar?.setExpanded(false)
        logic.commitPending()
        page = if (page == target) Page.LETTERS else target
        refreshRows()
        syncToolbar()
    }

    // MARK: KeyboardView.Listener

    override fun onKeyTap(key: KeyDef) {
        toolbar?.hideStatus()
        suppressPredictionsForTools = false
        when (key.code) {
            KeyDef.CODE_SHIFT -> handleShift()
            KeyDef.CODE_DELETE -> logic.backspace()
            KeyDef.CODE_SPACE -> logic.space()
            KeyDef.CODE_ENTER -> handleEnter()
            KeyDef.CODE_SYMBOLS -> { logic.commitPending(); page = Page.SYMBOLS; refreshRows() }
            KeyDef.CODE_NUMBERS -> { logic.commitPending(); page = Page.NUMBERS; refreshRows() }
            KeyDef.CODE_ABC -> { logic.commitPending(); page = Page.LETTERS; refreshRows() }
            KeyDef.CODE_ZWNJ -> logic.commitRaw("\u200c")
            KeyDef.CODE_LANG -> handleGlobeShort()
            KeyDef.CODE_EMOJI -> { togglePanel(Page.EMOJI); return }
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

    override fun onCursorMove(delta: Int) {
        val conn = currentInputConnection ?: return
        logic.commitPending()
        val keyCode = if (delta > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(delta)) {
            conn.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            conn.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
        feedback()
    }

    override fun onDeleteWord() {
        logic.clearComposingOrDeleteWord()
        feedback()
    }

    override fun onDeleteAllBeforeCursor() {
        val deleted = logic.deleteAllBeforeCursor()
        if (deleted) {
            toolbar?.showTransientStatus(getString(R.string.gesture_deleted_before_cursor))
        }
        feedback()
    }

    override fun onUndoDelete() {
        val restored = logic.undoLastDelete()
        val msgRes = if (restored) R.string.gesture_undo_restored else R.string.gesture_undo_empty
        toolbar?.showTransientStatus(getString(msgRes), durationMs = 1500L)
        feedback()
    }

    private fun handleShift() {
        val now = System.currentTimeMillis()
        if (now - lastShiftTime in 1..350) {
            logic.setCapsLock(!logic.isCapsLock())
        } else if (logic.isCapsLock()) {
            logic.setCapsLock(false)
        } else {
            logic.toggleShift()
        }
        lastShiftTime = now
    }

    private fun handleGlobeShort() {
        logic.commitPending()
        screen = if (screen == Screen.UYGHUR) Screen.ENGLISH else Screen.UYGHUR
        page = Page.LETTERS
        candidatesExpanded = false
        logic.script = when {
            screen == Screen.ENGLISH -> InputLogic.Script.WESTERN
            scriptUly -> InputLogic.Script.ULY
            else -> InputLogic.Script.UEY
        }
        logic.clearShift()
        refreshRows()
        logic.refreshAutoCap()
        syncToolbar()
    }

    private fun toggleScript() {
        logic.commitPending()
        scriptUly = !scriptUly
        page = Page.LETTERS
        candidatesExpanded = false
        logic.script = if (scriptUly) InputLogic.Script.ULY else InputLogic.Script.UEY
        logic.clearShift()
        refreshRows()
        logic.refreshAutoCap()
        syncToolbar()
    }

    private fun handleCharacterKey(key: KeyDef) {
        if (page == Page.SYMBOLS || page == Page.NUMBERS) {
            handleChar(key.output)
            return
        }
        if (screen == Screen.ENGLISH) {
            if (key.output in punctuationSet) {
                logic.punctuation(key.output, key.output in sentenceEnd)
            } else {
                logic.typeLetter(key.output)
            }
            return
        }
        // On Uyghur letter pages, commas and periods act as punctuation while ULY apostrophe (')
        // stays inside the composing word buffer as a phonetic separator (e.g. n'ay).
        if (key.output in punctuationSet) {
            logic.punctuation(key.output, key.output in sentenceEnd)
            return
        }
        logic.typeLetter(key.output)
    }

    private fun handleChar(text: String) {
        if (text.length == 1 && (text in punctuationSet || text == "'")) {
            logic.punctuation(text, text in sentenceEnd)
        } else {
            logic.commitRaw(text)
        }
    }

    private fun handleEnter() {
        logic.enter()
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
        val conn = currentInputConnection ?: return
        if (action != null && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            conn.performEditorAction(action)
        } else {
            conn.commitText("\n", 1)
        }
    }

    // MARK: InputLogic.Host

    override fun inputConnection(): android.view.inputmethod.InputConnection? = currentInputConnection

    override fun onShiftChanged(shifted: Boolean) {
        keyboard?.shifted = logic.isShifted()
        keyboard?.capsLock = logic.isCapsLock()
    }

    override fun onWordCommitted(word: String) {
        if (screen != Screen.UYGHUR) return
        val uey = if (scriptUly) Transliterator.toUyghur(word) else word
        if (uey.isNotBlank()) {
            contextWords.addLast(uey)
            while (contextWords.size > 4) contextWords.removeFirst()
        }
    }

    override fun onTextDeletedWhileIdle() {
        contextWords.clear()
        predictGen.incrementAndGet()
        if (lastCandidates.isNotEmpty()) {
            lastCandidates = emptyList()
        }
        if (candidatesExpanded) {
            candidatesExpanded = false
            toolbar?.setExpanded(false)
            showActivePanel()
        }
        toolbar?.showTools()
    }

    override fun onCandidatesChanged(items: List<Candidate>) {
        lastCandidates = items
        if (!logic.hasComposing()) {
            candidatesExpanded = false
            toolbar?.setExpanded(false)
            showActivePanel()
        }
        syncToolbar()
    }

    private fun syncToolbar() {
        val tb = toolbar ?: return
        val gen = predictGen.incrementAndGet()
        if (logic.hasComposing()) {
            tb.showCandidates(logic.currentRaw(), lastCandidates, expandable = lastCandidates.size > 4)
            return
        }
        if (suppressPredictionsForTools || screen != Screen.UYGHUR || page != Page.LETTERS) {
            tb.showTools()
            return
        }

        val suffixItems = idleSuffixCandidates(4)
        val showWordPreds = store.nextWordPrediction && contextWords.isNotEmpty()

        if (!showWordPreds) {
            if (suffixItems.isNotEmpty()) tb.showPredictions(suffixItems) else tb.showTools()
            return
        }

        val ctxList = contextWords.toList()
        val phrasePreds = dictionary.phrasePredictions(ctxList, limit = 8)
        val cachedKenLm = KenLmScorer.getCachedPrediction(ctxList)

        val combined = LinkedHashSet<String>(8)
        phrasePreds.take(5).forEach { combined.add(it) }
        if (cachedKenLm != null) {
            for (w in cachedKenLm) {
                combined.add(w)
                if (combined.size >= 8) break
            }
        }
        if (combined.size < 8) {
            for (w in phrasePreds) {
                combined.add(w)
                if (combined.size >= 8) break
            }
        }

        val initialItems = predictionItems(combined, maxWords = if (suffixItems.isNotEmpty()) 4 else 8) + suffixItems
        if (initialItems.isNotEmpty()) {
            tb.showPredictions(initialItems)
        } else {
            tb.showTools()
        }

        if (cachedKenLm != null || !KenLmScorer.isReady() || combined.size >= 8) {
            return
        }

        val ulyAtDispatch = scriptUly
        runCatching {
            predictExecutor.execute {
                if (predictGen.get() != gen) return@execute
                val pool = dictionary.topWords(600)
                val kenPreds = KenLmScorer.predictCached(ctxList, pool, topK = 10)
                if (predictGen.get() != gen || kenPreds.isEmpty()) return@execute

                val merged = LinkedHashSet<String>(8)
                phrasePreds.take(5).forEach { merged.add(it) }
                for (w in kenPreds) {
                    merged.add(w)
                    if (merged.size >= 8) break
                }
                if (merged.size < 8) {
                    for (w in phrasePreds) {
                        merged.add(w)
                        if (merged.size >= 8) break
                    }
                }
                if (merged.isEmpty()) return@execute

                mainHandler.post {
                    if (predictGen.get() != gen) return@post
                    if (logic.hasComposing() || suppressPredictionsForTools || page != Page.LETTERS || screen != Screen.UYGHUR) {
                        return@post
                    }
                    val sfx = if (ulyAtDispatch == scriptUly) idleSuffixCandidates(4) else emptyList()
                    val items = predictionItems(merged, maxWords = if (sfx.isNotEmpty()) 4 else 8) + sfx
                    if (items.isNotEmpty()) toolbar?.showPredictions(items)
                }
            }
        }
    }

    private fun predictionItems(wordsUey: Set<String>, maxWords: Int): List<Candidate> =
        wordsUey.take(maxWords).map { uey ->
            val w = if (scriptUly) Transliterator.toLatin(uey) else uey
            Candidate(w, w)
        }

    /** Suffix candidates for the Uyghur word immediately preceding the cursor in idle mode. */
    private fun idleSuffixCandidates(limit: Int): List<Candidate> {
        if (!store.suffixSuggestion || limit <= 0 || screen != Screen.UYGHUR || page != Page.LETTERS) {
            return emptyList()
        }
        val conn = currentInputConnection ?: return emptyList()
        val before = runCatching { conn.getTextBeforeCursor(64, 0)?.toString() }.getOrNull() ?: return emptyList()
        var end = before.length
        while (end > 0 && before[end - 1] == ' ') end--
        if (end <= 0) return emptyList()
        var start = end
        while (start > 0 && isIdleSuffixChar(before[start - 1])) start--
        if (start >= end) return emptyList()
        if (start > 0 && before[start - 1].isLetterOrDigit()) return emptyList()
        val rawWord = before.substring(start, end)
        val stemUey = if (scriptUly) Transliterator.toUyghur(rawWord) else rawWord
        if (stemUey.length < 2 || !stemUey.all { UyghurSuffixes.UEY_LETTERS.contains(it) }) return emptyList()

        val suggestions = UyghurSuffixes.suggest(stemUey, limit = limit, freq = dictionary::wordFrequency)
        return suggestions.map { sug ->
            if (scriptUly) {
                val disp = "-" + Transliterator.toLatin(sug.suffixUey)
                val word = Transliterator.toLatin(sug.inflectedUey)
                val cased = if (rawWord.firstOrNull()?.isUpperCase() == true) {
                    word.substring(0, 1).uppercase() + word.substring(1)
                } else {
                    word
                }
                Candidate(disp, cased, isSuffix = true, suffixRuleId = sug.ruleId)
            } else {
                Candidate("-${sug.suffixUey}", sug.inflectedUey, isSuffix = true, suffixRuleId = sug.ruleId)
            }
        }
    }

    private fun isIdleSuffixChar(c: Char): Boolean {
        if (scriptUly) return (c in 'a'..'z') || (c in 'A'..'Z') || c == '\'' || c == 'ë' || c == 'ö' || c == 'ü' || c == 'É' || c == 'Ë' || c == 'Ö' || c == 'Ü'
        return UyghurSuffixes.UEY_LETTERS.contains(c)
    }

    private fun commitPrediction(displayWord: String) {
        val ueyText = if (scriptUly) Transliterator.toUyghur(displayWord) else displayWord
        logic.ensureLeadingSpaceForIdle()
        currentInputConnection?.commitText("$displayWord ", 1)
        ueyText.split(' ').filter { it.isNotBlank() }.forEach { w ->
            contextWords.addLast(w)
        }
        while (contextWords.size > 4) contextWords.removeFirst()
        suppressPredictionsForTools = false
        syncToolbar()
        feedback()
    }

    private fun renderExpandedGrid(items: List<Candidate>) {
        val rv = expandedCandidatesGrid ?: return
        val pal = AppTheme.palette(this, store.themeMode, store.useDynamicColor)
        rv.adapter = object : RecyclerView.Adapter<CandGridVH>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CandGridVH {
                val tv = TextView(parent.context).apply {
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        setMargins(dp(3), dp(3), dp(3), dp(3))
                    }
                }
                return CandGridVH(tv)
            }

            override fun getItemCount(): Int = items.size

            override fun onBindViewHolder(holder: CandGridVH, position: Int) {
                val cand = items[position]
                holder.tv.text = cand.display
                holder.tv.textDirection = if (scriptUly) View.TEXT_DIRECTION_LTR else View.TEXT_DIRECTION_RTL
                holder.tv.typeface = if (position == 0 && !cand.isSuffix) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                holder.tv.setTextColor(if (position == 0) pal.chipActiveText else pal.text)
                val bg = GradientDrawable().apply {
                    setColor(if (position == 0) pal.chipActiveBackground else pal.cardBackground)
                    cornerRadius = dp(9).toFloat()
                    setStroke(dp(1), pal.cardStroke)
                }
                holder.tv.background = RippleDrawable(ColorStateList.valueOf(pal.keyPressed), bg, bg)
                holder.tv.setOnClickListener {
                    candidatesExpanded = false
                    toolbar?.setExpanded(false)
                    logic.commitCandidate(cand)
                    showActivePanel()
                    feedback()
                }
            }
        }
    }

    private class CandGridVH(val tv: TextView) : RecyclerView.ViewHolder(tv)

    private fun moveDpad(keyCode: Int, select: Boolean) {
        val conn = currentInputConnection ?: return
        val meta = if (select) KeyEvent.META_SHIFT_ON else 0
        conn.sendKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        conn.sendKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    private fun jumpToEdge(toEnd: Boolean, select: Boolean) {
        val conn = currentInputConnection ?: return
        val extracted = runCatching { conn.getExtractedText(ExtractedTextRequest(), 0) }.getOrNull()
        val rawText = extracted?.text?.toString()
        if (extracted != null && rawText != null) {
            val len = rawText.length
            val selStart = extracted.selectionStart.coerceIn(0, len)
            val selEnd = extracted.selectionEnd.coerceIn(0, len)
            val cur = if (toEnd) selEnd else selStart

            val target = if (!toEnd) {
                if (cur <= 0) {
                    0
                } else {
                    val prevNl = rawText.lastIndexOf('\n', cur - 1)
                    val lineStart = if (prevNl < 0) 0 else prevNl + 1
                    if (lineStart == cur) 0 else lineStart
                }
            } else {
                if (cur >= len) {
                    len
                } else {
                    val nextNl = rawText.indexOf('\n', cur)
                    val lineEnd = if (nextNl < 0) len else nextNl
                    if (lineEnd == cur) len else lineEnd
                }
            }

            if (select) {
                val anchor = if (toEnd) selStart else selEnd
                conn.setSelection(anchor, target)
            } else {
                conn.setSelection(target, target)
            }
            return
        }
        val keyCode = if (toEnd) KeyEvent.KEYCODE_MOVE_END else KeyEvent.KEYCODE_MOVE_HOME
        moveDpad(keyCode, select)
    }

    private fun setupClipboardListener() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboardManager = cm
        cm.addPrimaryClipChangedListener {
            val clip = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
                if (text.isNotBlank()) {
                    clipboardStore.add(text)
                    if (page == Page.CLIPBOARD) {
                        clipboardPanel?.submitEntries(clipboardStore.list())
                    }
                }
            }
        }
    }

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

    companion object {
        private const val UPDATE_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000L
    }
}
