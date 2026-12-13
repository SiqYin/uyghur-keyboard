package com.siqyin.uyghurkeyboard.keyboard

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.siqyin.uyghurkeyboard.ui.Palette

/**
 * Vertically scrollable 5-category emoji picker, styled with the active Palette and kept at
 * the same height as the keyboard so switching does not jump. Mirrors the Kaitoosei design.
 */
class EmojiPanelView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onEmojiSelected(emoji: String)
        fun onReturnToLetters()
        fun onOpenSymbols()
        fun onSpace()
        fun onBackspace()
        fun onEnter()
    }

    var listener: Listener? = null

    private var currentCategory = 0
    private var palette: Palette = Palette.light()
    private var panelHeightPx = dp(284)

    private val tabButtons = ArrayList<TextView>(EmojiCatalog.CATEGORIES.size)
    private val divider: View
    private val scrollView: ScrollView
    private val gridContainer: LinearLayout
    private val lettersBtn: TextView
    private val symbolsBtn: TextView
    private val spaceBtn: TextView
    private val backspaceBtn: TextView
    private val enterBtn: TextView

    init {
        orientation = VERTICAL

        val tabRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        EmojiCatalog.CATEGORIES.forEachIndexed { idx, cat ->
            val btn = TextView(context).apply {
                text = cat.icon
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(4), dp(4), dp(4))
                setOnClickListener { selectCategory(idx) }
            }
            tabButtons.add(btn)
            tabRow.addView(btn, LayoutParams(0, dp(34), 1f).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            })
        }
        addView(tabRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)))

        divider = View(context)
        addView(divider, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        gridContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            addView(gridContainer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        addView(scrollView, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        lettersBtn = makeBottomBtn("ABC", 1.6f) { listener?.onReturnToLetters() }
        symbolsBtn = makeBottomBtn("!@#", 1.4f) { listener?.onOpenSymbols() }
        spaceBtn = makeBottomBtn("Space", 3.2f) { listener?.onSpace() }
        backspaceBtn = makeBottomBtn("⌫", 1.6f) { listener?.onBackspace() }
        enterBtn = makeBottomBtn("⏎", 1.8f) { listener?.onEnter() }

        bottomBar.addView(lettersBtn)
        bottomBar.addView(symbolsBtn)
        bottomBar.addView(spaceBtn)
        bottomBar.addView(backspaceBtn)
        bottomBar.addView(enterBtn)
        addView(bottomBar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))

        populateGrid()
        styleViews()
    }

    fun setPanelHeight(heightPx: Int) {
        if (heightPx > 0 && panelHeightPx != heightPx) {
            panelHeightPx = heightPx
            requestLayout()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val exactHeight = MeasureSpec.makeMeasureSpec(panelHeightPx, MeasureSpec.EXACTLY)
        super.onMeasure(widthMeasureSpec, exactHeight)
    }

    fun applyPalette(pal: Palette) {
        palette = pal
        styleViews()
    }

    fun selectCategory(index: Int) {
        val clamped = index.coerceIn(0, EmojiCatalog.CATEGORIES.lastIndex)
        if (currentCategory != clamped) {
            currentCategory = clamped
            populateGrid()
            scrollView.scrollTo(0, 0)
        }
        styleTabs()
    }

    private fun styleViews() {
        setBackgroundColor(palette.background)
        divider.setBackgroundColor(palette.divider)
        styleTabs()

        lettersBtn.setTextColor(palette.accent)
        lettersBtn.background = roundedRect(palette.specialKey, dp(10).toFloat())
        symbolsBtn.setTextColor(palette.accent)
        symbolsBtn.background = roundedRect(palette.specialKey, dp(10).toFloat())
        spaceBtn.setTextColor(palette.text)
        spaceBtn.background = roundedRect(palette.key, dp(10).toFloat())
        backspaceBtn.setTextColor(palette.accent)
        backspaceBtn.background = roundedRect(palette.specialKey, dp(10).toFloat())
        enterBtn.setTextColor(palette.accentOnSurface)
        enterBtn.background = roundedRect(palette.accent, dp(10).toFloat())
    }

    private fun styleTabs() {
        tabButtons.forEachIndexed { idx, btn ->
            val active = idx == currentCategory
            btn.background = roundedRect(if (active) palette.accent else palette.key, dp(10).toFloat())
            btn.alpha = if (active) 1f else 0.85f
        }
    }

    private fun populateGrid() {
        gridContainer.removeAllViews()
        val emojis = EmojiCatalog.CATEGORIES[currentCategory].emojis
        val cols = 8
        var i = 0
        while (i < emojis.size) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            for (c in 0 until cols) {
                val idx = i + c
                if (idx < emojis.size) {
                    val emoji = emojis[idx]
                    val tv = TextView(context).apply {
                        text = emoji
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                        gravity = Gravity.CENTER
                        setOnClickListener { listener?.onEmojiSelected(emoji) }
                    }
                    row.addView(tv, LayoutParams(0, dp(42), 1f))
                } else {
                    row.addView(View(context), LayoutParams(0, dp(42), 1f))
                }
            }
            gridContainer.addView(row, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            i += cols
        }
    }

    private fun makeBottomBtn(label: String, weight: Float, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            setOnClickListener { onClick() }
            layoutParams = LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
        }
    }

    private fun roundedRect(color: Int, radius: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}