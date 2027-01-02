package com.siqyin.uyghurkeyboard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UyghurSuffixesTest {

    private val freqMap: Map<String, Int> by lazy {
        val candidates = listOf(
            File("src/main/assets/dict/ug.txt"),
            File("app/src/main/assets/dict/ug.txt"),
        )
        val f = candidates.first { it.exists() }
        val map = HashMap<String, Int>(240_000)
        f.bufferedReader().forEachLine { line ->
            val tab = line.indexOf('\t')
            if (tab > 0) {
                map[line.substring(0, tab)] = line.substring(tab + 1).toIntOrNull() ?: 1
            }
        }
        map
    }

    private val freq: (String) -> Int = { freqMap[it] ?: 0 }

    @Test
    fun userExample_bulaq_plus_qi_becomes_buliqi_in_UEY_and_ULY() {
        val direct = UyghurSuffixes.inflectByRule("بۇلاق", "rel_qi", freq)
        assertNotNull(direct)
        assertEquals("قى", direct!!.suffixUey)
        assertEquals("بۇلىقى", direct.inflectedUey)
        assertEquals("qi", Transliterator.toLatin(direct.suffixUey))
        assertEquals("buliqi", Transliterator.toLatin(direct.inflectedUey))

        // Must also appear in top suggested suffixes for bulaq.
        val suggestions = UyghurSuffixes.suggest("بۇلاق", limit = 6, freq = freq)
        val qi = suggestions.firstOrNull { it.suffixUey == "قى" }
        assertNotNull("Expected -qi among suggestions for بۇلاق, got: $suggestions", qi)
        assertEquals("بۇلىقى", qi!!.inflectedUey)

        // ULY input conversion path: user types bulaq in ULY.
        assertEquals("بۇلاق", Transliterator.toUyghur("bulaq"))
    }

    @Test
    fun caseSuffixesFollowVowelAndConsonantHarmony() {
        // kitab (back a) -> genitive, acc, dative -qa, locative -ta (devoiced after final b)
        assertEquals("كىتابنىڭ", UyghurSuffixes.inflectByRule("كىتاب", "gen", freq)!!.inflectedUey)
        assertEquals("كىتابنى", UyghurSuffixes.inflectByRule("كىتاب", "acc", freq)!!.inflectedUey)
        assertEquals("كىتابقا", UyghurSuffixes.inflectByRule("كىتاب", "dat", freq)!!.inflectedUey)
        assertEquals("كىتابتا", UyghurSuffixes.inflectByRule("كىتاب", "loc", freq)!!.inflectedUey)
        assertEquals("كىتابتىن", UyghurSuffixes.inflectByRule("كىتاب", "abl", freq)!!.inflectedUey)

        // öy (front rounded) -> locative -de, dative -ge (voiced after glide y)
        assertEquals("ئۆيدە", UyghurSuffixes.inflectByRule("ئۆي", "loc", freq)!!.inflectedUey)
        assertEquals("ئۆيگە", UyghurSuffixes.inflectByRule("ئۆي", "dat", freq)!!.inflectedUey)

        // mektep (front e, final p) -> dative -ke
        assertEquals("مەكتەپكە", UyghurSuffixes.inflectByRule("مەكتەپ", "dat", freq)!!.inflectedUey)

        // tash (back a, voiceless sh) -> plural -lar, locative -ta, dative -qa
        assertEquals("تاشلار", UyghurSuffixes.inflectByRule("تاش", "pl", freq)!!.inflectedUey)
        assertEquals("تاشتا", UyghurSuffixes.inflectByRule("تاش", "loc", freq)!!.inflectedUey)
        assertEquals("تاشقا", UyghurSuffixes.inflectByRule("تاش", "dat", freq)!!.inflectedUey)

        // müshük (front ü, final k) -> plural -ler
        assertEquals("مۈشۈكلەر", UyghurSuffixes.inflectByRule("مۈشۈك", "pl", freq)!!.inflectedUey)
    }

    @Test
    fun possessiveAndVowelFinalRaisingMatchesAttestedForms() {
        assertEquals("بۇلىقى", UyghurSuffixes.inflectByRule("بۇلاق", "poss3", freq)!!.inflectedUey)
        assertEquals("تامىقى", UyghurSuffixes.inflectByRule("تاماق", "poss3", freq)!!.inflectedUey)
        assertEquals("قەلىمىم", UyghurSuffixes.inflectByRule("قەلەم", "poss1sg", freq)!!.inflectedUey)
        assertEquals("قولۇم", UyghurSuffixes.inflectByRule("قول", "poss1sg", freq)!!.inflectedUey)
        assertEquals("كۆزۈم", UyghurSuffixes.inflectByRule("كۆز", "poss1sg", freq)!!.inflectedUey)
        assertEquals("دوستۇم", UyghurSuffixes.inflectByRule("دوست", "poss1sg", freq)!!.inflectedUey)
        assertEquals("ئانام", UyghurSuffixes.inflectByRule("ئانا", "poss1sg", freq)!!.inflectedUey)
        assertEquals("ئانىسى", UyghurSuffixes.inflectByRule("ئانا", "poss3", freq)!!.inflectedUey)
        assertEquals("ئانىنىڭ", UyghurSuffixes.inflectByRule("ئانا", "gen", freq)!!.inflectedUey)
        assertEquals("مەھەللىدە", UyghurSuffixes.inflectByRule("مەھەللە", "loc", freq)!!.inflectedUey)
    }

    @Test
    fun verbalSuffixesProduceRealFormsWhenVerbalEvidenceExists() {
        assertEquals("يېزىپ", UyghurSuffixes.inflectByRule("ياز", "v_conv", freq)!!.inflectedUey)
        assertEquals("يازىدۇ", UyghurSuffixes.inflectByRule("ياز", "v_pres", freq)!!.inflectedUey)
        assertEquals("يازغان", UyghurSuffixes.inflectByRule("ياز", "v_part", freq)!!.inflectedUey)
        assertEquals("كېلىش", UyghurSuffixes.inflectByRule("كەل", "v_nom", freq)!!.inflectedUey)
        assertEquals("كۆرۈش", UyghurSuffixes.inflectByRule("كۆر", "v_nom", freq)!!.inflectedUey)
        assertEquals("قىلىش", UyghurSuffixes.inflectByRule("قىل", "v_nom", freq)!!.inflectedUey)
        assertEquals("چىققان", UyghurSuffixes.inflectByRule("چىق", "v_part", freq)!!.inflectedUey)

        val yazSugs = UyghurSuffixes.suggest("ياز", limit = 6, freq = freq)
        assertTrue("Expected verbal suffixes for verb stem ياز: $yazSugs", yazSugs.any { it.group == UyghurSuffixes.Group.VERB })

        // Pure nominal stem bulaq should not spend slots on unattested verb endings.
        val bulaqSugs = UyghurSuffixes.suggest("بۇلاق", limit = 6, freq = freq)
        assertTrue(bulaqSugs.none { it.group == UyghurSuffixes.Group.VERB })
    }

    @Test
    fun suggestionsAreDiverseNonEmptyAndTransliterationRoundTrips() {
        val sampleStems = listOf(
            "بۇلاق", "بالا", "كىتاب", "قەلەم", "ئۆي", "تاش", "دوست", "كېسەل", "بازار",
            "ياز", "كەل", "كۆر", "بول", "قىل", "يۈر", "تۇر", "كەت", "چىق", "كىر", "بەر",
            "ئال", "بىل", "سۆزلە", "ئوينا", "ئۇيغۇر", "خەنزۇ", "قىز", "يىل", "كۈن", "سائەت",
        ) + freqMap.keys.filter { it.firstOrNull() == 'ئ' || it.firstOrNull() !in setOf('ا', 'ە', 'ى', 'و', 'ۇ', 'ۆ', 'ۈ', 'ې') }.shuffled().take(250)

        for (stem in sampleStems) {
            val sugs = UyghurSuffixes.suggest(stem, limit = 6, freq = freq)
            assertTrue("Expected suffix suggestions for $stem", sugs.isNotEmpty())
            val words = sugs.map { it.inflectedUey }
            assertEquals("Duplicate inflected outputs for $stem: $sugs", words.size, words.toSet().size)
            for (s in sugs) {
                assertTrue(UyghurSuffixes.isValidUeyWord(s.suffixUey))
                assertTrue(UyghurSuffixes.isValidUeyWord(s.inflectedUey))
                val latin = Transliterator.toLatin(s.inflectedUey)
                assertFalse("Unexpected double hamza in $latin", latin.contains("''"))
                if (!latin.contains("ng")) {
                    // Note: 'ng' in ULY is ambiguous between Latin-ن+گ boundary and ڭ digraph in the
                    // project's existing Transliterator, so skip strict round-trip only for ng.
                    val back = Transliterator.toUyghur(latin)
                    assertEquals("Round-trip mismatch for ${s.inflectedUey} -> $latin -> $back", s.inflectedUey, back)
                }
            }
        }
    }

    @Test
    fun nonDeclinableAndInvalidStemsYieldNothing() {
        assertTrue(UyghurSuffixes.suggest("ھەم", 6, freq).isEmpty())
        assertTrue(UyghurSuffixes.suggest("a", 6, freq).isEmpty())
        assertTrue(UyghurSuffixes.suggest("بۇلاق نىڭ", 6, freq).isEmpty())
    }
}
