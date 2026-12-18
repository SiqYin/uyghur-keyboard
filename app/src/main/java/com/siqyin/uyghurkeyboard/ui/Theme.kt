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
            background = Color.parseColor("#ECEFF0"),
            barBackground = Color.parseColor("#F5F8F6"),
            key = Color.parseColor("#FFFFFF"),
            keyShadow = Color.parseColor("#B8C1BC"),
            keyPressed = Color.parseColor("#DDE6E1"),
            specialKey = Color.parseColor("#D9E2DD"),
            specialKeyPressed = Color.parseColor("#C7D3CC"),
            accent = Color.parseColor("#1B6B4F"),
            accentOnSurface = Color.WHITE,
            text = Color.parseColor("#191C1A"),
            hintText = Color.parseColor("#6A746E"),
            popupBackground = Color.parseColor("#FFFFFF"),
            popupText = Color.parseColor("#191C1A"),
            divider = Color.parseColor("#1F000000"),
            chipBackground = Color.parseColor("#E1EAE4"),
            chipActiveBackground = Color.parseColor("#B7F0D4"),
            chipActiveText = Color.parseColor("#002116"),
            cardBackground = Color.parseColor("#FFFFFF"),
            cardStroke = Color.parseColor("#D7E0DA"),
        )

        fun dark(): Palette = Palette(
            isDark = true,
            background = Color.parseColor("#171C19"),
            barBackground = Color.parseColor("#1E2420"),
            key = Color.parseColor("#2F3632"),
            keyShadow = Color.parseColor("#0C0E0D"),
            keyPressed = Color.parseColor("#424C46"),
            specialKey = Color.parseColor("#242B27"),
            specialKeyPressed = Color.parseColor("#353F39"),
            accent = Color.parseColor("#80D6B0"),
            accentOnSurface = Color.parseColor("#003827"),
            text = Color.parseColor("#EFF3EF"),
            hintText = Color.parseColor("#9DA8A1"),
            popupBackground = Color.parseColor("#38423C"),
            popupText = Color.parseColor("#EFF3EF"),
            divider = Color.parseColor("#1FFFFFFF"),
            chipBackground = Color.parseColor("#29322D"),
            chipActiveBackground = Color.parseColor("#00513A"),
            chipActiveText = Color.parseColor("#B7F0D4"),
            cardBackground = Color.parseColor("#242A27"),
            cardStroke = Color.parseColor("#37403B"),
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
