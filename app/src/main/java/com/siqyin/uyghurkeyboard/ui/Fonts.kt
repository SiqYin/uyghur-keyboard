package com.siqyin.uyghurkeyboard.ui

import android.content.Context
import android.graphics.Typeface

/**
 * Built-in Uyghur typefaces.
 *
 * UKIJ fonts are distributed by the Uyghur Computer Science Association for free
 * under the SIL Open Font License and LGPL (see ukij.org/fonts). ALKATIP and the
 * Badam-owned faces are NOT included because they are not free to redistribute.
 */
data class FontOption(
    val id: String,
    val label: String,
    val asset: String?,
)

object Fonts {

    val ALL: List<FontOption> = listOf(
        FontOption("system", "System", null),
        FontOption("inchike", "UKIJ Inchike", "fonts/UKIJInichke.ttf"),
        FontOption("kufi", "UKIJ Kufi", "fonts/UKIJKu.ttf"),
        FontOption("kufi_chiwer", "UKIJ Kufi Chiwer", "fonts/ukijkuchi.ttf"),
        FontOption("kufi_yolluq", "UKIJ Kufi Yolluq", "fonts/ukijkuyol.ttf"),
        FontOption("mejnuntal", "UKIJ Mejnuntal", "fonts/UKIJMejT.ttf"),
        FontOption("moy_qelem", "UKIJ Moy Qelem", "fonts/ukijmoyq.ttf"),
        FontOption("qara", "UKIJ Qara", "fonts/ukijqara.ttf"),
        FontOption("qolyazma", "UKIJ Qolyazma", "fonts/UKIJQolyazma.ttf"),
        FontOption("reyhane", "UKIJ Reyhane", "fonts/UKIJRe.ttf"),
        FontOption("ruqi", "UKIJ Ruqi", "fonts/UKIJRu.ttf"),
        FontOption("teilliq", "UKIJ Teilliq", "fonts/UKIJTe.ttf"),
        FontOption("tuz", "UKIJ Tuz", "fonts/UKIJTuz.ttf"),
    )

    fun idOf(index: Int): String = ALL.getOrElse(index) { ALL[0] }.id

    fun indexOf(id: String): Int = ALL.indexOfFirst { it.id == id }.coerceAtLeast(0)

    fun labelOf(id: String): String = ALL.firstOrNull { it.id == id }?.label ?: "System"

    fun load(context: Context, id: String): Typeface {
        val asset = ALL.firstOrNull { it.id == id }?.asset ?: return Typeface.DEFAULT
        return try {
            Typeface.createFromAsset(context.assets, asset)
        } catch (e: Exception) {
            Typeface.DEFAULT
        }
    }
}