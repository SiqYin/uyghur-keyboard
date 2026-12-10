package com.siqyin.uyghurkeyboard.engine

import android.view.inputmethod.InputConnection

/** One candidate row item: what is shown and what is committed. */
data class Candidate(val display: String, val commit: String)

/**
 * Input rules shared by the Uyghur (UEY / ULY) and Western keyboards.
 *
 * Auto-space model:
 *  - after committing a word, no space is written yet; a "pending" flag is set;
 *  - the next letter inserts one space first, so punctuation can stay attached;
 *  - punctuation commits directly, consuming the pending space;
 *  - pressing space with a pending space clears it (no double space), and a
 *    second press writes a real space.
 */
class InputLogic(
    private val dictionary: UyghurDictionary,
    private val host: Host,
) {

    interface Host {
        fun inputConnection(): InputConnection?
        fun onCandidatesChanged(items: List<Candidate>)
        fun onShiftChanged(shifted: Boolean)
    }

    enum class Script { UEY, ULY, WESTERN }

    var script: Script = Script.UEY
    var autoSpace: Boolean = true
    var autoCapitalize: Boolean = true

    private val buffer = StringBuilder()
    private var pendingAutoSpace = false
    private var sentenceStart = true
    private var shifted = false

    fun setShift(value: Boolean) {
        shifted = value
        host.onShiftChanged(value)
    }

    fun isShifted(): Boolean = shifted

    fun typeLetter(raw: String) {
        val connection = host.inputConnection() ?: return
        if (autoSpace && pendingAutoSpace && buffer.isEmpty()) {
            connection.commitText(" ", 1)
            pendingAutoSpace = false
        }
        var text = raw
        if (script != Script.UEY && ((autoCapitalize && sentenceStart) || shifted)) {
            text = raw.uppercase()
        }
        buffer.append(text)
        sentenceStart = false
        connection.setComposingText(buffer, 1)
        updateCandidates()
    }

    fun space() {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) {
            commitWord(connection)
            pendingAutoSpace = true
        } else if (pendingAutoSpace) {
            connection.commitText(" ", 1)
            pendingAutoSpace = false
        } else {
            connection.commitText(" ", 1)
        }
        updateCandidates()
    }

    fun punctuation(text: String, sentenceEnding: Boolean) {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) commitWord(connection)
        pendingAutoSpace = false
        connection.commitText(text, 1)
        if (sentenceEnding) sentenceStart = true
        updateCandidates()
    }

    fun commitRaw(text: String) {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) commitWord(connection)
        pendingAutoSpace = false
        connection.commitText(text, 1)
        updateCandidates()
    }

    fun enter() {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) commitWord(connection)
        pendingAutoSpace = false
        updateCandidates()
    }

    fun backspace() {
        val connection = host.inputConnection() ?: return
        if (buffer.isNotEmpty()) {
            buffer.deleteCharAt(buffer.length - 1)
            if (buffer.isEmpty()) {
                connection.setComposingText("", 1)
            } else {
                connection.setComposingText(buffer, 1)
            }
        } else {
            connection.deleteSurroundingText(1, 0)
        }
        updateCandidates()
    }

    fun commitCandidate(candidate: Candidate) {
        val connection = host.inputConnection() ?: return
        buffer.clear()
        connection.commitText(candidate.commit, 1)
        dictionary.learn(candidate.commit)
        pendingAutoSpace = true
        updateCandidates()
    }

    fun reset() {
        buffer.clear()
        pendingAutoSpace = false
        sentenceStart = true
        shifted = false
        host.onCandidatesChanged(emptyList())
    }

    private fun commitWord(connection: InputConnection) {
        if (buffer.isEmpty()) return
        val word = buffer.toString()
        connection.commitText(word, 1)
        dictionary.learn(word)
        buffer.clear()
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
        val found = dictionary.candidates(ueyPrefix)
        val corrections = if (found.isEmpty()) dictionary.corrections(ueyPrefix) else emptyList()
        val items = (found + corrections).map { word ->
            if (script == Script.ULY) {
                val latin = Transliterator.toLatin(word)
                Candidate(latin, latin)
            } else {
                Candidate(word, word)
            }
        }
        host.onCandidatesChanged(items)
    }
}