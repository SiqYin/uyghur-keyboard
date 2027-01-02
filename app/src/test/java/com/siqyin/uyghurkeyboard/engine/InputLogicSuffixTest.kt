package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.view.inputmethod.InputConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

class InputLogicSuffixTest {

    /** Minimal InputConnection backed by one text buffer with an optional composing span. */
    private class FakeEditor(initial: String = "") {
        val text = StringBuilder(initial)
        var cursor: Int = initial.length
        var compStart: Int = -1
        var compEnd: Int = -1

        val connection: InputConnection = Proxy.newProxyInstance(
            InputConnection::class.java.classLoader,
            arrayOf(InputConnection::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getTextBeforeCursor" -> {
                    val n = args[0] as Int
                    val from = maxOf(0, cursor - n)
                    text.substring(from, cursor)
                }
                "getTextAfterCursor" -> ""
                "getSelectedText" -> ""
                "setComposingText" -> {
                    val cs = (args[0] as CharSequence).toString()
                    replaceRange(cs)
                    true
                }
                "commitText" -> {
                    val cs = (args[0] as CharSequence).toString()
                    replaceRange(cs)
                    compStart = -1
                    compEnd = -1
                    true
                }
                "deleteSurroundingText" -> {
                    val left = args[0] as Int
                    val right = args[1] as Int
                    val dStart = maxOf(0, cursor - left)
                    val dEnd = minOf(text.length, cursor + right)
                    text.delete(dStart, dEnd)
                    cursor = dStart
                    compStart = -1
                    compEnd = -1
                    true
                }
                "beginBatchEdit", "endBatchEdit", "finishComposingText", "clearMetaKeyStates" -> true
                "sendKeyEvent", "performEditorAction", "performContextMenuAction", "reportFullscreenMode" -> true
                else -> defaultFor(method.returnType)
            }
        } as InputConnection

        private fun replaceRange(s: String) {
            val start = if (compStart >= 0) compStart else cursor
            val end = if (compEnd >= 0) compEnd else cursor
            text.replace(start, end, s)
            cursor = start + s.length
            compStart = cursor - s.length
            compEnd = cursor
        }

        private fun defaultFor(t: Class<*>): Any? = when (t) {
            java.lang.Boolean.TYPE -> false
            java.lang.Integer.TYPE -> 0
            java.lang.Long.TYPE -> 0L
            java.lang.Float.TYPE -> 0f
            CharSequence::class.java -> ""
            else -> null
        }
    }

    private class FakeHost(private val editor: FakeEditor) : InputLogic.Host {
        var lastCandidates: List<Candidate> = emptyList()
        val committedWords = mutableListOf<String>()

        override fun inputConnection(): InputConnection = editor.connection
        override fun onCandidatesChanged(items: List<Candidate>) { lastCandidates = items }
        override fun onShiftChanged(shifted: Boolean) {}
        override fun onWordCommitted(word: String) { committedWords.add(word) }
        override fun onTextDeletedWhileIdle() {}
    }

    private fun makeDictionary(): UyghurDictionary {
        val editorProxy = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java),
        ) { proxy, method, _ ->
            when (method.name) {
                "apply" -> null
                "commit" -> true
                else -> proxy
            }
        }
        val spFull = Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "edit" -> editorProxy
                "getAll" -> emptyMap<String, Any>()
                else -> defaultFor(method.returnType)
            }
        } as SharedPreferences

        val ctx = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = spFull
        }
        val dict = UyghurDictionary(ctx)
        // Inject a small pre-sorted bundled snapshot for normal candidate coexistence checks.
        val words = linkedMapOf("بۇلاق" to 50, "بۇلاقلىق" to 20, "بالا" to 100, "بالالار" to 30)
        val byInitial = HashMap<Char, List<String>>()
        words.keys.forEach { w -> byInitial[w[0]] = (byInitial[w[0]] ?: emptyList()) + w }
        val byPrefix2 = HashMap<String, List<String>>()
        words.keys.forEach { w -> if (w.length >= 2) byPrefix2[w.substring(0, 2)] = listOf(w) }
        val cls = Class.forName("com.siqyin.uyghurkeyboard.engine.UyghurDictionary\$Snapshot")
        val ctor = cls.declaredConstructors.first()
        ctor.isAccessible = true
        val snap = ctor.newInstance(
            HashMap(words),
            byInitial,
            byPrefix2,
            HashMap<String, List<String>>(),
            words.keys.toList(),
            HashMap<String, List<String>>(),
            HashMap<String, List<String>>(),
        )
        // Wait for async bundled loader to finish before replacing snapshot deterministically.
        val loaderField = UyghurDictionary::class.java.getDeclaredField("loader")
        loaderField.isAccessible = true
        val exec = loaderField.get(dict) as java.util.concurrent.ExecutorService
        exec.submit(Runnable {}).get(10, java.util.concurrent.TimeUnit.SECONDS)
        val field = UyghurDictionary::class.java.getDeclaredField("snapshot")
        field.isAccessible = true
        field.set(dict, snap)
        return dict
    }

    private fun defaultFor(t: Class<*>): Any? = when (t) {
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        else -> null
    }

    @Test
    fun ueyTypingShowsNormalWordsAndDashSuffixedCandidatesTogether() {
        val editor = FakeEditor()
        val host = FakeHost(editor)
        val logic = InputLogic(makeDictionary(), host).apply {
            script = InputLogic.Script.UEY
            fastUyghur = false
            autoSpace = true
        }
        for (ch in listOf("ب", "ۇ", "ل", "ا", "ق")) logic.typeLetter(ch)
        assertEquals("بۇلاق", logic.currentRaw())
        assertTrue(editor.text.toString() == "بۇلاق")

        val normal = host.lastCandidates.filter { !it.isSuffix }
        val suffixes = host.lastCandidates.filter { it.isSuffix }
        assertTrue("Expected normal candidates, got ${host.lastCandidates}", normal.isNotEmpty())
        assertTrue("Expected suffix candidates, got ${host.lastCandidates}", suffixes.isNotEmpty())
        assertTrue(normal.none { it.display.startsWith("-") })
        assertTrue(suffixes.all { it.display.startsWith("-") })

        val qi = suffixes.firstOrNull { it.suffixRuleId == "rel_qi" }
        assertNotNull("Expected -qi in $suffixes", qi)
        assertEquals("-قى", qi!!.display)
        assertEquals("بۇلىقى", qi.commit)

        logic.commitCandidate(qi)
        assertEquals("بۇلىقى ", editor.text.toString())
        assertFalse(logic.hasComposing())
        assertTrue(host.lastCandidates.isEmpty())
    }

    @Test
    fun ulyTypingBulaqAndPickingDashQiCommitsBuliqi() {
        val editor = FakeEditor()
        val host = FakeHost(editor)
        val logic = InputLogic(makeDictionary(), host).apply {
            script = InputLogic.Script.ULY
            autoSpace = true
        }
        for (ch in listOf("b", "u", "l", "a", "q")) logic.typeLetter(ch)
        val suffixes = host.lastCandidates.filter { it.isSuffix }
        val qi = suffixes.firstOrNull { it.suffixRuleId == "rel_qi" }
        assertNotNull("Expected -qi in ULY suffixes: $suffixes", qi)
        assertEquals("-qi", qi!!.display)
        assertEquals("buliqi", qi.commit)
        assertTrue(suffixes.all { it.display.startsWith("-") })

        logic.commitCandidate(qi)
        assertEquals("buliqi ", editor.text.toString())
    }

    @Test
    fun idleSuffixReplacesAlreadyCommittedWordOnScreen() {
        // Scenario from the request: word bulaq already committed to screen, then -qi chosen.
        val editor = FakeEditor("bulaq ")
        val host = FakeHost(editor)
        val logic = InputLogic(makeDictionary(), host).apply {
            script = InputLogic.Script.ULY
            autoSpace = true
        }
        val sug = UyghurSuffixes.inflectByRule("بۇلاق", "rel_qi")!!
        val item = Candidate("-qi", "buliqi", isSuffix = true, suffixRuleId = sug.ruleId)
        logic.commitCandidate(item)
        assertEquals("buliqi ", editor.text.toString())
        assertFalse(logic.hasComposing())

        // Chain another suffix on the inflected word: -gha (dative after vowel i)
        val sug2 = UyghurSuffixes.inflectByRule("بۇلىقى", "dat")!!
        val item2 = Candidate("-" + Transliterator.toLatin(sug2.suffixUey), "buliqi", isSuffix = true, suffixRuleId = "dat")
        logic.commitCandidate(item2)
        assertEquals(Transliterator.toLatin(sug2.inflectedUey) + " ", editor.text.toString())
    }

    @Test
    fun idleSuffixPreservesSentenceInitialCapitalAndAvoidsPunctuation() {
        val editor = FakeEditor("Bulaq ")
        val logic = InputLogic(makeDictionary(), FakeHost(editor)).apply {
            script = InputLogic.Script.ULY
        }
        logic.commitCandidate(Candidate("-qi", "buliqi", true, "rel_qi"))
        assertEquals("Buliqi ", editor.text.toString())

        val punctEditor = FakeEditor("bulaq, ")
        val punctLogic = InputLogic(makeDictionary(), FakeHost(punctEditor)).apply {
            script = InputLogic.Script.ULY
        }
        punctLogic.commitCandidate(Candidate("-qi", "buliqi", true, "rel_qi"))
        assertEquals("bulaq, ", punctEditor.text.toString())
    }

    @Test
    fun suffixToggleOffDisablesSuffixCandidates() {
        val editor = FakeEditor()
        val host = FakeHost(editor)
        val logic = InputLogic(makeDictionary(), host).apply {
            script = InputLogic.Script.ULY
            suffixSuggestion = false
        }
        for (ch in listOf("b", "u", "l", "a", "q")) logic.typeLetter(ch)
        assertTrue(host.lastCandidates.none { it.isSuffix })
    }

    @Test
    fun ulyShiftAppliesCaseToInflectedSuffixCommit() {
        val editor = FakeEditor()
        val host = FakeHost(editor)
        val logic = InputLogic(makeDictionary(), host).apply {
            script = InputLogic.Script.ULY
            autoSpace = false
        }
        logic.toggleShift()
        for (ch in listOf("b", "u", "l", "a", "q")) logic.typeLetter(ch)
        val qi = host.lastCandidates.first { it.isSuffix && it.suffixRuleId == "rel_qi" }
        assertEquals("Buliqi", qi.commit)
        logic.commitCandidate(qi)
        assertEquals("Buliqi", editor.text.toString())
    }
}
