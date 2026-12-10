package com.siqyin.uyghurkeyboard.ui

import android.graphics.Color

/** Three built-in palettes; all colors are self-designed, no image assets copied. */
data class Palette(
    val background: Int,
    val key: Int,
    val keyPressed: Int,
    val text: Int,
    val specialKey: Int,
    val accent: Int,
) {
    companion object {
        fun light(): Palette = Palette(
            background = Color.parseColor("#EDEDED"),
            key = Color.WHITE,
            keyPressed = Color.parseColor("#D5D5D5"),
            text = Color.parseColor("#1A1A1A"),
            specialKey = Color.parseColor("#D9D9D9"),
            accent = Color.parseColor("#2F6F4E"),
        )

        fun dark(): Palette = Palette(
            background = Color.parseColor("#1B1B1D"),
            key = Color.parseColor("#2C2C2F"),
            keyPressed = Color.parseColor("#3D3D41"),
            text = Color.parseColor("#F2F2F2"),
            specialKey = Color.parseColor("#3A3A3E"),
            accent = Color.parseColor("#7FBFA0"),
        )

        fun eyecare(): Palette = Palette(
            background = Color.parseColor("#E8E4D0"),
            key = Color.parseColor("#F7F3E3"),
            keyPressed = Color.parseColor("#DCD5BC"),
            text = Color.parseColor("#2A2A22"),
            specialKey = Color.parseColor("#DED8C2"),
            accent = Color.parseColor("#6B7A45"),
        )

        fun of(name: String?): Palette = when (name) {
            "dark" -> dark()
            "eyecare" -> eyecare()
            else -> light()
        }
    }
}