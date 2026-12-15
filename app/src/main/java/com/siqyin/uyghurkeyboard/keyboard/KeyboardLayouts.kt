package com.siqyin.uyghurkeyboard.keyboard

import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_ABC
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_DELETE
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_EMOJI
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_ENTER
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_LANG
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_NUMBERS
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SHIFT
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SPACE
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SYMBOL_COMMA
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SYMBOLS
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_ZWNJ

/**
 * Layout data (structure only). Every page has the SAME number of rows (4) so the keyboard
 * height never jumps when switching letters <-> symbols <-> numbers.
 *
 * The space key uses a neutral placeholder label; the IME localises it via a label override
 * (no Chinese text is hard-coded here).
 */
object KeyboardLayouts {

    private fun spaceKey(weight: Float = 3.0f) = KeyDef.special("\u2423", CODE_SPACE, weight)
    private fun globeKey(weight: Float = 1.2f) = KeyDef.special("\uD83C\uDF10", CODE_LANG, weight)
    private fun emojiKey(weight: Float = 1.0f) = KeyDef.special("\uD83D\uDE00", CODE_EMOJI, weight)

    val UEY: List<List<KeyDef>> = listOf(
        listOf(
            KeyDef.text("چ", popup = "1"),
            KeyDef.text("ۋ", popup = "2"),
            KeyDef.text("ې", fastOutput = "ئې", popup = "3"),
            KeyDef.text("ر", popup = "4"),
            KeyDef.text("ت", popup = "5"),
            KeyDef.text("ي", popup = "6"),
            KeyDef.text("ۇ", fastOutput = "ئۇ", popup = "7"),
            KeyDef.text("ڭ", popup = "8"),
            KeyDef.text("و", fastOutput = "ئو", popup = "9"),
            KeyDef.text("پ", popup = "0"),
            KeyDef.text("ژ", popup = "@"),
        ),
        listOf(
            KeyDef.text("ھ"), KeyDef.text("س"), KeyDef.text("د"),
            KeyDef.text("ا", fastOutput = "ئا"), KeyDef.text("ە", fastOutput = "ئە"),
            KeyDef.text("ى", fastOutput = "ئى"), KeyDef.text("ق"), KeyDef.text("ك"),
            KeyDef.text("ل"), KeyDef.text("ف"), KeyDef.text("گ"),
        ),
        listOf(
            KeyDef.special("⇧", CODE_SHIFT, 1.3f),
            KeyDef.text("ز"), KeyDef.text("ش"), KeyDef.text("غ"),
            KeyDef.text("ۈ", fastOutput = "ئۈ"), KeyDef.text("ب"), KeyDef.text("ن"),
            KeyDef.text("م"), KeyDef.text("خ"), KeyDef.text("ج"),
            KeyDef.text("ۆ", fastOutput = "ئۆ"),
            KeyDef.special("⌫", CODE_DELETE, 1.3f),
        ),
        listOf(
            KeyDef.special("،", CODE_SYMBOL_COMMA, 1.1f),
            KeyDef.special("123", CODE_NUMBERS, 1.1f),
            emojiKey(),
            spaceKey(),
            KeyDef.text("ئ"),
            KeyDef.text("."),
            globeKey(),
            KeyDef.special("↵", CODE_ENTER, 1.3f),
        ),
    )

    val ULY: List<List<KeyDef>> = listOf(
        listOf(
            KeyDef.text("q", popup = "1", upper = "Q"),
            KeyDef.text("w", popup = "2", upper = "W"),
            KeyDef.text("e", popup = "3", upper = "E"),
            KeyDef.text("r", popup = "4", upper = "R"),
            KeyDef.text("t", popup = "5", upper = "T"),
            KeyDef.text("y", popup = "6", upper = "Y"),
            KeyDef.text("u", popup = "7", upper = "U"),
            KeyDef.text("i", popup = "8", upper = "I"),
            KeyDef.text("o", popup = "9", upper = "O"),
            KeyDef.text("p", popup = "0", upper = "P"),
            KeyDef.text("ë", popup = "@", upper = "Ë"),
        ),
        listOf(
            KeyDef.text("a", upper = "A"), KeyDef.text("s", upper = "S"), KeyDef.text("d", upper = "D"),
            KeyDef.text("f", upper = "F"), KeyDef.text("g", upper = "G"), KeyDef.text("h", upper = "H"),
            KeyDef.text("j", upper = "J"), KeyDef.text("k", upper = "K"), KeyDef.text("l", upper = "L"),
            KeyDef.text("ö", upper = "Ö"),
        ),
        listOf(
            KeyDef.special("⇧", CODE_SHIFT, 1.3f),
            KeyDef.text("z", upper = "Z"), KeyDef.text("x", upper = "X"), KeyDef.text("c", upper = "C"),
            KeyDef.text("v", upper = "V"), KeyDef.text("b", upper = "B"), KeyDef.text("n", upper = "N"),
            KeyDef.text("m", upper = "M"), KeyDef.text("ü", upper = "Ü"),
            KeyDef.special("⌫", CODE_DELETE, 1.3f),
        ),
        listOf(
            KeyDef.special("@?!", CODE_SYMBOLS, 1.1f),
            KeyDef.special("123", CODE_NUMBERS, 1.1f),
            emojiKey(),
            KeyDef.text(",", popup = "…"),
            spaceKey(2.6f),
            KeyDef.text("'"),
            KeyDef.text("."),
            globeKey(),
            KeyDef.special("↵", CODE_ENTER, 1.3f),
        ),
    )

    val EN: List<List<KeyDef>> = listOf(
        listOf(
            KeyDef.text("q", upper = "Q"), KeyDef.text("w", upper = "W"), KeyDef.text("e", upper = "E"),
            KeyDef.text("r", upper = "R"), KeyDef.text("t", upper = "T"), KeyDef.text("y", upper = "Y"),
            KeyDef.text("u", upper = "U"), KeyDef.text("i", upper = "I"), KeyDef.text("o", upper = "O"),
            KeyDef.text("p", upper = "P"),
        ),
        listOf(
            KeyDef.text("a", upper = "A"), KeyDef.text("s", upper = "S"), KeyDef.text("d", upper = "D"),
            KeyDef.text("f", upper = "F"), KeyDef.text("g", upper = "G"), KeyDef.text("h", upper = "H"),
            KeyDef.text("j", upper = "J"), KeyDef.text("k", upper = "K"), KeyDef.text("l", upper = "L"),
        ),
        listOf(
            KeyDef.special("⇧", CODE_SHIFT, 1.3f),
            KeyDef.text("z", upper = "Z"), KeyDef.text("x", upper = "X"), KeyDef.text("c", upper = "C"),
            KeyDef.text("v", upper = "V"), KeyDef.text("b", upper = "B"), KeyDef.text("n", upper = "N"),
            KeyDef.text("m", upper = "M"),
            KeyDef.special("⌫", CODE_DELETE, 1.3f),
        ),
        listOf(
            KeyDef.special("@?!", CODE_SYMBOLS, 1.1f),
            KeyDef.special("123", CODE_NUMBERS, 1.1f),
            emojiKey(),
            KeyDef.text(",", popup = "…"),
            spaceKey(2.6f),
            KeyDef.text(".", upper = ">"),
            globeKey(),
            KeyDef.special("↵", CODE_ENTER, 1.3f),
        ),
    )

    val FR: List<List<KeyDef>> = listOf(
        listOf(
            KeyDef.text("a", popup = "à", upper = "A"), KeyDef.text("z", upper = "Z"),
            KeyDef.text("e", popup = "é", upper = "E"), KeyDef.text("r", upper = "R"),
            KeyDef.text("t", upper = "T"), KeyDef.text("y", upper = "Y"),
            KeyDef.text("u", popup = "ù", upper = "U"), KeyDef.text("i", popup = "î", upper = "I"),
            KeyDef.text("o", popup = "ô", upper = "O"), KeyDef.text("p", upper = "P"),
        ),
        listOf(
            KeyDef.text("q", upper = "Q"), KeyDef.text("s", upper = "S"), KeyDef.text("d", upper = "D"),
            KeyDef.text("f", upper = "F"), KeyDef.text("g", upper = "G"), KeyDef.text("h", upper = "H"),
            KeyDef.text("j", upper = "J"), KeyDef.text("k", upper = "K"), KeyDef.text("l", upper = "L"),
            KeyDef.text("m", upper = "M"),
        ),
        listOf(
            KeyDef.special("⇧", CODE_SHIFT, 1.3f),
            KeyDef.text("w", upper = "W"), KeyDef.text("x", upper = "X"),
            KeyDef.text("c", popup = "ç", upper = "C"), KeyDef.text("v", upper = "V"),
            KeyDef.text("b", upper = "B"), KeyDef.text("n", upper = "N"),
            KeyDef.text("'", upper = "\""),
            KeyDef.special("⌫", CODE_DELETE, 1.3f),
        ),
        listOf(
            KeyDef.special("@?!", CODE_SYMBOLS, 1.1f),
            KeyDef.special("123", CODE_NUMBERS, 1.1f),
            emojiKey(),
            KeyDef.text(",", popup = "…"),
            spaceKey(2.6f),
            KeyDef.text(".", upper = ">"),
            globeKey(),
            KeyDef.special("↵", CODE_ENTER, 1.3f),
        ),
    )

    /** Symbol page — 4 rows to match the letter pages (no height jump). */
    val SYMBOLS: List<List<KeyDef>> = listOf(
        listOf("،", "؛", "؟", "۔", "*", "#", "(", ")").map { KeyDef.text(it) },
        listOf("《", "》", "~", "@", "…", "?", "!", ";", ":").map { KeyDef.text(it) },
        listOf("+", "=", "%", "&", "\"", "'", "/", "\\").map { KeyDef.text(it) },
        listOf(
            KeyDef.special("123", CODE_NUMBERS, 1.1f),
            emojiKey(),
            spaceKey(2.8f),
            KeyDef.special("ABC", CODE_ABC, 1.2f),
            globeKey(),
            KeyDef.special("↵", CODE_ENTER, 1.3f),
        ),
    )

    /** Number page — 4 rows to match the letter pages. */
    val NUMBERS: List<List<KeyDef>> = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { KeyDef.text(it) },
        listOf(".", ",", ":", ";", "?", "!", "@", "#", "%", "&").map { KeyDef.text(it) },
        listOf("+", "-", "*", "/", "=", "(", ")", "[", "]", "<", ">").map { KeyDef.text(it) },
        listOf(
            KeyDef.special("!@#", CODE_SYMBOLS, 1.1f),
            emojiKey(),
            spaceKey(2.8f),
            KeyDef.special("ABC", CODE_ABC, 1.2f),
            globeKey(),
            KeyDef.special("↵", CODE_ENTER, 1.3f),
        ),
    )
}