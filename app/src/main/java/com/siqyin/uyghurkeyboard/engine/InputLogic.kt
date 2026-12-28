package com.siqyin.uyghurkeyboard.engine

import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import java.util.Locale

/** One candidate row item: what is shown and what is committed. */
data class Candidate(val display: String, val commit: String)

/**
 * Shared input state machine for Uyghur (UEY / ULY) and English keyboards.
 *
 * Key v2.0.0 guarantees:
 *  1. UEY independent vowel carrier ('ئ'):
 *     - Typing a vowel right after explicit 'ئ' combines as 'ئ' + vowel (e.g. ن + ئ + ا + ي -> نئاي,
 *       equivalent to ULY n'ay) and NEVER produces duplicate ئئ.
 *     - With [fastUyghur] enabled, only word-initial vowels (start of word / after non-Uyghur char)
 *       auto-prepend ئ (e.g. ا + ن + ا -> ئانا).
 *     - Pressing 'ئ' right after another 'ئ' is ignored so double hamza cannot happen accidentally.
 *  2. ULY apostrophe / candidate commit spacing:
 *     - Composing span leading space is checked BEFORE the composing buffer rather than at the cursor,
 *       eliminating any extra space when replacing e.g. `'ana` or `'` with a pure-Latin candidate.
 *  3. Gboard-style 75ms accidental space fix ([smartSpaceFix]):
 *     - First manual Space right after an auto-space briefly advances one space right for 75ms then
 *       snaps back; a second tap inserts a normal space cleanly.
 *  4. Live cursor-aware sentence-start Shift ([autoCapitalize]).
 */
class InputLogic(
    private val dictionary: UyghurDictionary,
    private val host: Host,
) {

    interface Host {
        fun inputConnection(): InputConnection?
        fun onCandidatesChanged(items: List<Candidate>)
        fun onShiftChanged(shifted: Boolean)
        fun onWordCommitted(word: String)
    }

    enum class Script { UEY, ULY, WESTERN }

    var script: Script = Script.UEY
    var fastUyghur: Boolean = true
    var autoSpace: Boolean = true
    var smartSpaceFix: Boolean = true
    var doubleSpacePeriod: Boolean = true
    var autoCapitalize: Boolean = true
    var autoCorrect: Boolean = true
    var rememberWords: Boolean = true
    var contextWordsProvider: (() -> List<String>)? = null

    private val buffer = StringBuilder()
    private var hasTrailingAutoSpace = false
    private var sentenceStart = true
    var capsLock = false
        private set
    private var shiftArmed = false
    private var wordCap = false
    private var manualShiftOverride = false
    private var lastSpaceTime = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var flashSpaceActive = false
    private var flashToken = 0
    private var flashRollbackRunnable: Runnable? = null

    fun isShifted(): Boolean = capsLock || shiftArmed
    fun isCapsLock(): Boolean = capsLock

    fun toggleShift() {
        manualShiftOverride = true
        if (capsLock) {
            capsLock = false
            shiftArmed = false
        } else {
            shiftArmed = !shiftArmed
        }
        host.onShiftChanged(isShifted())
    }

    fun setCapsLock(value: Boolean) {
        manualShiftOverride = true
        capsLock = value
        if (value) shiftArmed = false
        host.onShiftChanged(isShifted())
    }

    fun armShift() {
        if (!capsLock && !manualShiftOverride) {
            shiftArmed = true
            host.onShiftChanged(true)
        }
    }

    fun clearShift() {
        shiftArmed = false
        host.onShiftChanged(capsLock)
    }

    fun onCursorMoved() {
        val conn = host.inputConnection()
        cancelFlashTimerOnly()
        flashSpaceActive = false
        if (buffer.isEmpty()) {
            manualShiftOverride = false
            refreshAutoCap(conn)
        }
    }

    fun refreshAutoCap(connection: InputConnection? = host.inputConnection()) {
        if (script == Script.UEY || !autoCapitalize || buffer.isNotEmpty() || capsLock || manualShiftOverride) {
            if (script == Script.UEY && (shiftArmed || capsLock)) {
                capsLock = false
                shiftArmed = false
                host.onShiftChanged(false)
            }
            return
        }
        val atSentenceStart = isSentenceStart(connection)
        sentenceStart = atSentenceStart
        if (shiftArmed != atSentenceStart) {
            shiftArmed = atSentenceStart
            host.onShiftChanged(isShifted())
        }
    }

    fun typeLetter(raw: String) {
        val connection = host.inputConnection() ?: return
        cancelFlashIfNeeded(connection)

        if (script == Script.UEY) {
            appendUeyLetter(connection, raw)
            connection.setComposingText(buffer, 1)
            updateCandidates()
            return
        }

        // ULY or Western
        val atStart = buffer.isEmpty()
        val hasLetterStarted = buffer.any { it.isLetter() }
        if (atStart) {
            wordCap = capsLock || shiftArmed
        }
        val ch = raw.firstOrNull()
        val isAlphabetic = ch != null && ch.isLetter()
        val upper = isAlphabetic && (capsLock || (!hasLetterStarted && shiftArmed))
        val text = if (upper) raw.uppercase(Locale.ROOT) else raw
        buffer.append(text)

        if (isAlphabetic && shiftArmed) {
            shiftArmed = false
            manualShiftOverride = false
            host.onShiftChanged(capsLock)
        }

        if (script == Script.WESTERN) {
            // Western keyboard commits directly rather than composing candidates
            connection.commitText(buffer.toString(), 1)
            buffer.clear()
            wordCap = false
            return
        }

        connection.setComposingText(buffer, 1)
        updateCandidates()
    }

    private fun appendUeyLetter(connection: InputConnection, raw: String) {
        val prevChar: Char? = if (buffer.isNotEmpty()) buffer[buffer.length - 1] else charBeforeCursor(connection)

        if (raw == "ئ") {
            if (prevChar == 'ئ') {
                // Avoid accidental double hamza (ئئ)
                return
            }
            buffer.append('ئ')
            return
        }

        if (raw.length == 1 && raw[0] in UEY_VOWELS) {
            when {
                prevChar == 'ئ' -> buffer.append(raw) // ن + ئ + ا -> نئا ; ئ + ا -> ئا (never ئئ)
                fastUyghur && (prevChar == null || !isUyghurLetter(prevChar)) -> buffer.append('ئ').append(raw)
                else -> buffer.append(raw)
            }
            return
        }

        buffer.append(raw)
    }

    fun space() {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) {
            commitWord(connection, withAutoSpace = autoSpace)
        } else {
            handleManualSpace(connection)
        }
        updateCandidates()
    }

    private fun handleManualSpace(connection: InputConnection) {
        cancelFlashIfNeeded(connection)
        val now = System.currentTimeMillis()
        if (autoSpace && hasTrailingAutoSpace && charBeforeCursor(connection) == ' ') {
            hasTrailingAutoSpace = false
            manualShiftOverride = false
            if (smartSpaceFix) {
                connection.commitText(" ", 1)
                flashSpaceActive = true
                flashToken++
                val token = flashToken
                val task = Runnable {
                    if (token == flashToken && flashSpaceActive) {
                        flashSpaceActive = false
                        val c = host.inputConnection()
                        if (c != null && charBeforeCursor(c) == ' ') {
                            c.deleteSurroundingText(1, 0)
                        }
                        lastSpaceTime = System.currentTimeMillis()
                        refreshAutoCap(c)
                    }
                }
                flashRollbackRunnable = task
                mainHandler.postDelayed(task, FLASH_ROLLBACK_MS)
                return
            }
            lastSpaceTime = now
            refreshAutoCap(connection)
            return
        }

        if (doubleSpacePeriod && now - lastSpaceTime in 1..350 && charBeforeCursor(connection) == ' ') {
            val before2 = connection.getTextBeforeCursor(2, 0)
            if (before2 != null && before2.length == 2 && !before2[0].isWhitespace() && before2[0].toString() !in SENTENCE_END) {
                connection.deleteSurroundingText(1, 0)
                connection.commitText(". ", 1)
                hasTrailingAutoSpace = true
                sentenceStart = true
                manualShiftOverride = false
                lastSpaceTime = 0L
                refreshAutoCap(connection)
                return
            }
        }

        connection.commitText(" ", 1)
        hasTrailingAutoSpace = false
        manualShiftOverride = false
        lastSpaceTime = now
        refreshAutoCap(connection)
    }

    fun punctuation(text: String, sentenceEnding: Boolean) {
        val connection = host.inputConnection() ?: return
        cancelFlashIfNeeded(connection)
        if (buffer.isNotEmpty()) commitWord(connection, withAutoSpace = false)

        if (text.isNotEmpty() && text[0] in SWALLOW_BEFORE) {
            if (autoSpace && hasTrailingAutoSpace && charBeforeCursor(connection) == ' ') {
                connection.deleteSurroundingText(1, 0)
            }
            if (autoSpace && text[0] in SPACE_AFTER && !isDecimalOrTime(connection, text[0])) {
                connection.commitText("$text ", 1)
                hasTrailingAutoSpace = true
            } else {
                connection.commitText(text, 1)
                hasTrailingAutoSpace = false
            }
        } else {
            connection.commitText(text, 1)
            hasTrailingAutoSpace = false
        }

        manualShiftOverride = false
        if (sentenceEnding) {
            sentenceStart = true
            if (autoCapitalize && script != Script.UEY) armShift()
        } else {
            refreshAutoCap(connection)
        }
        updateCandidates()
    }

    fun commitRaw(text: String) {
        val connection = host.inputConnection() ?: return
        cancelFlashIfNeeded(connection)
        if (buffer.isNotEmpty()) commitWord(connection, withAutoSpace = false)
        hasTrailingAutoSpace = false
        manualShiftOverride = false
        connection.commitText(text, 1)
        updateCandidates()
    }

    fun enter() {
        val connection = host.inputConnection() ?: return
        cancelFlashIfNeeded(connection)
        if (buffer.isNotEmpty()) commitWord(connection, withAutoSpace = false)
        hasTrailingAutoSpace = false
        manualShiftOverride = false
        sentenceStart = true
        if (autoCapitalize && script != Script.UEY) armShift()
        updateCandidates()
    }

    fun backspace() {
        val connection = host.inputConnection() ?: return
        cancelFlashIfNeeded(connection)
        if (buffer.isNotEmpty()) {
            buffer.deleteCharAt(buffer.length - 1)
            connection.setComposingText(buffer, 1)
            if (buffer.isEmpty()) {
                wordCap = false
                manualShiftOverride = false
                refreshAutoCap(connection)
            }
        } else {
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
            manualShiftOverride = false
            refreshAutoCap(connection)
        }
        hasTrailingAutoSpace = false
        updateCandidates()
    }

    fun clearComposingOrDeleteWord() {
        val connection = host.inputConnection() ?: return
        cancelFlashIfNeeded(connection)
        if (buffer.isNotEmpty()) {
            buffer.clear()
            connection.setComposingText("", 1)
            wordCap = false
            manualShiftOverride = false
            refreshAutoCap(connection)
            updateCandidates()
        } else {
            val before = connection.getTextBeforeCursor(32, 0) ?: return
            var deleteCount = 0
            var i = before.length - 1
            while (i >= 0 && before[i].isWhitespace()) {
                deleteCount++
                i--
            }
            while (i >= 0 && !before[i].isWhitespace()) {
                deleteCount++
                i--
            }
            if (deleteCount > 0) {
                connection.deleteSurroundingText(deleteCount, 0)
            }
            manualShiftOverride = false
            refreshAutoCap(connection)
        }
        hasTrailingAutoSpace = false
    }

    /** Ensure one leading space when committing a predicted next word from IDLE state. */
    fun ensureLeadingSpaceForIdle() {
        val connection = host.inputConnection() ?: return
        cancelFlashIfNeeded(connection)
        if (!autoSpace || buffer.isNotEmpty()) return
        val ch = charBeforeCursor(connection)
        if (ch != null && !ch.isWhitespace() && ch !in OPENING_WRAPPERS) {
            connection.commitText(" ", 1)
        }
    }

    /** Check the character BEFORE the active composing buffer to decide if a leading space is needed. */
    private fun needsLeadingSpaceBeforeComposing(connection: InputConnection): Boolean {
        if (!autoSpace) return false
        val len = buffer.length
        val beforeAll = connection.getTextBeforeCursor(len + 1, 0) ?: return false
        if (beforeAll.length <= len) return false
        val beforeWord = beforeAll[beforeAll.length - len - 1]
        return !beforeWord.isWhitespace() && beforeWord !in OPENING_WRAPPERS
    }

    fun commitCandidate(candidate: Candidate) {
        val connection = host.inputConnection() ?: return
        cancelFlashIfNeeded(connection)
        val out = candidate.commit
        val leading = if (needsLeadingSpaceBeforeComposing(connection)) " " else ""
        val trailing = if (autoSpace && !out.endsWith(" ")) " " else ""
        buffer.clear()
        connection.commitText("$leading$out$trailing", 1)
        hasTrailingAutoSpace = trailing == " "
        learnWord(out)
        host.onWordCommitted(out)
        wordCap = false
        shiftArmed = false
        manualShiftOverride = false
        sentenceStart = false
        host.onShiftChanged(capsLock)
        updateCandidates()
    }

    fun reset() {
        cancelFlashTimerOnly()
        flashSpaceActive = false
        buffer.clear()
        hasTrailingAutoSpace = false
        sentenceStart = true
        capsLock = false
        shiftArmed = false
        wordCap = false
        manualShiftOverride = false
        host.onCandidatesChanged(emptyList())
    }

    fun hasComposing(): Boolean = buffer.isNotEmpty()

    fun currentRaw(): String = buffer.toString()

    fun commitPending() {
        val connection = host.inputConnection() ?: return
        cancelFlashIfNeeded(connection)
        if (buffer.isNotEmpty()) commitWord(connection, withAutoSpace = false)
        updateCandidates()
    }

    private fun commitWord(connection: InputConnection, withAutoSpace: Boolean) {
        if (buffer.isEmpty()) return
        val word = buffer.toString()
        val leading = if (needsLeadingSpaceBeforeComposing(connection)) " " else ""
        val trailing = if (withAutoSpace) " " else ""
        buffer.clear()
        connection.commitText("$leading$word$trailing", 1)
        hasTrailingAutoSpace = withAutoSpace
        learnWord(word)
        host.onWordCommitted(word)
        wordCap = false
        shiftArmed = false
        manualShiftOverride = false
        host.onShiftChanged(capsLock)
    }

    private fun learnWord(raw: String) {
        if (!rememberWords) return
        val uey = if (script == Script.ULY) Transliterator.toUyghur(raw) else raw
        dictionary.learn(uey)
    }

    private fun cancelFlashTimerOnly() {
        flashRollbackRunnable?.let { mainHandler.removeCallbacks(it) }
        flashRollbackRunnable = null
    }

    private fun cancelFlashIfNeeded(connection: InputConnection?) {
        cancelFlashTimerOnly()
        if (!flashSpaceActive) return
        flashSpaceActive = false
        if (connection != null && charBeforeCursor(connection) == ' ') {
            connection.deleteSurroundingText(1, 0)
        }
    }

    private fun isDecimalOrTime(connection: InputConnection, ch: Char): Boolean {
        if (ch != '.' && ch != ':') return false
        val prev = charBeforeCursor(connection)
        return prev != null && prev.isDigit()
    }

    private fun isSentenceStart(connection: InputConnection?): Boolean {
        if (connection == null) return true
        val before = connection.getTextBeforeCursor(64, 0) ?: return true
        if (before.isEmpty()) return true
        var i = before.length - 1
        var sawWhitespace = false
        while (i >= 0) {
            val c = before[i]
            if (c == '\n' || c == '\r') return true
            if (c == ' ' || c == '\t') {
                sawWhitespace = true
                i--
                continue
            }
            break
        }
        if (i < 0) return true
        while (i >= 0 && before[i] in IGNORABLE_CLOSERS) i--
        if (i < 0) return true
        val anchor = before[i].toString()
        if (anchor !in SENTENCE_END) return false
        if (anchor == "." && !sawWhitespace) return false
        return true
    }

    private fun charBeforeCursor(connection: InputConnection): Char? =
        connection.getTextBeforeCursor(1, 0)?.lastOrNull()

    private fun capitalizeFirst(s: String): String =
        if (s.isEmpty()) s else s.substring(0, 1).uppercase(Locale.ROOT) + s.substring(1)

    private fun applyCase(s: String): String = when {
        script == Script.UEY -> s
        capsLock -> s.uppercase(Locale.ROOT)
        wordCap -> capitalizeFirst(s)
        else -> s
    }

    private fun updateCandidates() {
        if (script == Script.WESTERN || buffer.isEmpty()) {
            host.onCandidatesChanged(emptyList())
            return
        }
        val ueyPrefix = if (script == Script.ULY) {
            Transliterator.toUyghur(buffer.toString())
        } else {
            buffer.toString()
        }
        val ctxWords = contextWordsProvider?.invoke().orEmpty()
        val ctxBoost = dictionary.contextBoostSet(ctxWords)
        val rawFound = dictionary.candidates(
            prefix = ueyPrefix,
            fuzzy = script == Script.ULY,
            limit = 16,
            contextBoost = ctxBoost,
        )
        val found = if (rawFound.size > 1 && KenLmScorer.isReady()) {
            rawFound.sortedByDescending { candidate ->
                val exactBoost = if (candidate == ueyPrefix) 100f else 0f
                val phraseBoost = if (candidate in ctxBoost) 40f else 0f
                exactBoost + phraseBoost + KenLmScorer.score(candidate)
            }
        } else {
            rawFound
        }
        val corrections = if (found.isEmpty() && autoCorrect) dictionary.corrections(ueyPrefix, limit = 6) else emptyList()
        val items = (found + corrections).map { word ->
            if (script == Script.ULY) {
                val disp = applyCase(Transliterator.toLatin(word))
                Candidate(disp, disp)
            } else {
                Candidate(word, word)
            }
        }
        host.onCandidatesChanged(items)
    }

    companion object {
        private const val FLASH_ROLLBACK_MS = 75L

        val UEY_VOWELS: Set<Char> = setOf('ا', 'ە', 'ى', 'و', 'ۇ', 'ۆ', 'ۈ', 'ې')

        fun isUyghurLetter(ch: Char): Boolean {
            if (ch == 'ئ' || ch in UEY_VOWELS) return true
            return ch in setOf(
                'ب', 'پ', 'ت', 'ج', 'چ', 'خ', 'د', 'ر', 'ز', 'ژ',
                'س', 'ش', 'غ', 'ف', 'ق', 'ك', 'گ', 'ڭ', 'ل', 'م',
                'ن', 'ھ', 'ۋ', 'ي',
            )
        }

        val SWALLOW_BEFORE: Set<Char> = setOf(
            '،', '؛', '؟', '۔',
            ',', '.', '!', '?', ';', ':', '…', '"', '\'', ')', ']', '}', '»',
            '、', '。', '，', '．', '？', '！', '：', '；', '」', '』', '）', '》', '〉',
        )

        val SPACE_AFTER: Set<Char> = setOf(
            '،', '؛', '؟', '۔',
            ',', '.', '!', '?', ';', ':', '…', ')', ']', '}', '»',
            '、', '。', '，', '．', '？', '！', '：', '；', '」', '』', '）', '》', '〉',
        )

        private val OPENING_WRAPPERS: Set<Char> = setOf('(', '[', '{', '«', '‹', '“', '‘', '"', '\'')
        private val IGNORABLE_CLOSERS: Set<Char> = setOf('"', '\'', '”', '’', ')', ']', '}', '»', '›')
        private val SENTENCE_END: Set<String> = setOf("۔", "؟", "!", "?", ".", "。", "！", "？", "…")
    }
}
