package com.siqyin.uyghurkeyboard.ui

import android.content.Context
import android.graphics.Color
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Keyboard & panel palette tokens with Material You dynamic color support (Android 12+)
 * and curated Material 3 fallback themes (Light, Dark, Eyecare).
 */
data class Palette(
    val isDark: Boolean,
    val background: Int,
    val barBackground: Int,
    val key: Int,
    val keyShadow: Int,
    val keyPressed: Int,
    val specialKey: Int,
    val specialKeyPressed: Int,
    val accent: Int,
    val accentOnSurface: Int,
    val text: Int,
    val hintText: Int,
    val popupBackground: Int,
    val popupText: Int,
    val divider: Int,
    val chipBackground: Int,
    val chipActiveBackground: Int,
    val chipActiveText: Int,
    val cardBackground: Int,
    val cardStroke: Int,
) {
    companion object {
        fun light(): Palette = Palette(
            isDark = false,
            background = Color.parseColor("#F0E9DF"),
            barBackground = Color.parseColor("#FAF7F2"),
            key = Color.parseColor("#FFFFFF"),
            keyShadow = Color.parseColor("#CEC3B5"),
            keyPressed = Color.parseColor("#F7DDD9"),
            specialKey = Color.parseColor("#E3D9CC"),
            specialKeyPressed = Color.parseColor("#D5C7B6"),
            accent = Color.parseColor("#B8332A"),
            accentOnSurface = Color.WHITE,
            text = Color.parseColor("#1E1B18"),
            hintText = Color.parseColor("#6E6458"),
            popupBackground = Color.parseColor("#FFFFFF"),
            popupText = Color.parseColor("#1E1B18"),
            divider = Color.parseColor("#1F534B42"),
            chipBackground = Color.parseColor("#EBE2D7"),
            chipActiveBackground = Color.parseColor("#FFDAD5"),
            chipActiveText = Color.parseColor("#410002"),
            cardBackground = Color.parseColor("#FAF7F2"),
            cardStroke = Color.parseColor("#D5CCC0"),
        )

        fun dark(): Palette = Palette(
            isDark = true,
            background = Color.parseColor("#161311"),
            barBackground = Color.parseColor("#1F1B18"),
            key = Color.parseColor("#2E2824"),
            keyShadow = Color.parseColor("#0B0908"),
            keyPressed = Color.parseColor("#4A2B28"),
            specialKey = Color.parseColor("#231E1B"),
            specialKeyPressed = Color.parseColor("#352E29"),
            accent = Color.parseColor("#FF897D"),
            accentOnSurface = Color.parseColor("#690005"),
            text = Color.parseColor("#EDE6DE"),
            hintText = Color.parseColor("#B8AC9E"),
            popupBackground = Color.parseColor("#38312C"),
            popupText = Color.parseColor("#EDE6DE"),
            divider = Color.parseColor("#26EDE6DE"),
            chipBackground = Color.parseColor("#2B2521"),
            chipActiveBackground = Color.parseColor("#8C1D18"),
            chipActiveText = Color.parseColor("#FFDAD5"),
            cardBackground = Color.parseColor("#231E1B"),
            cardStroke = Color.parseColor("#4D443B"),
        )

        fun eyecare(): Palette = Palette(
            isDark = false,
            background = Color.parseColor("#E6E0CA"),
            barBackground = Color.parseColor("#EFE9D6"),
            key = Color.parseColor("#FAF6E8"),
            keyShadow = Color.parseColor("#B8B097"),
            keyPressed = Color.parseColor("#E0D8BE"),
            specialKey = Color.parseColor("#DBD4BA"),
            specialKeyPressed = Color.parseColor("#C9C0A2"),
            accent = Color.parseColor("#5B6E3A"),
            accentOnSurface = Color.parseColor("#FAF8F0"),
            text = Color.parseColor("#2A2921"),
            hintText = Color.parseColor("#76705D"),
            popupBackground = Color.parseColor("#FFFDF5"),
            popupText = Color.parseColor("#2A2921"),
            divider = Color.parseColor("#24000000"),
            chipBackground = Color.parseColor("#E1DABF"),
            chipActiveBackground = Color.parseColor("#D5DEBA"),
            chipActiveText = Color.parseColor("#222C12"),
            cardBackground = Color.parseColor("#FBF7EA"),
            cardStroke = Color.parseColor("#D1C9AE"),
        )

        fun dynamic(context: Context, dark: Boolean): Palette {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return if (dark) dark() else light()
            }
            fun col(id: Int) = ContextCompat.getColor(context, id)
            return if (!dark) {
                Palette(
                    isDark = false,
                    background = col(android.R.color.system_neutral2_100),
                    barBackground = col(android.R.color.system_neutral2_50),
                    key = col(android.R.color.system_neutral1_0),
                    keyShadow = col(android.R.color.system_neutral2_300),
                    keyPressed = col(android.R.color.system_accent2_100),
                    specialKey = col(android.R.color.system_neutral2_200),
                    specialKeyPressed = col(android.R.color.system_neutral2_300),
                    accent = col(android.R.color.system_accent1_600),
                    accentOnSurface = col(android.R.color.system_neutral1_0),
                    text = col(android.R.color.system_neutral1_900),
                    hintText = col(android.R.color.system_neutral2_600),
                    popupBackground = col(android.R.color.system_neutral1_0),
                    popupText = col(android.R.color.system_neutral1_900),
                    divider = Color.argb(28, 0, 0, 0),
                    chipBackground = col(android.R.color.system_neutral2_200),
                    chipActiveBackground = col(android.R.color.system_accent1_100),
                    chipActiveText = col(android.R.color.system_accent1_900),
                    cardBackground = col(android.R.color.system_neutral1_0),
                    cardStroke = col(android.R.color.system_neutral2_200),
                )
            } else {
                Palette(
                    isDark = true,
                    background = col(android.R.color.system_neutral1_900),
                    barBackground = col(android.R.color.system_neutral2_900),
                    key = col(android.R.color.system_neutral2_800),
                    keyShadow = col(android.R.color.system_neutral1_1000),
                    keyPressed = col(android.R.color.system_neutral2_700),
                    specialKey = col(android.R.color.system_neutral1_800),
                    specialKeyPressed = col(android.R.color.system_neutral2_700),
                    accent = col(android.R.color.system_accent1_200),
                    accentOnSurface = col(android.R.color.system_accent1_900),
                    text = col(android.R.color.system_neutral1_50),
                    hintText = col(android.R.color.system_neutral2_300),
                    popupBackground = col(android.R.color.system_neutral2_700),
                    popupText = col(android.R.color.system_neutral1_50),
                    divider = Color.argb(36, 255, 255, 255),
                    chipBackground = col(android.R.color.system_neutral2_800),
                    chipActiveBackground = col(android.R.color.system_accent1_700),
                    chipActiveText = col(android.R.color.system_accent1_100),
                    cardBackground = col(android.R.color.system_neutral2_800),
                    cardStroke = col(android.R.color.system_neutral2_700),
                )
            }
        }
    }
}
