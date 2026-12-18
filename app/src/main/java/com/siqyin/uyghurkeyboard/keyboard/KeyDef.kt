package com.siqyin.uyghurkeyboard.keyboard

import androidx.annotation.DrawableRes

/**
 * Definition of one key in a keyboard row.
 */
data class KeyDef(
    val label: String,
    val output: String = label,
    val upper: String? = null,
    val code: Int? = null,
    val weight: Float = 1f,
    val popupOptions: List<String> = emptyList(),
    @DrawableRes val iconRes: Int? = null,
) {
    val isText: Boolean get() = code == null
    val hint: String? get() = popupOptions.firstOrNull()

    companion object {
        const val CODE_DELETE = -1
        const val CODE_SHIFT = -2
        const val CODE_SYMBOLS = -3
        const val CODE_ENTER = -4
        const val CODE_SPACE = -5
        const val CODE_LANG = -6
        const val CODE_ABC = -7
        const val CODE_NUMBERS = -8
        const val CODE_ZWNJ = -10
        const val CODE_EMOJI = -11

        fun text(
            label: String,
            output: String = label,
            upper: String? = null,
            weight: Float = 1f,
            popup: List<String> = emptyList(),
        ): KeyDef = KeyDef(
            label = label,
            output = output,
            upper = upper,
            code = null,
            weight = weight,
            popupOptions = popup,
            iconRes = null,
        )

        fun special(
            label: String,
            code: Int,
            weight: Float = 1f,
            @DrawableRes iconRes: Int? = null,
        ): KeyDef = KeyDef(
            label = label,
            output = "",
            upper = null,
            code = code,
            weight = weight,
            popupOptions = emptyList(),
            iconRes = iconRes,
        )
    }
}
