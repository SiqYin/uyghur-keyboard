package com.siqyin.uyghurkeyboard.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.siqyin.uyghurkeyboard.R
import com.siqyin.uyghurkeyboard.engine.Candidate
import com.siqyin.uyghurkeyboard.ui.Palette

/**
 * Unified 44dp Material You top toolbar (modeled on Fcitx5-Android KbdUiBar):
 *  - Idle mode: sleek UEY/ULY script toggle pill + crisp vector icon tools (Emoji, Clipboard, Text Editing, Settings)
 *  - Candidate / prediction mode: Tools switch button + preedit badge + horizontally scrollable candidates
 *    (top candidate highlighted in tonal pill, hairline dividers) + Expand/Collapse grid button
 */
class KbdToolbarView(context: Context) : LinearLayout(context) {

    enum class ActiveTool { NONE, EMOJI, CLIPBOARD, EDITING }

    interface Listener {
        fun onToggleScript()
        fun onOpenEmoji()
        fun onOpenClipboard()
        fun onOpenEditing()
        fun onOpenSettings()
        fun onPickCandidate(candidate: Candidate)
        fun onPickPrediction(candidate: Candidate)
        fun onToggleCandidateExpand()
        fun onBackToTools()
    }

    var listener: Listener? = null

    private var palette: Palette = Palette.light()
    private var activeTool: ActiveTool = ActiveTool.NONE
    private var isUyghurScreen: Boolean = true
    private var isUly: Boolean = false
    private var expandedCandidates = false

    private val barContainer: FrameLayout
    private val toolsStrip: LinearLayout
    private val scriptBadge: TextView
    private val emojiBtn: ImageButton
    private val clipBtn: ImageButton
    private val editBtn: ImageButton
    private val settingsBtn: ImageButton

    private val candidateStrip: LinearLayout
    private val backToolsBtn: ImageButton
    private val preeditBadge: TextView
    private val candScroll: HorizontalScrollView
    private val candRow: LinearLayout
    private val expandBtn: ImageButton
    private val statusBanner: TextView
    private val statusHideRunnable = Runnable { hideStatus() }

    private val bottomDivider: View

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR

        barContainer = FrameLayout(context)

        // Idle quick-tools row
        toolsStrip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(2), dp(8), dp(2))
        }
        scriptBadge = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(5), dp(12), dp(5))
            setOnClickListener {
                bounceView(it)
                listener?.onToggleScript()
            }
        }
        val spacer = View(context)
        emojiBtn = makeToolButton(R.drawable.ic_baseline_tag_faces_24, context.getString(R.string.key_symbols)) {
            listener?.onOpenEmoji()
        }
        clipBtn = makeToolButton(R.drawable.ic_clipboard, context.getString(R.string.key_clipboard)) {
            listener?.onOpenClipboard()
        }
        editBtn = makeToolButton(R.drawable.ic_cursor_pad_24, context.getString(R.string.text_editing_title)) {
            listener?.onOpenEditing()
        }
        settingsBtn = makeToolButton(R.drawable.ic_baseline_settings_24, context.getString(R.string.settings_title)) {
            listener?.onOpenSettings()
        }

        toolsStrip.addView(scriptBadge, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)))
        toolsStrip.addView(spacer, LayoutParams(0, 1, 1f))
        val btnSize = dp(38)
        val btnGap = dp(4)
        for (btn in listOf(emojiBtn, clipBtn, editBtn, settingsBtn)) {
            toolsStrip.addView(btn, LayoutParams(btnSize, btnSize).apply { marginStart = btnGap })
        }

        // Candidate / prediction row
        candidateStrip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        backToolsBtn = makeToolButton(R.drawable.ic_baseline_keyboard_24, context.getString(R.string.key_letters)) {
            listener?.onBackToTools()
        }
        preeditBadge = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(3), dp(8), dp(3))
            visibility = View.GONE
        }
        candRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        candScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(candRow, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        expandBtn = makeToolButton(R.drawable.ic_baseline_expand_more_24, "Expand") {
            listener?.onToggleCandidateExpand()
        }.apply {
            visibility = View.GONE
        }

        candidateStrip.addView(backToolsBtn, LayoutParams(dp(36), dp(36)))
        candidateStrip.addView(preeditBadge, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(2)
            marginEnd = dp(4)
        })
        candidateStrip.addView(candScroll, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        candidateStrip.addView(expandBtn, LayoutParams(dp(36), dp(36)))

        statusBanner = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(5), dp(14), dp(5))
            visibility = View.GONE
            isClickable = false
            isFocusable = false
        }

        barContainer.addView(toolsStrip, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))
        barContainer.addView(candidateStrip, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))
        barContainer.addView(
            statusBanner,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )
        addView(barContainer, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))

        bottomDivider = View(context)
        addView(bottomDivider, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        styleViews()
    }

    fun applyPalette(pal: Palette) {
        palette = pal
        styleViews()
    }

    fun setState(uyghurScreen: Boolean, uly: Boolean, tool: ActiveTool) {
        isUyghurScreen = uyghurScreen
        isUly = uly
        activeTool = tool
        styleViews()
    }

    fun setExpanded(expanded: Boolean) {
        expandedCandidates = expanded
        expandBtn.setImageResource(
            if (expanded) R.drawable.ic_baseline_expand_less_24 else R.drawable.ic_baseline_expand_more_24,
        )
    }

    fun showTransientStatus(message: String, durationMs: Long = 1800L) {
        removeCallbacks(statusHideRunnable)
        statusBanner.animate().cancel()
        statusBanner.text = message
        statusBanner.alpha = 0f
        statusBanner.visibility = View.VISIBLE
        statusBanner.animate()
            .alpha(1f)
            .setDuration(110L)
            .setInterpolator(FastOutSlowInInterpolator())
            .start()
        postDelayed(statusHideRunnable, durationMs)
    }

    fun hideStatus() {
        removeCallbacks(statusHideRunnable)
        statusBanner.animate().cancel()
        statusBanner.visibility = View.GONE
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(statusHideRunnable)
        super.onDetachedFromWindow()
    }

    fun showTools() {
        hideStatus()
        expandedCandidates = false
        crossfadeStrips(showCandidates = false)
        styleViews()
    }

    fun showCandidates(raw: String, items: List<Candidate>, expandable: Boolean) {
        hideStatus()
        if (items.isEmpty() && raw.isEmpty()) {
            showTools()
            return
        }
        crossfadeStrips(showCandidates = true)

        if (raw.isNotEmpty()) {
            preeditBadge.text = raw
            preeditBadge.visibility = View.VISIBLE
        } else {
            preeditBadge.visibility = View.GONE
        }

        expandBtn.visibility = if (expandable) View.VISIBLE else View.GONE
        expandBtn.setImageResource(
            if (expandedCandidates) R.drawable.ic_baseline_expand_less_24 else R.drawable.ic_baseline_expand_more_24,
        )

        candRow.removeAllViews()
        items.forEachIndexed { idx, item ->
            if (idx > 0) candRow.addView(makeHairlineDivider())
            val tv = TextView(context).apply {
                text = item.display
                textDirection = if (isUly) View.TEXT_DIRECTION_LTR else View.TEXT_DIRECTION_RTL
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
                typeface = if (idx == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (idx == 0) palette.chipActiveText else palette.text)
                setPadding(dp(13), dp(5), dp(13), dp(5))
                val shape = GradientDrawable().apply {
                    setColor(if (idx == 0) palette.chipActiveBackground else Color.TRANSPARENT)
                    cornerRadius = dp(999).toFloat()
                }
                background = RippleDrawable(ColorStateList.valueOf(palette.keyPressed), shape, shape)
                setOnClickListener {
                    bounceView(it)
                    listener?.onPickCandidate(item)
                }
            }
            candRow.addView(tv, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            })
        }
        candScroll.scrollTo(0, 0)
    }

    fun showPredictions(items: List<Candidate>) {
        hideStatus()
        if (items.isEmpty()) {
            showTools()
            return
        }
        crossfadeStrips(showCandidates = true)
        preeditBadge.visibility = View.GONE
        expandBtn.visibility = View.GONE

        candRow.removeAllViews()
        items.forEachIndexed { idx, item ->
            if (idx > 0) candRow.addView(makeHairlineDivider())
            val tv = TextView(context).apply {
                text = item.display
                textDirection = if (isUly) View.TEXT_DIRECTION_LTR else View.TEXT_DIRECTION_RTL
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = if (idx == 0 && !item.isSuffix) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (idx == 0 && !item.isSuffix) palette.chipActiveText else palette.text)
                setPadding(dp(13), dp(5), dp(13), dp(5))
                val shape = GradientDrawable().apply {
                    setColor(if (idx == 0 && !item.isSuffix) palette.chipActiveBackground else Color.TRANSPARENT)
                    cornerRadius = dp(999).toFloat()
                }
                background = RippleDrawable(ColorStateList.valueOf(palette.keyPressed), shape, shape)
                setOnClickListener {
                    bounceView(it)
                    listener?.onPickPrediction(item)
                }
            }
            candRow.addView(tv, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            })
        }
        candScroll.scrollTo(0, 0)
    }

    private fun crossfadeStrips(showCandidates: Boolean) {
        val incoming = if (showCandidates) candidateStrip else toolsStrip
        val outgoing = if (showCandidates) toolsStrip else candidateStrip
        if (incoming.visibility == View.VISIBLE && outgoing.visibility == View.GONE) return
        val shift = dp(6).toFloat()
        outgoing.animate().cancel()
        incoming.animate().cancel()
        outgoing.visibility = View.GONE
        outgoing.alpha = 1f
        outgoing.translationY = 0f

        incoming.alpha = 0f
        incoming.translationY = if (showCandidates) shift else -shift
        incoming.visibility = View.VISIBLE
        incoming.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(140L)
            .setInterpolator(FastOutSlowInInterpolator())
            .start()
    }

    private fun bounceView(v: View) {
        v.animate().cancel()
        v.scaleX = 0.90f
        v.scaleY = 0.90f
        v.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(220L)
            .setInterpolator(OvershootInterpolator(1.8f))
            .start()
    }

    private fun styleViews() {
        barContainer.setBackgroundColor(palette.barBackground)
        bottomDivider.setBackgroundColor(palette.divider)

        if (isUyghurScreen) {
            scriptBadge.visibility = View.VISIBLE
            scriptBadge.text = if (isUly) "ULY ⇄ UEY" else "UEY ⇄ ULY"
            scriptBadge.setTextColor(palette.chipActiveText)
            val pill = GradientDrawable().apply {
                setColor(palette.chipActiveBackground)
                cornerRadius = dp(999).toFloat()
            }
            scriptBadge.background = RippleDrawable(ColorStateList.valueOf(palette.keyPressed), pill, pill)
        } else {
            scriptBadge.visibility = View.VISIBLE
            scriptBadge.text = "EN ⇄ UG"
            scriptBadge.setTextColor(palette.text)
            val pill = GradientDrawable().apply {
                setColor(palette.chipBackground)
                cornerRadius = dp(999).toFloat()
            }
            scriptBadge.background = RippleDrawable(ColorStateList.valueOf(palette.keyPressed), pill, pill)
        }

        styleToolIcon(emojiBtn, activeTool == ActiveTool.EMOJI)
        styleToolIcon(clipBtn, activeTool == ActiveTool.CLIPBOARD)
        styleToolIcon(editBtn, activeTool == ActiveTool.EDITING)
        styleToolIcon(settingsBtn, false)

        backToolsBtn.setColorFilter(palette.hintText)
        backToolsBtn.background = circleRipple(false)
        expandBtn.setColorFilter(palette.text)
        expandBtn.background = circleRipple(false)

        preeditBadge.setTextColor(palette.accent)
        preeditBadge.background = GradientDrawable().apply {
            setColor(palette.chipBackground)
            cornerRadius = dp(8).toFloat()
        }

        statusBanner.setTextColor(palette.chipActiveText)
        statusBanner.background = GradientDrawable().apply {
            setColor(palette.chipActiveBackground)
            cornerRadius = dp(999).toFloat()
            setStroke(dp(1), palette.accent)
        }
    }

    private fun styleToolIcon(btn: ImageButton, active: Boolean) {
        btn.setColorFilter(if (active) palette.chipActiveText else palette.text)
        btn.background = circleRipple(active)
    }

    private fun circleRipple(active: Boolean): RippleDrawable {
        val bg = if (active) {
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(palette.chipActiveBackground) }
        } else {
            null
        }
        val mask = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
        return RippleDrawable(ColorStateList.valueOf(palette.keyPressed), bg, mask)
    }

    private fun makeHairlineDivider(): View = View(context).apply {
        setBackgroundColor(palette.divider)
        layoutParams = LayoutParams(dp(1), dp(18)).apply {
            gravity = Gravity.CENTER_VERTICAL
            marginStart = dp(2)
            marginEnd = dp(2)
        }
    }

    private fun makeToolButton(@DrawableRes resId: Int, desc: String, onClick: () -> Unit): ImageButton {
        return ImageButton(context).apply {
            setImageResource(resId)
            contentDescription = desc
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
