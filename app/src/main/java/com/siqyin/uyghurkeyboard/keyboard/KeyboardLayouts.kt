package com.siqyin.uyghurkeyboard.keyboard

import com.siqyin.uyghurkeyboard.R
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_ABC
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_DELETE
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_EMOJI
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_ENTER
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_LANG
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_NUMBERS
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SHIFT
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SPACE
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_SYMBOLS
import com.siqyin.uyghurkeyboard.keyboard.KeyDef.Companion.CODE_ZWNJ

/**
 * Clean, symmetric Uyghur / Latin / English / Numeric / Symbol keyboard layouts.
 *
 * Bottom-row logic (UEY and ULY are aligned position-for-position):
 *   [?123] [Emoji] [Comma (، / ,)] [   Space   ] [Period .] [Hamza ئ / Apostrophe '] [Globe] [Enter]
 */
object KeyboardLayouts {

    val NUMBER_ROW: List<KeyDef> = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        .map { KeyDef.text(it) }

    private fun shiftKey(weight: Float = 1.35f) =
        KeyDef.special("", CODE_SHIFT, weight, R.drawable.ic_capslock_none)

    private fun deleteKey(weight: Float = 1.4f) =
        KeyDef.special("", CODE_DELETE, weight, R.drawable.ic_baseline_backspace_24)

    private fun emojiKey(weight: Float = 0.95f) =
        KeyDef.special("", CODE_EMOJI, weight, R.drawable.ic_baseline_tag_faces_24)

    private fun globeKey(weight: Float = 0.95f) =
        KeyDef.special("", CODE_LANG, weight, R.drawable.ic_baseline_language_24)

    private fun enterKey(weight: Float = 1.35f) =
        KeyDef.special("", CODE_ENTER, weight, R.drawable.ic_baseline_keyboard_return_24)

    private fun spaceKey(weight: Float = 2.85f) =
        KeyDef.special(" ", CODE_SPACE, weight)

    /** Traditional Uyghur (UEY): 32 letters + Backspace, plus symmetric bottom bar. */
    val UEY_BASE: List<List<KeyDef>> = listOf(
        listOf(
            KeyDef.text("چ", popup = listOf("1")),
            KeyDef.text("ۋ", popup = listOf("2")),
            KeyDef.text("ې", popup = listOf("3")),
            KeyDef.text("ر", popup = listOf("4")),
            KeyDef.text("ت", popup = listOf("5")),
            KeyDef.text("ي", popup = listOf("6")),
            KeyDef.text("ۇ", popup = listOf("7")),
            KeyDef.text("ڭ", popup = listOf("8")),
            KeyDef.text("و", popup = listOf("9")),
            KeyDef.text("پ", popup = listOf("0")),
            KeyDef.text("ژ", popup = listOf("@")),
        ),
        listOf(
            KeyDef.text("ھ"), KeyDef.text("س"), KeyDef.text("د"),
            KeyDef.text("ا"), KeyDef.text("ە"), KeyDef.text("ى"),
            KeyDef.text("ق"), KeyDef.text("ك"), KeyDef.text("ل"),
            KeyDef.text("ف"), KeyDef.text("گ"),
        ),
        listOf(
            KeyDef.text("ز"), KeyDef.text("ش"), KeyDef.text("غ"),
            KeyDef.text("ۈ"), KeyDef.text("ب"), KeyDef.text("ن"),
            KeyDef.text("م"), KeyDef.text("خ"), KeyDef.text("ج"),
            KeyDef.text("ۆ"),
            deleteKey(1.45f),
        ),
        listOf(
            KeyDef.special("?123", CODE_NUMBERS, 1.15f),
            emojiKey(0.95f),
            KeyDef.text("،", weight = 0.90f, popup = listOf("؛", "؟", "!", "«", "»", "…")),
            spaceKey(2.85f),
            KeyDef.text(".", weight = 0.90f, popup = listOf("۔", "؟", "!", "،", "؛", "…")),
            KeyDef.text("ئ", weight = 0.95f, popup = listOf("ء", "\u200c")),
            globeKey(0.95f),
            enterKey(1.35f),
        ),
    )

    /** Latin Uyghur (ULY): identical bottom-row structure to UEY, with apostrophe right of period. */
    val ULY_BASE: List<List<KeyDef>> = listOf(
        listOf(
            KeyDef.text("q", upper = "Q", popup = listOf("1")),
            KeyDef.text("w", upper = "W", popup = listOf("2")),
            KeyDef.text("e", upper = "E", popup = listOf("3", "ë")),
            KeyDef.text("r", upper = "R", popup = listOf("4")),
            KeyDef.text("t", upper = "T", popup = listOf("5")),
            KeyDef.text("y", upper = "Y", popup = listOf("6")),
            KeyDef.text("u", upper = "U", popup = listOf("7", "ü")),
            KeyDef.text("i", upper = "I", popup = listOf("8")),
            KeyDef.text("o", upper = "O", popup = listOf("9", "ö")),
            KeyDef.text("p", upper = "P", popup = listOf("0")),
            KeyDef.text("ë", upper = "Ë", popup = listOf("@")),
        ),
        listOf(
            KeyDef.text("a", upper = "A"), KeyDef.text("s", upper = "S"),
            KeyDef.text("d", upper = "D"), KeyDef.text("f", upper = "F"),
            KeyDef.text("g", upper = "G"), KeyDef.text("h", upper = "H"),
            KeyDef.text("j", upper = "J"), KeyDef.text("k", upper = "K"),
            KeyDef.text("l", upper = "L"), KeyDef.text("ö", upper = "Ö"),
        ),
        listOf(
            shiftKey(1.35f),
            KeyDef.text("z", upper = "Z"), KeyDef.text("x", upper = "X"),
            KeyDef.text("c", upper = "C"), KeyDef.text("v", upper = "V"),
            KeyDef.text("b", upper = "B"), KeyDef.text("n", upper = "N"),
            KeyDef.text("m", upper = "M"), KeyDef.text("ü", upper = "Ü"),
            deleteKey(1.35f),
        ),
        listOf(
            KeyDef.special("?123", CODE_NUMBERS, 1.15f),
            emojiKey(0.95f),
            KeyDef.text(",", weight = 0.90f, popup = listOf(";", "?", "!", "…")),
            spaceKey(2.85f),
            KeyDef.text(".", weight = 0.90f, popup = listOf("?", "!", ",", ";", "…")),
            KeyDef.text("'", weight = 0.95f, popup = listOf("\"", "’", "‘", "`")),
            globeKey(0.95f),
            enterKey(1.35f),
        ),
    )

    /** English QWERTY with matching bottom-row aesthetic. */
    val EN_BASE: List<List<KeyDef>> = listOf(
        listOf(
            KeyDef.text("q", upper = "Q", popup = listOf("1")),
            KeyDef.text("w", upper = "W", popup = listOf("2")),
            KeyDef.text("e", upper = "E", popup = listOf("3")),
            KeyDef.text("r", upper = "R", popup = listOf("4")),
            KeyDef.text("t", upper = "T", popup = listOf("5")),
            KeyDef.text("y", upper = "Y", popup = listOf("6")),
            KeyDef.text("u", upper = "U", popup = listOf("7")),
            KeyDef.text("i", upper = "I", popup = listOf("8")),
            KeyDef.text("o", upper = "O", popup = listOf("9")),
            KeyDef.text("p", upper = "P", popup = listOf("0")),
        ),
        listOf(
            KeyDef.text("a", upper = "A"), KeyDef.text("s", upper = "S"),
            KeyDef.text("d", upper = "D"), KeyDef.text("f", upper = "F"),
            KeyDef.text("g", upper = "G"), KeyDef.text("h", upper = "H"),
            KeyDef.text("j", upper = "J"), KeyDef.text("k", upper = "K"),
            KeyDef.text("l", upper = "L"),
        ),
        listOf(
            shiftKey(1.45f),
            KeyDef.text("z", upper = "Z"), KeyDef.text("x", upper = "X"),
            KeyDef.text("c", upper = "C"), KeyDef.text("v", upper = "V"),
            KeyDef.text("b", upper = "B"), KeyDef.text("n", upper = "N"),
            KeyDef.text("m", upper = "M"),
            deleteKey(1.45f),
        ),
        listOf(
            KeyDef.special("?123", CODE_NUMBERS, 1.15f),
            emojiKey(0.95f),
            KeyDef.text(",", weight = 0.90f, popup = listOf("…", ";")),
            spaceKey(3.80f),
            KeyDef.text(".", weight = 0.90f, popup = listOf("?", "!", ":", ";", "…")),
            globeKey(0.95f),
            enterKey(1.35f),
        ),
    )

    /** Primary number & punctuation layer (`?123`). */
    val NUMBERS: List<List<KeyDef>> = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { KeyDef.text(it) },
        listOf("@", "#", "%", "&", "-", "+", "(", ")", "/", "\"").map { KeyDef.text(it) },
        listOf(
            KeyDef.special("=\\<", CODE_SYMBOLS, 1.35f),
            KeyDef.text("*"), KeyDef.text("'"), KeyDef.text(":"),
            KeyDef.text(";"), KeyDef.text("!"), KeyDef.text("?"),
            KeyDef.text("،"), KeyDef.text("؛"),
            deleteKey(1.35f),
        ),
        listOf(
            KeyDef.special("ABC", CODE_ABC, 1.35f),
            emojiKey(0.95f),
            KeyDef.text(",", weight = 0.90f),
            spaceKey(3.55f),
            KeyDef.text(".", weight = 0.90f, popup = listOf("۔", "…")),
            globeKey(0.95f),
            enterKey(1.40f),
        ),
    )

    /** Extended symbol layer (`=\<`), including Uyghur punctuation and ZWNJ. */
    val SYMBOLS: List<List<KeyDef>> = listOf(
        listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "∆").map { KeyDef.text(it) },
        listOf("£", "€", "¥", "^", "°", "=", "{", "}", "«", "»").map { KeyDef.text(it) },
        listOf(
            KeyDef.special("?123", CODE_NUMBERS, 1.35f),
            KeyDef.text("<"), KeyDef.text(">"), KeyDef.text("["),
            KeyDef.text("]"), KeyDef.text("_"), KeyDef.text("…"),
            KeyDef.text("؟"), KeyDef.text("۔"),
            deleteKey(1.35f),
        ),
        listOf(
            KeyDef.special("ABC", CODE_ABC, 1.35f),
            KeyDef.special("ZWNJ", CODE_ZWNJ, 1.15f),
            KeyDef.text("،", weight = 0.90f),
            spaceKey(3.35f),
            KeyDef.text("؛", weight = 0.90f),
            globeKey(0.95f),
            enterKey(1.40f),
        ),
    )

    fun withOptionalNumberRow(base: List<List<KeyDef>>, showNumberRow: Boolean): List<List<KeyDef>> =
        if (showNumberRow) listOf(NUMBER_ROW) + base else base
}
