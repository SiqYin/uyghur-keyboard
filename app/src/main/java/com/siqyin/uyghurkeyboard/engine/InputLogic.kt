package com.siqyin.uyghurkeyboard.engine

import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import java.util.Locale

/** One candidate row item: what is shown and what is committed. */
data class Candidate(val display: String, val commit: String)

/**
 * Input rules shared by the Uyghur (UEY / ULY) and Western keyboards.
 *
 * Auto-space model (aligned with the Kaitoosei keyboard's 1.0.2–1.0.4 behaviour):
 *  - committing a word immediately writes the word plus one trailing space, so the
 *    caret sits after a real space and a following punctuation mark can eat it;
 *  - the first manual space right after an auto-space is swallowed (it would only
 *    duplicate the auto-space that is already there); the second and later presses
 *    write real spaces;
 *  - punctuation first swallows a preceding auto-space, then commits itself; sentence
 *    punctuation (， 。 ! ? etc.) re-arms sentence-start so the next word re-capitalises.
 *
 * Latin (ULY / Western) also gets sentence-start capitalisation, including the
 * Uyghur variant letters ë ö ü (ë -> Ë, ö -> Ö, ü -> Ü via Unicode title-case).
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
    var autoSpace: Boolean = true
    var autoCapitalize: Boolean = true
    var autoCorrect: Boolean = true
    var rememberWords: Boolean = true

    private val buffer = StringBuilder()
    private var hasTrailingAutoSpace = false
    private var sentenceStart = true
    var capsLock = false
        private set
    private var shiftArmed = false
    private var wordCap = false
    private var lastSpaceTime = 0L

    fun isShifted(): Boolean = capsLock || shiftArmed
    fun isCapsLock(): Boolean = capsLock

    /** Single shift: one-shot capital for the next word's first letter (toggles). */
    fun toggleShift() {
        if (capsLock) {
            capsLock = false
            shiftArmed = false
        } else {
            shiftArmed = !shiftArmed
        }
        host.onShiftChanged(isShifted())
    }

    fun setCapsLock(value: Boolean) {
        capsLock = value
        if (value) shiftArmed = false
        host.onShiftChanged(isShifted())
    }

    /** Auto-capitalise: arm a one-shot capital (first letter of next word) without toggling. */
    fun armShift() {
        if (!capsLock) {
            shiftArmed = true
            host.onShiftChanged(true)
        }
    }

    fun clearShift() {
        shiftArmed = false
        host.onShiftChanged(capsLock)
    }

    fun typeLetter(raw: String) {
        val connection = host.inputConnection() ?: return
        val atStart = buffer.isEmpty()
        if (atStart) wordCap = script != Script.UEY && (capsLock || shiftArmed)
        val upper = script != Script.UEY && (capsLock || (atStart && shiftArmed))
        val text = if (upper) raw.uppercase(Locale.ROOT) else raw
        buffer.append(text)
        if (shiftArmed) {
            shiftArmed = false
            host.onShiftChanged(capsLock)
        }
        connection.setComposingText(buffer, 1)
        updateCandidates()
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

    /**
     * First manual space directly after an active auto-space is swallowed (prevents a
     * stray double space from a double-tap); later presses commit a real space.
     */
    private fun handleManualSpace(connection: InputConnection) {
        val now = System.currentTimeMillis()
        if (autoSpace && hasTrailingAutoSpace && charBeforeCursor(connection) == ' ') {
            hasTrailingAutoSpace = false
            lastSpaceTime = now
            return
        }
        if (now - lastSpaceTime in 1..350 && charBeforeCursor(connection) == ' ') {
            // Double space -> sentence period (common IME behaviour).
            connection.deleteSurroundingText(1, 0)
            connection.commitText(". ", 1)
            hasTrailingAutoSpace = true
            sentenceStart = true
            lastSpaceTime = 0L
            return
        }
        connection.commitText(" ", 1)
        hasTrailingAutoSpace = false
        lastSpaceTime = 0L
    }

    fun punctuation(text: String, sentenceEnding: Boolean) {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) commitWord(connection, withAutoSpace = false)
        if (text.isNotEmpty() && text[0] in SWALLOW_BEFORE) {
            // Eat a preceding auto-space so no gap appears before the punctuation.
            if (autoSpace && hasTrailingAutoSpace && charBeforeCursor(connection) == ' ') {
                connection.deleteSurroundingText(1, 0)
            }
            if (autoSpace && text[0] in SPACE_AFTER) {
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
        if (sentenceEnding) {
            sentenceStart = true
            if (autoCapitalize) armShift()
        }
        updateCandidates()
    }

    fun commitRaw(text: String) {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) commitWord(connection, withAutoSpace = false)
        hasTrailingAutoSpace = false
        connection.commitText(text, 1)
        updateCandidates()
    }

    fun enter() {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) commitWord(connection, withAutoSpace = false)
        hasTrailingAutoSpace = false
        sentenceStart = true
        if (autoCapitalize) armShift()
        updateCandidates()
    }

    fun backspace() {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) {
            buffer.deleteCharAt(buffer.length - 1)
            connection.setComposingText(buffer, 1)
            if (buffer.isEmpty()) wordCap = false
        } else {
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        }
        hasTrailingAutoSpace = false
        updateCandidates()
    }

    /** If the caret is glued to a non-space character, insert one space first so a word/
     *  prediction is never concatenated to the previous text. */
    fun ensureLeadingSpace() {
        val connection = host.inputConnection() ?: return
        if (!autoSpace) return
        val before = connection.getTextBeforeCursor(1, 0)
        if (!before.isNullOrEmpty() && before[0] != ' ' && before[0] != '\n') {
            connection.commitText(" ", 1)
        }
    }

    fun commitCandidate(candidate: Candidate) {
        val connection = host.inputConnection() ?: return
        ensureLeadingSpace()
        val original = candidate.commit
        val out = original
        buffer.clear()
        if (autoSpace && !out.endsWith(" ")) {
            connection.commitText("$out ", 1)
            hasTrailingAutoSpace = true
        } else {
            connection.commitText(out, 1)
            hasTrailingAutoSpace = false
        }
        learnWord(original)
        host.onWordCommitted(original)
        wordCap = false
        shiftArmed = false
        sentenceStart = false
        updateCandidates()
    }

    fun reset() {
        buffer.clear()
        hasTrailingAutoSpace = false
        sentenceStart = true
        capsLock = false
        shiftArmed = false
        wordCap = false
        host.onCandidatesChanged(emptyList())
    }

    fun hasComposing(): Boolean = buffer.isNotEmpty()

    fun currentRaw(): String = buffer.toString()

    /** Commit the in-progress word without auto space (used when leaving the letters page). */
    fun commitPending() {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) commitWord(connection, withAutoSpace = false)
        updateCandidates()
    }

    private fun commitWord(connection: InputConnection, withAutoSpace: Boolean) {
        if (buffer.isEmpty()) return
        val word = buffer.toString()
        if (withAutoSpace) {
            connection.commitText("$word ", 1)
            hasTrailingAutoSpace = true
        } else {
            connection.commitText(word, 1)
            hasTrailingAutoSpace = false
        }
        learnWord(word)
        host.onWordCommitted(word)
        buffer.clear()
        wordCap = false
        shiftArmed = false
    }

    /** Remember a committed word in the user dictionary, always stored as UEY so it is
     *  reachable from both the traditional and the Latin keyboard. */
    private fun learnWord(raw: String) {
        if (!rememberWords) return
        val uey = if (script == Script.ULY) Transliterator.toUyghur(raw) else raw
        dictionary.learn(uey)
    }

    private fun charBeforeCursor(connection: InputConnection): Char? =
        connection.getTextBeforeCursor(1, 0)?.lastOrNull()

    private fun capitalizeFirst(s: String): String =
        if (s.isEmpty()) s else s.substring(0, 1).uppercase(Locale.ROOT) + s.substring(1)

    /** Case a Latin candidate for display: Caps Lock => ALL CAPS; word started with a
     *  capital (auto-cap / one-shot shift) => only the first letter capitalised. */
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
        val rawFound = dictionary.candidates(ueyPrefix, fuzzy = script == Script.ULY, limit = 12)
        val found = if (rawFound.size > 1 && KenLmScorer.isReady()) {
            rawFound.sortedByDescending { KenLmScorer.score(it) }
        } else {
            rawFound
        }
        val corrections = if (found.isEmpty() && autoCorrect) dictionary.corrections(ueyPrefix) else emptyList()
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
        /** Punctuation that eats a preceding auto-space before being committed. */
        val SWALLOW_BEFORE: Set<Char> = setOf(
            '،', '؛', '؟', '۔',
            ',', '.', '!', '?', ';', ':', '…', '"', '\'', ')', ']', '}', '»',
            '、', '。', '，', '．', '？', '！', '：', '；', '」', '』', '）', '》', '〉',
        )

        /** Punctuation that also re-arms an auto-space after itself. */
        val SPACE_AFTER: Set<Char> = setOf(
            '،', '؛', '؟', '۔',
            ',', '.', '!', '?', ';', ':', '…', ')', ']', '}', '»',
            '、', '。', '，', '．', '？', '！', '：', '；', '」', '』', '）', '》', '〉',
        )
    }
}