package com.siqyin.uyghurkeyboard.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.constraintlayout.widget.ConstraintLayout
import com.siqyin.uyghurkeyboard.R
import com.siqyin.uyghurkeyboard.ui.Palette

/**
 * Tactile text-editing panel modeled directly on Fcitx5-Android's TextEditingUi:
 *  - Left 70%: D-pad directional arrows (Left/Up/Select/Down/Right) + Home / End keys
 *  - Right 30%: Select All / Cut / Copy / Paste / Backspace action keys
 */
class TextEditingPanelView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onMoveLeft(select: Boolean)
        fun onMoveRight(select: Boolean)
        fun onMoveUp(select: Boolean)
        fun onMoveDown(select: Boolean)
        fun onMoveHome(select: Boolean)
        fun onMoveEnd(select: Boolean)
        fun onSelectAll()
        fun onCut()
        fun onCopy()
        fun onPaste()
        fun onBackspace()
        fun onBackToKeyboard()
    }

    var listener: Listener? = null

    private var palette: Palette = Palette.light()
    private var panelHeightPx = dp(240)
    private var selectMode = false

    private val headerBar: LinearLayout
    private val backBtn: ImageButton
    private val titleView: TextView
    private val divider: View
    private val grid: ConstraintLayout

    private val leftBtn: View
    private val upBtn: View
    private val selectBtn: TextView
    private val downBtn: View
    private val rightBtn: View
    private val homeBtn: View
    private val endBtn: View

    private val selectAllBtn: TextView
    private val cutBtn: TextView
    private val copyBtn: TextView
    private val pasteBtn: TextView
    private val backspaceBtn: ImageView

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR

        headerBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        backBtn = ImageButton(context).apply {
            setImageResource(R.drawable.ic_baseline_arrow_back_24)
            contentDescription = context.getString(R.string.key_letters)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { listener?.onBackToKeyboard() }
        }
        titleView = TextView(context).apply {
            text = context.getString(R.string.text_editing_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, dp(8), 0)
        }
        headerBar.addView(backBtn, LayoutParams(dp(40), dp(40)))
        headerBar.addView(titleView, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(headerBar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))

        divider = View(context)
        addView(divider, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        grid = ConstraintLayout(context).apply {
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        leftBtn = makeIconKey(R.drawable.ic_baseline_keyboard_arrow_left_24, repeatable = true) {
            listener?.onMoveLeft(selectMode)
        }
        upBtn = makeIconKey(R.drawable.ic_baseline_keyboard_arrow_up_24, repeatable = true) {
            listener?.onMoveUp(selectMode)
        }
        selectBtn = makeTextKey(context.getString(R.string.edit_select)) {
            selectMode = !selectMode
            styleKeys()
        }
        downBtn = makeIconKey(R.drawable.ic_baseline_keyboard_arrow_down_24, repeatable = true) {
            listener?.onMoveDown(selectMode)
        }
        rightBtn = makeIconKey(R.drawable.ic_baseline_keyboard_arrow_right_24, repeatable = true) {
            listener?.onMoveRight(selectMode)
        }
        homeBtn = makeIconKey(R.drawable.ic_baseline_first_page_24, repeatable = false) {
            listener?.onMoveHome(selectMode)
        }
        endBtn = makeIconKey(R.drawable.ic_baseline_last_page_24, repeatable = false) {
            listener?.onMoveEnd(selectMode)
        }

        selectAllBtn = makeTextKey(context.getString(R.string.edit_select_all)) { listener?.onSelectAll() }
        cutBtn = makeTextKey(context.getString(R.string.edit_cut)) { listener?.onCut() }
        copyBtn = makeTextKey(context.getString(R.string.edit_copy)) { listener?.onCopy() }
        pasteBtn = makeTextKey(context.getString(R.string.edit_paste)) { listener?.onPaste() }
        backspaceBtn = makeIconKey(R.drawable.ic_baseline_backspace_24, repeatable = true) {
            listener?.onBackspace()
        }

        val allViews = listOf(
            leftBtn, upBtn, selectBtn, downBtn, rightBtn, homeBtn, endBtn,
            selectAllBtn, cutBtn, copyBtn, pasteBtn, backspaceBtn,
        )
        allViews.forEach { v ->
            v.id = View.generateViewId()
            grid.addView(v)
        }

        val m = dp(3)
        fun lp(block: ConstraintLayout.LayoutParams.() -> Unit): ConstraintLayout.LayoutParams =
            ConstraintLayout.LayoutParams(0, 0).apply {
                setMargins(m, m, m, m)
                block()
            }

        // Left D-pad section (~70% total width): left, [up/select/down], right above home/end
        leftBtn.layoutParams = lp {
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToTop = homeBtn.id
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToStart = upBtn.id
        }
        upBtn.layoutParams = lp {
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToTop = selectBtn.id
            startToEnd = leftBtn.id
            endToStart = rightBtn.id
        }
        selectBtn.layoutParams = lp {
            topToBottom = upBtn.id
            bottomToTop = downBtn.id
            startToEnd = leftBtn.id
            endToStart = rightBtn.id
        }
        downBtn.layoutParams = lp {
            topToBottom = selectBtn.id
            bottomToTop = homeBtn.id
            startToEnd = leftBtn.id
            endToStart = rightBtn.id
        }
        rightBtn.layoutParams = lp {
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToTop = endBtn.id
            startToEnd = selectBtn.id
            endToStart = copyBtn.id
        }
        homeBtn.layoutParams = lp {
            topToBottom = downBtn.id
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToStart = endBtn.id
            verticalWeight = 0.72f
        }
        endBtn.layoutParams = lp {
            topToBottom = downBtn.id
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            startToEnd = homeBtn.id
            endToStart = backspaceBtn.id
            verticalWeight = 0.72f
        }

        // Right column (30% width)
        selectAllBtn.layoutParams = lp {
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToTop = cutBtn.id
            startToEnd = rightBtn.id
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            matchConstraintPercentWidth = 0.30f
        }
        cutBtn.layoutParams = lp {
            topToBottom = selectAllBtn.id
            bottomToTop = copyBtn.id
            startToEnd = rightBtn.id
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            matchConstraintPercentWidth = 0.30f
        }
        copyBtn.layoutParams = lp {
            topToBottom = cutBtn.id
            bottomToTop = pasteBtn.id
            startToEnd = rightBtn.id
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            matchConstraintPercentWidth = 0.30f
        }
        pasteBtn.layoutParams = lp {
            topToBottom = copyBtn.id
            bottomToTop = backspaceBtn.id
            startToEnd = rightBtn.id
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            matchConstraintPercentWidth = 0.30f
        }
        backspaceBtn.layoutParams = lp {
            topToBottom = pasteBtn.id
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            startToEnd = rightBtn.id
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            matchConstraintPercentWidth = 0.30f
        }

        addView(grid, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        styleViews()
    }

    fun setPanelHeight(heightPx: Int) {
        if (heightPx > 0 && panelHeightPx != heightPx) {
            panelHeightPx = heightPx
            requestLayout()
        }
    }

    fun resetSelectMode() {
        if (selectMode) {
            selectMode = false
            styleKeys()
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

    private fun styleViews() {
        setBackgroundColor(palette.background)
        headerBar.setBackgroundColor(palette.barBackground)
        divider.setBackgroundColor(palette.divider)
        titleView.setTextColor(palette.text)
        backBtn.setColorFilter(palette.text)
        backBtn.background = RippleDrawable(
            ColorStateList.valueOf(palette.keyPressed),
            null,
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) },
        )
        styleKeys()
    }

    private fun styleKeys() {
        val normalKeyViews = listOf(leftBtn, upBtn, downBtn, rightBtn, homeBtn, endBtn)
        for (v in normalKeyViews) {
            v.background = keyRipple(palette.key, palette.keyPressed)
            if (v is ImageView) v.setColorFilter(palette.text)
        }

        if (selectMode) {
            selectBtn.background = keyRipple(palette.accent, palette.keyPressed)
            selectBtn.setTextColor(palette.accentOnSurface)
        } else {
            selectBtn.background = keyRipple(palette.specialKey, palette.specialKeyPressed)
            selectBtn.setTextColor(palette.text)
        }

        val altButtons = listOf(selectAllBtn, cutBtn, copyBtn, pasteBtn)
        for (tv in altButtons) {
            tv.background = keyRipple(palette.specialKey, palette.specialKeyPressed)
            tv.setTextColor(palette.text)
        }
        backspaceBtn.background = keyRipple(palette.specialKey, palette.specialKeyPressed)
        backspaceBtn.setColorFilter(palette.text)
    }

    private fun keyRipple(bg: Int, ripple: Int): RippleDrawable {
        val shape = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(9).toFloat()
        }
        return RippleDrawable(ColorStateList.valueOf(ripple), shape, shape)
    }

    private fun makeTextKey(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener { onClick() }
        }
    }

    private fun makeIconKey(@DrawableRes iconRes: Int, repeatable: Boolean, onTrigger: () -> Unit): ImageView {
        return ImageView(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            if (repeatable) {
                setOnTouchListener { v, ev ->
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            v.isPressed = true
                            onTrigger()
                            val r = object : Runnable {
                                override fun run() {
                                    onTrigger()
                                    repeatHandler.postDelayed(this, 75L)
                                }
                            }
                            repeatRunnable = r
                            repeatHandler.postDelayed(r, 380L)
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            v.isPressed = false
                            repeatRunnable?.let { repeatHandler.removeCallbacks(it) }
                            repeatRunnable = null
                            true
                        }
                        else -> false
                    }
                }
            } else {
                setOnClickListener { onTrigger() }
            }
        }
    }

    override fun onDetachedFromWindow() {
        repeatHandler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
