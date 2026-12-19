package com.siqyin.uyghurkeyboard.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import com.siqyin.uyghurkeyboard.R
import com.siqyin.uyghurkeyboard.ui.Palette

/**
 * Balanced Material You Cursor Control panel:
 *  - Compact header with Back button and localized title ("Cursor Control" / "光标控制")
 *  - Left 54%: Sculpted 3x3 Cross D-Pad inside a subtle tonal surface card
 *      * Top/Bottom: Up / Down (tap 1 line, hold to repeat)
 *      * Middle: Left (tap 1 char, long-press jump to start) | Select toggle | Right (tap 1 char, long-press jump to end)
 *  - Right 46%: Balanced 3-row action grid matching the exact row height of the D-Pad
 *      * Row 1: Select All | Copy
 *      * Row 2: Cut        | Paste
 *      * Row 3: Repeatable Backspace
 */
class TextEditingPanelView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onMoveLeft(select: Boolean)
        fun onMoveRight(select: Boolean)
        fun onJumpLeft(select: Boolean)
        fun onJumpRight(select: Boolean)
        fun onMoveUp(select: Boolean)
        fun onMoveDown(select: Boolean)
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
    private val bodyRow: LinearLayout
    private val dpadCard: LinearLayout

    private val upBtn: ImageView
    private val downBtn: ImageView
    private val leftKeyContainer: FrameLayout
    private val leftIcon: ImageView
    private val leftHint: TextView
    private val rightKeyContainer: FrameLayout
    private val rightIcon: ImageView
    private val rightHint: TextView
    private val selectBtn: TextView

    private val selectAllBtn: TextView
    private val copyBtn: TextView
    private val cutBtn: TextView
    private val pasteBtn: TextView
    private val backspaceBtn: ImageView

    private val handler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null
    private var longPressRunnable: Runnable? = null

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR

        // Compact 40dp header
        headerBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(2), dp(12), dp(2))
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), 0, dp(6), 0)
        }
        headerBar.addView(backBtn, LayoutParams(dp(36), dp(36)))
        headerBar.addView(titleView, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(headerBar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)))

        divider = View(context)
        addView(divider, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        // Main two-column balanced body
        bodyRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        // Left zone: Sculpted Cross D-Pad inside subtle tonal card (54% width)
        dpadCard = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        upBtn = makeRepeatableIconKey(R.drawable.ic_baseline_keyboard_arrow_up_24, intervalMs = 75L) {
            listener?.onMoveUp(selectMode)
        }
        downBtn = makeRepeatableIconKey(R.drawable.ic_baseline_keyboard_arrow_down_24, intervalMs = 75L) {
            listener?.onMoveDown(selectMode)
        }

        val leftTriple = makeTapOrJumpKey(
            iconRes = R.drawable.ic_baseline_keyboard_arrow_left_24,
            cornerHint = "⇤",
            hintGravity = Gravity.TOP or Gravity.START,
            onTap = { listener?.onMoveLeft(selectMode) },
            onLongJump = { listener?.onJumpLeft(selectMode) },
        )
        leftKeyContainer = leftTriple.first
        leftIcon = leftTriple.second
        leftHint = leftTriple.third

        val rightTriple = makeTapOrJumpKey(
            iconRes = R.drawable.ic_baseline_keyboard_arrow_right_24,
            cornerHint = "⇥",
            hintGravity = Gravity.TOP or Gravity.END,
            onTap = { listener?.onMoveRight(selectMode) },
            onLongJump = { listener?.onJumpRight(selectMode) },
        )
        rightKeyContainer = rightTriple.first
        rightIcon = rightTriple.second
        rightHint = rightTriple.third

        selectBtn = makeTextKey(context.getString(R.string.edit_select)) {
            selectMode = !selectMode
            styleKeys()
        }

        val gap = dp(6)
        val dpadRow1 = LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(View(context), LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            addView(upBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f).apply {
                marginStart = gap
                marginEnd = gap
            })
            addView(View(context), LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        val dpadRow2 = LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(leftKeyContainer, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            addView(selectBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f).apply {
                marginStart = gap
                marginEnd = gap
            })
            addView(rightKeyContainer, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        val dpadRow3 = LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(View(context), LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            addView(downBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f).apply {
                marginStart = gap
                marginEnd = gap
            })
            addView(View(context), LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }

        dpadCard.addView(dpadRow1, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        dpadCard.addView(dpadRow2, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = gap
            bottomMargin = gap
        })
        dpadCard.addView(dpadRow3, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Right zone: Balanced 3-row action grid (46% width)
        val rightCol = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(0, dp(2), 0, dp(2))
        }

        selectAllBtn = makeTextKey(context.getString(R.string.edit_select_all)) { listener?.onSelectAll() }
        copyBtn = makeTextKey(context.getString(R.string.edit_copy)) { listener?.onCopy() }
        cutBtn = makeTextKey(context.getString(R.string.edit_cut)) { listener?.onCut() }
        pasteBtn = makeTextKey(context.getString(R.string.edit_paste)) { listener?.onPaste() }
        backspaceBtn = makeRepeatableIconKey(R.drawable.ic_baseline_backspace_24, intervalMs = 65L) {
            listener?.onBackspace()
        }

        val actionRow1 = LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(selectAllBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = gap / 2 })
            addView(copyBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = gap / 2 })
        }
        val actionRow2 = LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(cutBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = gap / 2 })
            addView(pasteBtn, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = gap / 2 })
        }

        rightCol.addView(actionRow1, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        rightCol.addView(actionRow2, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = gap
            bottomMargin = gap
        })
        rightCol.addView(backspaceBtn, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        bodyRow.addView(dpadCard, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.54f).apply {
            marginEnd = dp(8)
        })
        bodyRow.addView(rightCol, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.46f))
        addView(bodyRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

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
        dpadCard.background = GradientDrawable().apply {
            setColor(palette.barBackground)
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), palette.cardStroke)
        }
        styleKeys()
    }

    private fun styleKeys() {
        upBtn.background = keyRipple(palette.key, palette.keyPressed, strokeColor = palette.cardStroke)
        upBtn.setColorFilter(palette.text)

        downBtn.background = keyRipple(palette.key, palette.keyPressed, strokeColor = palette.cardStroke)
        downBtn.setColorFilter(palette.text)

        leftKeyContainer.background = keyRipple(palette.key, palette.keyPressed, strokeColor = palette.cardStroke)
        leftIcon.setColorFilter(palette.text)
        leftHint.setTextColor(palette.hintText)

        rightKeyContainer.background = keyRipple(palette.key, palette.keyPressed, strokeColor = palette.cardStroke)
        rightIcon.setColorFilter(palette.text)
        rightHint.setTextColor(palette.hintText)

        if (selectMode) {
            selectBtn.background = keyRipple(palette.accent, palette.keyPressed, radiusDp = 14)
            selectBtn.setTextColor(palette.accentOnSurface)
        } else {
            selectBtn.background = keyRipple(palette.chipBackground, palette.specialKeyPressed, radiusDp = 14)
            selectBtn.setTextColor(palette.text)
        }

        val actionButtons = listOf(selectAllBtn, copyBtn, cutBtn, pasteBtn)
        for (tv in actionButtons) {
            tv.background = keyRipple(palette.cardBackground, palette.keyPressed, strokeColor = palette.cardStroke)
            tv.setTextColor(palette.text)
        }

        backspaceBtn.background = keyRipple(palette.specialKey, palette.specialKeyPressed)
        backspaceBtn.setColorFilter(palette.text)
    }

    private fun keyRipple(
        bg: Int,
        ripple: Int,
        radiusDp: Int = 12,
        strokeColor: Int? = null,
    ): RippleDrawable {
        val shape = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != null) setStroke(dp(1), strokeColor)
        }
        return RippleDrawable(ColorStateList.valueOf(ripple), shape, shape)
    }

    private fun makeTextKey(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(6), 0, dp(6), 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener { onClick() }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeTapOrJumpKey(
        @DrawableRes iconRes: Int,
        cornerHint: String,
        hintGravity: Int,
        onTap: () -> Unit,
        onLongJump: () -> Unit,
    ): Triple<FrameLayout, ImageView, TextView> {
        val box = FrameLayout(context)
        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }
        val hint = TextView(context).apply {
            text = cornerHint
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setPadding(dp(5), dp(3), dp(5), dp(3))
        }
        box.addView(icon, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        box.addView(hint, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, hintGravity))

        var longTriggered = false
        box.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    longTriggered = false
                    cancelTimers()
                    val r = Runnable {
                        longTriggered = true
                        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onLongJump()
                    }
                    longPressRunnable = r
                    handler.postDelayed(r, LONG_PRESS_JUMP_MS)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    cancelTimers()
                    if (!longTriggered) {
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    cancelTimers()
                    true
                }
                else -> false
            }
        }
        return Triple(box, icon, hint)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeRepeatableIconKey(
        @DrawableRes iconRes: Int,
        intervalMs: Long,
        onTrigger: () -> Unit,
    ): ImageView {
        return ImageView(context).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.isPressed = true
                        cancelTimers()
                        onTrigger()
                        val r = object : Runnable {
                            override fun run() {
                                onTrigger()
                                handler.postDelayed(this, intervalMs)
                            }
                        }
                        repeatRunnable = r
                        handler.postDelayed(r, 360L)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.isPressed = false
                        cancelTimers()
                        true
                    }
                    else -> false
                }
            }
        }
    }

    private fun cancelTimers() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null
        longPressRunnable?.let { handler.removeCallbacks(it) }
        longPressRunnable = null
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        repeatRunnable = null
        longPressRunnable = null
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val LONG_PRESS_JUMP_MS = 360L
    }
}
