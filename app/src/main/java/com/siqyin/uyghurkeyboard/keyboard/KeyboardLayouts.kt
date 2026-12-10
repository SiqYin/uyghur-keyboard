package com.siqyin.uyghurkeyboard.keyboard

import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_ABC
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_DELETE
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_ENTER
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_LANG
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_NUMBERS
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SHIFT
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SPACE
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SYMBOL_COMMA
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SYMBOLS
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_ZWNJ

/**
 * Layout data mirroring the real Badam layout facts (structure only, not copied files).
 *
 * UEY: three letter rows of 11 / 11 / 10 keys plus a function row.
 * ULY: QWERTY three rows plus a function row, independent from UEY.
 */
object KeyboardLayouts {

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
            KeyDef.text("ھ"),
            KeyDef.text("س"),
            KeyDef.text("د"),
            KeyDef.text("ا", fastOutput = "ئا"),
            KeyDef.text("ە", fastOutput = "ئە"),
            KeyDef.text("ى", fastOutput = "ئى"),
            KeyDef.text("ق"),
            KeyDef.text("ك"),
            KeyDef.text("ل"),
            KeyDef.text("ف"),
            KeyDef.text("گ"),
        ),
        listOf(
            KeyDef.text("ز"),
            KeyDef.text("ش"),
            KeyDef.text("غ"),
            KeyDef.text("ۈ", fastOutput = "ئۈ"),
            KeyDef.text("ب"),
            KeyDef.text("ن"),
            KeyDef.text("م"),
            KeyDef.text("خ"),
            KeyDef.text("ج"),
            KeyDef.text("ۆ", fastOutput = "ئۆ"),
            KeyDef.special("⌫", CODE_DELETE),
        ),
        listOf(
            KeyDef.special("،", CODE_SYMBOL_COMMA, 1.2f),
            KeyDef.special("123", CODE_NUMBERS, 1.2f),
            KeyDef.special("空格", CODE_SPACE, 3.0f),
            KeyDef.text("ئ"),
            KeyDef.special("UG/UL", CODE_LANG, 1.2f),
            KeyDef.special("↵", CODE_ENTER, 1.2f),
        ),
    )

    val ULY: List<List<KeyDef>> = listOf(
        listOf(
            KeyDef.text("q", popup = "1"),
            KeyDef.text("w", popup = "2"),
            KeyDef.text("e", popup = "3"),
            KeyDef.text("r", popup = "4"),
            KeyDef.text("t", popup = "5"),
            KeyDef.text("y", popup = "6"),
            KeyDef.text("u", popup = "7"),
            KeyDef.text("i", popup = "8"),
            KeyDef.text("o", popup = "9"),
            KeyDef.text("p", popup = "0"),
            KeyDef.text("ë", popup = "@"),
        ),
        listOf(
            KeyDef.text("a"),
            KeyDef.text("s"),
            KeyDef.text("d"),
            KeyDef.text("f"),
            KeyDef.text("g"),
            KeyDef.text("h"),
            KeyDef.text("j"),
            KeyDef.text("k"),
            KeyDef.text("l"),
            KeyDef.text("ö"),
        ),
        listOf(
            KeyDef.special("⇧", CODE_SHIFT),
            KeyDef.text("z"),
            KeyDef.text("x"),
            KeyDef.text("c"),
            KeyDef.text("v"),
            KeyDef.text("b"),
            KeyDef.text("n"),
            KeyDef.text("m"),
            KeyDef.text("ü"),
            KeyDef.special("⌫", CODE_DELETE),
        ),
        listOf(
            KeyDef.special("@?!", CODE_SYMBOLS, 1.2f),
            KeyDef.special("123", CODE_NUMBERS, 1.2f),
            KeyDef.text(",", popup = "…"),
            KeyDef.special("空格", CODE_SPACE, 3.0f),
            KeyDef.special("UG/UL", CODE_LANG, 1.2f),
            KeyDef.text("."),
            KeyDef.special("↵", CODE_ENTER, 1.2f),
        ),
    )

    /** Symbol page matching the punctuation panel: two rows of nine, then a function row. */
    val SYMBOLS: List<List<KeyDef>> = listOf(
        listOf("*", "#", "-", "(", ")", "《", "》", "/", "\"").map { KeyDef.text(it) },
        listOf("~", "@", "…", "?", "!", ";", ":", "+", "=").map { KeyDef.text(it) },
        listOf(
            KeyDef.special("123", CODE_NUMBERS, 1.2f),
            KeyDef.special("ZWNJ", CODE_ZWNJ, 1.4f),
            KeyDef.special("空格", CODE_SPACE, 3.0f),
            KeyDef.special("字母", CODE_ABC, 1.4f),
            KeyDef.special("↵", CODE_ENTER, 1.2f),
        ),
    )

    /** Number page shared by both layouts. */
    val NUMBERS: List<List<KeyDef>> = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { KeyDef.text(it) },
        listOf(".", ",", ":", ";", "?", "!", "@", "#", "%", "&").map { KeyDef.text(it) },
        listOf(
            KeyDef.special("符号", CODE_SYMBOLS, 1.4f),
            KeyDef.special("空格", CODE_SPACE, 3.0f),
            KeyDef.special("字母", CODE_ABC, 1.4f),
            KeyDef.special("↵", CODE_ENTER, 1.4f),
        ),
    )

    /** English QWERTY keyboard. */
    val EN: List<List<KeyDef>> = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map { KeyDef.text(it) },
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").map { KeyDef.text(it) },
        listOf(
            KeyDef.special("⇧", CODE_SHIFT),
            KeyDef.text("z"), KeyDef.text("x"), KeyDef.text("c"), KeyDef.text("v"),
            KeyDef.text("b"), KeyDef.text("n"), KeyDef.text("m"),
            KeyDef.special("⌫", CODE_DELETE),
        ),
        listOf(
            KeyDef.special("@?!", CODE_SYMBOLS, 1.2f),
            KeyDef.special("123", CODE_NUMBERS, 1.2f),
            KeyDef.special("空格", CODE_SPACE, 3.0f),
            KeyDef.text("."),
            KeyDef.special("UG/UL", CODE_LANG, 1.2f),
            KeyDef.special("↵", CODE_ENTER, 1.2f),
        ),
    )

    /** French AZERTY keyboard with accent popups. */
    val FR: List<List<KeyDef>> = listOf(
        listOf(
            KeyDef.text("a", popup = "à"), KeyDef.text("z"), KeyDef.text("e", popup = "é"),
            KeyDef.text("r"), KeyDef.text("t"), KeyDef.text("y"), KeyDef.text("u", popup = "ù"),
            KeyDef.text("i", popup = "î"), KeyDef.text("o", popup = "ô"), KeyDef.text("p"),
        ),
        listOf(
            KeyDef.text("q"), KeyDef.text("s"), KeyDef.text("d"), KeyDef.text("f"),
            KeyDef.text("g"), KeyDef.text("h"), KeyDef.text("j"), KeyDef.text("k"),
            KeyDef.text("l"), KeyDef.text("m"),
        ),
        listOf(
            KeyDef.special("⇧", CODE_SHIFT),
            KeyDef.text("w"), KeyDef.text("x"), KeyDef.text("c", popup = "ç"),
            KeyDef.text("v"), KeyDef.text("b"), KeyDef.text("n"),
            KeyDef.text("'"), KeyDef.special("⌫", CODE_DELETE),
        ),
        listOf(
            KeyDef.special("@?!", CODE_SYMBOLS, 1.2f),
            KeyDef.special("123", CODE_NUMBERS, 1.2f),
            KeyDef.special("空格", CODE_SPACE, 3.0f),
            KeyDef.text(","),
            KeyDef.special("UG/UL", CODE_LANG, 1.2f),
            KeyDef.special("↵", CODE_ENTER, 1.2f),
        ),
    )
}