package com.siqyin.uyghurkeyboard.engine

/**
 * UEY (Arabic script) <-> ULY (Latin) transliteration.
 *
 * ULY -> UEY uses longest-match (ch, sh, zh, gh, ng before single letters) and maps
 * word-initial vowels and apostrophe separators (' / ’ / ʼ) cleanly to U+0626 (ئ)
 * without ever duplicating ئ on adjacent input (e.g. n'ay -> نئاي, 'ana -> ئانا).
 *
 * UEY -> ULY drops a word-initial hamza carrier (ئانا -> ana) and renders medial
 * hamza as an ASCII apostrophe (نئاي -> n'ay, سائەت -> sa'et).
 */
object Transliterator {

    private val ulyToUey: List<Pair<String, String>> = listOf(
        "ch" to "چ", "sh" to "ش", "zh" to "ژ", "gh" to "غ", "ng" to "ڭ",
        "'" to "ئ", "\u2019" to "ئ", "\u02BC" to "ئ",
        "a" to "ا", "e" to "ە", "b" to "ب", "p" to "پ", "t" to "ت",
        "j" to "ج", "x" to "خ", "d" to "د", "r" to "ر", "z" to "ز",
        "s" to "س", "f" to "ف", "q" to "ق", "k" to "ك", "g" to "گ",
        "l" to "ل", "m" to "م", "n" to "ن", "h" to "ھ", "o" to "و",
        "u" to "ۇ", "ö" to "ۆ", "ü" to "ۈ", "w" to "ۋ", "ë" to "ې",
        "i" to "ى", "y" to "ي",
    ).sortedByDescending { it.first.length }

    private val ueyToUly: Map<Char, String> = mapOf(
        'ا' to "a", 'ە' to "e", 'ب' to "b", 'پ' to "p", 'ت' to "t",
        'ج' to "j", 'چ' to "ch", 'خ' to "x", 'د' to "d", 'ر' to "r",
        'ز' to "z", 'ژ' to "zh", 'س' to "s", 'ش' to "sh", 'غ' to "gh",
        'ف' to "f", 'ق' to "q", 'ك' to "k", 'گ' to "g", 'ڭ' to "ng",
        'ل' to "l", 'م' to "m", 'ن' to "n", 'ھ' to "h", 'و' to "o",
        'ۇ' to "u", 'ۆ' to "ö", 'ۈ' to "ü", 'ۋ' to "w", 'ې' to "ë",
        'ى' to "i", 'ي' to "y",
    )

    fun toUyghur(latin: String): String {
        if (latin.isEmpty()) return latin
        val out = StringBuilder(latin.length + 2)
        var i = 0
        var first = true
        while (i < latin.length) {
            var matched = false
            for ((latinForm, uey) in ulyToUey) {
                if (latin.regionMatches(i, latinForm, 0, latinForm.length, ignoreCase = true)) {
                    val isVowel = latinForm.length == 1 && latinForm[0] in "aeiouöüë"
                    if (first && isVowel) {
                        out.append('ئ')
                    }
                    if (!(uey == "ئ" && out.isNotEmpty() && out[out.length - 1] == 'ئ')) {
                        out.append(uey)
                    }
                    i += latinForm.length
                    matched = true
                    first = false
                    break
                }
            }
            if (!matched) {
                i += 1
            }
        }
        return out.toString()
    }

    fun toLatin(uey: String): String {
        val out = StringBuilder(uey.length + 2)
        var index = 0
        for (ch in uey) {
            val mapped = ueyToUly[ch]
            if (mapped != null) {
                out.append(mapped)
            } else if (ch == 'ئ') {
                if (index > 0) out.append('\'')
            } else if (ch != '\u200c' && ch != '\u200d') {
                out.append(ch)
            }
            index++
        }
        return out.toString()
    }
}
