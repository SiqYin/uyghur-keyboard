package com.siqyin.uyghurkeyboard.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.siqyin.uyghurkeyboard.R
import com.siqyin.uyghurkeyboard.ui.Palette
import kotlin.math.abs

/**
 * High-polish Material You self-drawn keyboard:
 *  - Rounded tactile keys with subtle bottom shadow & tonal press states
 *  - Material vector icons for Shift (none/once/capsLock), Backspace, Enter (action-aware), Globe, Emoji
 *  - Corner hint labels for long-press symbols
 *  - Floating key preview bubble above pressed keys
 *  - Interactive horizontal long-press popup picker for multi-option keys
 *  - Spacebar swipe cursor movement & Backspace left-swipe delete-word
 *  - Strictly LTR (never mirrors under an RTL system)
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    interface Listener {
        fun onKeyTap(key: KeyDef)
        fun onKeyLongPress(key: KeyDef): Boolean
        fun onCursorMove(delta: Int)
        fun onDeleteWord()
        fun onDeleteAllBeforeCursor()
        fun onUndoDelete()
    }

    var listener: Listener? = null

    var palette: Palette = Palette.light()
        set(value) {
            field = value
            invalidate()
        }

    var shifted: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var capsLock: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var imeAction: Int = EditorInfo.IME_ACTION_NONE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var typeface: Typeface = Typeface.DEFAULT
        set(value) {
            field = value
            keyPaint.typeface = value
            invalidate()
        }

    var heightScale: Float = 1.0f
        set(value) {
            val clamped = value.coerceIn(0.8f, 1.25f)
            if (field != clamped) {
                field = clamped
                layoutDirty = true
                requestLayout()
                invalidate()
            }
        }

    var showNumberRow: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                layoutDirty = true
                requestLayout()
                invalidate()
            }
        }

    var showPreviewPopup: Boolean = true

    var labelOverrides: Map<Int, String> = emptyMap()
        set(value) {
            field = value
            invalidate()
        }

    var rows: List<List<KeyDef>> = emptyList()
        set(value) {
            field = value
            pressedKey = null
            layoutDirty = true
            dismissAllPopups()
            requestLayout()
            invalidate()
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }
    private val iconCache = HashMap<Int, Drawable>()

    private data class KeyBox(val key: KeyDef, val rect: RectF, val rowIndex: Int)
    private val keyBoxes = ArrayList<KeyBox>()
    private var layoutDirty = true
    private var lastLayoutWidth = 0
    private val drawRectScratch = RectF()
    private val shadowRectScratch = RectF()

    private var pressedKey: KeyDef? = null
    private var pressedRect: RectF? = null
    private var longPressFired = false
    private var repeatRunnable: Runnable? = null
    private var repeatFired = false
    private var repeatCount = 0

    // Spacebar cursor gesture & backspace swipe gestures (up=clear, down=undo, left=delete word)
    private var downX = 0f
    private var downY = 0f
    private var lastSpaceStepX = 0f
    private var spaceMovedCursor = false
    private var backspaceGestureConsumed = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    // Floating popups
    private var previewPopup: PopupWindow? = null
    private var previewLabel: TextView? = null
    private var optionsPopup: PopupWindow? = null
    private var optionViews: List<TextView> = emptyList()
    private var activeOptionIndex = -1
    private var activePopupOptions: List<String> = emptyList()

    private val handler = Handler(Looper.getMainLooper())

    private val baseRowGap = dp(5f)
    private val baseKeyGap = dp(4.5f)
    private val baseRowHeight = dp(52f)
    private val baseNumRowHeight = dp(38f)
    private val sidePadding = dp(4f)
    private val topBottomPad = dp(6f)
    private val corner = dp(10f)
    private val shadowOffset = dp(1.5f)

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
    private fun dpInt(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rowHeightAt(rowIndex: Int): Float =
        if (showNumberRow && rowIndex == 0) baseNumRowHeight * heightScale else baseRowHeight * heightScale

    fun computeDesiredHeightPx(): Int {
        if (rows.isEmpty()) return (baseRowHeight * 4 * heightScale + baseRowGap * 3 + topBottomPad * 2).toInt()
        var h = topBottomPad * 2
        for (idx in rows.indices) {
            h += rowHeightAt(idx)
            if (idx < rows.lastIndex) h += baseRowGap
        }
        return h.toInt().coerceAtLeast(1)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val wanted = computeDesiredHeightPx()
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else {
            wanted
        }
        setMeasuredDimension(width, height)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw || h != oldh) {
            layoutDirty = true
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (layoutDirty || width != lastLayoutWidth) {
            layoutKeys(width)
            layoutDirty = false
            lastLayoutWidth = width
        }
        fillPaint.color = palette.background
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)

        for (box in keyBoxes) {
            val key = box.key
            val rect = box.rect
            val isPressed = key == pressedKey
            val shiftActive = key.code == KeyDef.CODE_SHIFT && (shifted || capsLock)
            val isEnter = key.code == KeyDef.CODE_ENTER
            val isSpace = key.code == KeyDef.CODE_SPACE

            // Subtle tactile press inset so pressed keys feel springy without layout jitter
            if (isPressed) {
                val inset = dp(1.2f)
                drawRectScratch.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset * 0.4f)
            } else {
                drawRectScratch.set(rect)
            }

            // Bottom subtle elevation shadow
            val keyRadius = when {
                isEnter || isSpace -> (drawRectScratch.height() / 2f).coerceAtMost(dp(22f))
                else -> corner
            }
            if (!isPressed) {
                shadowRectScratch.set(
                    drawRectScratch.left,
                    drawRectScratch.top + shadowOffset,
                    drawRectScratch.right,
                    drawRectScratch.bottom + shadowOffset,
                )
                shadowPaint.color = palette.keyShadow
                canvas.drawRoundRect(shadowRectScratch, keyRadius, keyRadius, shadowPaint)
            }

            // Key body fill
            fillPaint.color = when {
                isPressed && key.isText -> palette.keyPressed
                isPressed && isEnter -> adjustAlpha(palette.accent, 0.85f)
                isPressed -> palette.specialKeyPressed
                isEnter -> palette.accent
                shiftActive -> palette.accent
                !key.isText && !isSpace -> palette.specialKey
                else -> palette.key
            }
            canvas.drawRoundRect(drawRectScratch, keyRadius, keyRadius, fillPaint)

            val fgColor = when {
                isEnter -> palette.accentOnSurface
                shiftActive -> palette.accentOnSurface
                key.code == KeyDef.CODE_SPACE -> palette.hintText
                !key.isText -> palette.text
                else -> palette.text
            }

            // Icon rendering for special keys
            val resolvedIconRes = resolveIconRes(key)
            if (resolvedIconRes != null) {
                val drawable = getOrLoadIcon(resolvedIconRes)
                if (drawable != null) {
                    val iconSize = when (key.code) {
                        KeyDef.CODE_SPACE -> dpInt(20)
                        KeyDef.CODE_EMOJI -> dpInt(20)
                        else -> dpInt(21)
                    }
                    val cx = rect.centerX().toInt()
                    val cy = rect.centerY().toInt()
                    val d = drawable.mutate()
                    DrawableCompat.setTint(d, fgColor)
                    d.setBounds(cx - iconSize / 2, cy - iconSize / 2, cx + iconSize / 2, cy + iconSize / 2)
                    d.draw(canvas)
                    continue
                }
            }

            // Text label
            val label = displayLabel(key)
            if (label.isNotBlank()) {
                keyPaint.typeface = if (key.isText && key.code != KeyDef.CODE_SPACE) typeface else Typeface.DEFAULT_BOLD
                keyPaint.color = fgColor
                keyPaint.textSize = when {
                    key.code == KeyDef.CODE_SPACE -> dp(13f)
                    label.length >= 4 -> dp(13f)
                    label.length >= 2 -> dp(15.5f)
                    box.rowIndex == 0 && showNumberRow -> dp(18.5f)
                    else -> dp(21f)
                }
                val baseline = rect.centerY() - (keyPaint.descent() + keyPaint.ascent()) / 2f
                canvas.drawText(label, rect.centerX(), baseline, keyPaint)
            }

            // Corner hint character for multi-option keys
            val hint = key.hint
            if (hint != null && key.isText && hint != "\u200c") {
                hintPaint.color = palette.hintText
                hintPaint.textSize = dp(9.5f)
                canvas.drawText(hint, rect.right - dp(4f), rect.top + dp(11f), hintPaint)
            }
        }
    }

    private fun resolveIconRes(key: KeyDef): Int? = when (key.code) {
        KeyDef.CODE_SHIFT -> when {
            capsLock -> R.drawable.ic_capslock_lock
            shifted -> R.drawable.ic_capslock_once
            else -> R.drawable.ic_capslock_none
        }
        KeyDef.CODE_ENTER -> when (imeAction) {
            EditorInfo.IME_ACTION_SEARCH -> R.drawable.ic_baseline_search_24
            EditorInfo.IME_ACTION_SEND -> R.drawable.ic_baseline_send_24
            EditorInfo.IME_ACTION_DONE -> R.drawable.ic_baseline_done_24
            EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_GO -> R.drawable.ic_baseline_arrow_forward_24
            else -> R.drawable.ic_baseline_keyboard_return_24
        }
        else -> key.iconRes
    }

    private fun getOrLoadIcon(resId: Int): Drawable? {
        return iconCache[resId] ?: ContextCompat.getDrawable(context, resId)?.also {
            iconCache[resId] = it
        }
    }

    private fun displayLabel(key: KeyDef): String {
        if (!key.isText) {
            val c = key.code
            if (c != null && labelOverrides.containsKey(c)) return labelOverrides.getValue(c)
            return key.label
        }
        if (shifted || capsLock) {
            key.upper?.let { return it }
            if (key.label.length == 1 && key.label[0] in 'a'..'z') return key.label.uppercase()
        }
        return key.label
    }

    private fun layoutKeys(width: Int) {
        keyBoxes.clear()
        if (rows.isEmpty() || width <= 0) return
        var y = topBottomPad
        for ((rowIdx, row) in rows.withIndex()) {
            val rh = rowHeightAt(rowIdx)
            if (row.isEmpty()) {
                y += rh + baseRowGap
                continue
            }
            val totalWeight = row.fold(0f) { acc, key -> acc + key.weight }
            val available = width - sidePadding * 2 - baseKeyGap * (row.size - 1)
            // Keep 10-letter center rows gently padded or proportional if narrower than 11
            var x = sidePadding
            for (key in row) {
                val keyWidth = available * key.weight / totalWeight
                keyBoxes.add(KeyBox(key, RectF(x, y, x + keyWidth, y + rh - shadowOffset), rowIdx))
                x += keyWidth + baseKeyGap
            }
            y += rh + baseRowGap
        }
    }

    private fun findKeyBox(x: Float, y: Float): KeyBox? {
        for (box in keyBoxes) {
            if (box.rect.contains(x, y)) return box
        }
        return null
    }

    // MARK: Popups (Preview Bubble & Long-Press Options)

    private fun showKeyPreview(box: KeyBox) {
        if (!showPreviewPopup || !box.key.isText) {
            dismissPreview()
            return
        }
        val labelText = displayLabel(box.key)
        if (labelText.isBlank()) return

        val tv = previewLabel ?: TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = this@KeyboardView.typeface
            elevation = dp(4f)
            previewLabel = this
        }
        tv.text = labelText
        tv.setTextColor(palette.popupText)
        tv.typeface = typeface
        tv.background = GradientDrawable().apply {
            setColor(palette.popupBackground)
            cornerRadius = dp(10f)
            setStroke(dpInt(1), palette.cardStroke)
        }

        val pw = (box.rect.width() * 1.35f).toInt().coerceAtLeast(dpInt(44))
        val ph = dpInt(56)
        val popup = previewPopup ?: PopupWindow(tv, pw, ph, false).apply {
            isTouchable = false
            isClippingEnabled = false
            previewPopup = this
        }
        popup.width = pw
        popup.height = ph

        val loc = IntArray(2)
        getLocationInWindow(loc)
        val px = (loc[0] + box.rect.centerX() - pw / 2f).toInt()
        val py = (loc[1] + box.rect.top - ph - dp(4f)).toInt()
        if (popup.isShowing) {
            popup.update(px, py, pw, ph)
        } else if (windowToken != null) {
            tv.scaleX = 0.86f
            tv.scaleY = 0.86f
            tv.alpha = 0.25f
            popup.showAtLocation(this, Gravity.NO_GRAVITY, px, py)
            tv.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(85L)
                .setInterpolator(OvershootInterpolator(1.3f))
                .start()
        }
    }

    private fun dismissPreview() {
        previewPopup?.dismiss()
    }

    private fun showOptionsPopup(box: KeyBox) {
        val opts = box.key.popupOptions
        if (opts.isEmpty() || windowToken == null) return
        dismissPreview()

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpInt(6), dpInt(6), dpInt(6), dpInt(6))
            background = GradientDrawable().apply {
                setColor(palette.popupBackground)
                cornerRadius = dp(12f)
                setStroke(dpInt(1), palette.cardStroke)
            }
            elevation = dp(6f)
        }
        val views = ArrayList<TextView>(opts.size)
        val cellW = dpInt(38)
        val cellH = dpInt(42)
        for (opt in opts) {
            val tv = TextView(context).apply {
                text = if (opt == "\u200c") "ZWNJ" else opt
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (opt == "\u200c") 11f else 20f)
                gravity = Gravity.CENTER
                typeface = this@KeyboardView.typeface
            }
            views.add(tv)
            row.addView(tv, LinearLayout.LayoutParams(cellW, cellH))
        }
        optionViews = views
        activePopupOptions = opts
        activeOptionIndex = 0
        styleOptionSelection()

        val totalW = cellW * opts.size + dpInt(12)
        val totalH = cellH + dpInt(12)
        val pop = PopupWindow(row, totalW, totalH, false).apply {
            isTouchable = false
            isClippingEnabled = false
        }
        optionsPopup?.dismiss()
        optionsPopup = pop

        val loc = IntArray(2)
        getLocationInWindow(loc)
        val px = (loc[0] + box.rect.centerX() - totalW / 2f).toInt()
            .coerceIn(loc[0] + dpInt(4), (loc[0] + width - totalW - dpInt(4)).coerceAtLeast(loc[0] + dpInt(4)))
        val py = (loc[1] + box.rect.top - totalH - dp(6f)).toInt()
        pop.showAtLocation(this, Gravity.NO_GRAVITY, px, py)
    }

    private fun updateOptionsSelection(touchX: Float) {
        val box = pressedRect ?: return
        if (activePopupOptions.isEmpty()) return
        val cellW = dp(38f)
        val totalW = cellW * activePopupOptions.size
        val startX = (box.centerX() - totalW / 2f)
            .coerceIn(dp(4f), (width - totalW - dp(4f)).coerceAtLeast(dp(4f)))
        val idx = ((touchX - startX) / cellW).toInt().coerceIn(0, activePopupOptions.lastIndex)
        if (idx != activeOptionIndex) {
            activeOptionIndex = idx
            styleOptionSelection()
        }
    }

    private fun styleOptionSelection() {
        optionViews.forEachIndexed { i, tv ->
            val selected = i == activeOptionIndex
            tv.setTextColor(if (selected) palette.accentOnSurface else palette.popupText)
            tv.background = if (selected) {
                GradientDrawable().apply {
                    setColor(palette.accent)
                    cornerRadius = dp(8f)
                }
            } else {
                null
            }
        }
    }

    private fun dismissAllPopups() {
        dismissPreview()
        optionsPopup?.dismiss()
        optionsPopup = null
        optionViews = emptyList()
        activePopupOptions = emptyList()
        activeOptionIndex = -1
    }

    private val longPressAction = Runnable {
        val key = pressedKey ?: return@Runnable
        val box = KeyBox(key, pressedRect ?: return@Runnable, 0)
        if (key.popupOptions.isNotEmpty()) {
            longPressFired = true
            showOptionsPopup(box)
            return@Runnable
        }
        val consumed = listener?.onKeyLongPress(key) ?: false
        if (consumed) {
            longPressFired = true
            dismissPreview()
        }
    }

    private fun startRepeat(key: KeyDef) {
        if (key.code != KeyDef.CODE_DELETE) return
        stopRepeat()
        repeatCount = 0
        val runnable = object : Runnable {
            override fun run() {
                if (pressedKey?.code != KeyDef.CODE_DELETE || backspaceGestureConsumed) return
                repeatFired = true
                repeatCount++
                listener?.onKeyTap(key)
                val nextDelay = if (repeatCount >= 8) 32L else 50L
                handler.postDelayed(this, nextDelay)
            }
        }
        repeatRunnable = runnable
        handler.postDelayed(runnable, 300L)
    }

    private fun stopRepeat() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        dismissAllPopups()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val box = findKeyBox(event.x, event.y) ?: return false
                pressedKey = box.key
                pressedRect = box.rect
                downX = event.x
                downY = event.y
                lastSpaceStepX = event.x
                longPressFired = false
                spaceMovedCursor = false
                backspaceGestureConsumed = false
                repeatFired = false
                handler.postDelayed(longPressAction, 430L)
                startRepeat(box.key)
                showKeyPreview(box)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val key = pressedKey ?: return true
                if (optionsPopup?.isShowing == true) {
                    updateOptionsSelection(event.x)
                    return true
                }
                if (key.code == KeyDef.CODE_SPACE) {
                    val stepPx = dp(14f)
                    val deltaX = event.x - lastSpaceStepX
                    if (abs(deltaX) >= stepPx) {
                        handler.removeCallbacks(longPressAction)
                        val steps = (deltaX / stepPx).toInt()
                        if (steps != 0) {
                            spaceMovedCursor = true
                            lastSpaceStepX += steps * stepPx
                            listener?.onCursorMove(steps)
                        }
                    }
                    return true
                }
                if (key.code == KeyDef.CODE_DELETE) {
                    if (!backspaceGestureConsumed) {
                        val dx = event.x - downX
                        val dy = event.y - downY
                        val vertThreshold = dp(32f)
                        val horizThreshold = dp(36f)
                        when {
                            -dy > vertThreshold && abs(dy) > abs(dx) * 1.15f -> {
                                backspaceGestureConsumed = true
                                handler.removeCallbacks(longPressAction)
                                stopRepeat()
                                listener?.onDeleteAllBeforeCursor()
                            }
                            dy > vertThreshold && abs(dy) > abs(dx) * 1.15f -> {
                                backspaceGestureConsumed = true
                                handler.removeCallbacks(longPressAction)
                                stopRepeat()
                                listener?.onUndoDelete()
                            }
                            -dx > horizThreshold && abs(dx) > abs(dy) * 1.15f -> {
                                backspaceGestureConsumed = true
                                handler.removeCallbacks(longPressAction)
                                stopRepeat()
                                listener?.onDeleteWord()
                            }
                        }
                    }
                    return true
                }

                val box = findKeyBox(event.x, event.y)
                if (box?.key != pressedKey) {
                    handler.removeCallbacks(longPressAction)
                    stopRepeat()
                    pressedKey = box?.key
                    pressedRect = box?.rect
                    repeatFired = false
                    if (box != null) {
                        handler.postDelayed(longPressAction, 430L)
                        startRepeat(box.key)
                        showKeyPreview(box)
                    } else {
                        dismissPreview()
                    }
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressAction)
                stopRepeat()
                val key = pressedKey
                val pickedOption = if (optionsPopup?.isShowing == true && activeOptionIndex in activePopupOptions.indices) {
                    activePopupOptions[activeOptionIndex]
                } else {
                    null
                }
                pressedKey = null
                pressedRect = null
                dismissAllPopups()
                invalidate()

                if (pickedOption != null) {
                    listener?.onKeyTap(KeyDef.text(pickedOption))
                    return true
                }
                if (key != null && !longPressFired && !spaceMovedCursor && !backspaceGestureConsumed && !repeatFired) {
                    listener?.onKeyTap(key)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressAction)
                stopRepeat()
                pressedKey = null
                pressedRect = null
                dismissAllPopups()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }
}
