package com.siqyin.uyghurkeyboard.keyboard

/**
 * One key on the keyboard.
 *
 * @param label what is drawn on the key
 * @param output text committed on tap; defaults to [label]
 * @param fastOutput text committed when "fast Uyghur" is on (e.g. ۇ -> ئۇ), null when unchanged
 * @param upper uppercase label/commit used when Shift is active (Latin layouts incl. ë/ö/ü), null for Arabic
 * @param code a synthetic key code for non-text keys (see companion), null for text keys
 * @param weight relative width inside its row
 * @param popup extra character reachable by long-press, null for none
 */
data class KeyDef(
    val label: String,
    val output: String = label,
    val fastOutput: String? = null,
    val upper: String? = null,
    val code: Int? = null,
    val weight: Float = 1f,
    val popup: String? = null,
) {
    val isText: Boolean get() = code == null

    companion object {
        const val CODE_DELETE = -1
        const val CODE_SHIFT = -2
        const val CODE_SYMBOLS = -3
        const val CODE_ENTER = -4
        const val CODE_SPACE = -5
        const val CODE_LANG = -6
        const val CODE_ABC = -7
        const val CODE_NUMBERS = -8
        const val CODE_SYMBOL_COMMA = -9
        const val CODE_ZWNJ = -10
        const val CODE_EMOJI = -11

        fun text(
            label: String,
            fastOutput: String? = null,
            popup: String? = null,
            upper: String? = null,
        ): KeyDef = KeyDef(label = label, output = label, fastOutput = fastOutput, upper = upper, popup = popup)

        fun special(label: String, code: Int, weight: Float = 1f): KeyDef =
            KeyDef(label = label, code = code, weight = weight)
    }
}