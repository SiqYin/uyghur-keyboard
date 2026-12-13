package com.siqyin.uyghurkeyboard.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.siqyin.uyghurkeyboard.ui.Palette

/**
 * Self-drawn keyboard. Labels come from KeyboardLayouts; Arabic shaping is left to the system.
 *
 * The view is forced LTR so it never mirrors under an RTL (Uyghur) system — only the app's
 * settings screen mirrors. Shift has a filled/outline visual and drives upper-case labels
 * (including Uyghur Latin variants ë/ö/ü). Long-press yields a key popup or is delegated to
 * the IME (e.g. globe long-press opens the system keyboard picker).
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    interface Listener {
        fun onKeyTap(key: KeyDef)
        fun onKeyLongPress(key: KeyDef): Boolean
    }

    var listener: Listener? = null

    var palette: Palette = Palette.light()
        set(value) {
            field = value
            invalidate()
        }

    var shifted: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var capsLock: Boolean = false

    var typeface: Typeface = Typeface.DEFAULT
        set(value) {
            field = value
            keyPaint.typeface = value
            invalidate()
        }

    /** Localised labels for special keys (e.g. space), keyed by KeyDef code. */
    var labelOverrides: Map<Int, String> = emptyMap()
        set(value) {
            field = value
            invalidate()
        }

    var rows: List<List<KeyDef>> = emptyList()
        set(value) {
            field = value
            pressedKey = null
            requestLayout()
            invalidate()
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }

    private val keyRects = ArrayList<Pair<KeyDef, RectF>>()
    private var pressedKey: KeyDef? = null
    private var longPressFired = false
    private var repeatRunnable: Runnable? = null

    private val handler = Handler(Looper.getMainLooper())
    private val gap = dp(4f)
    private val rowHeight = dp(52f)
    private val sidePadding = dp(4f)
    private val corner = dp(9f)

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val wanted = (rowHeight * rows.size + gap * (rows.size + 1)).toInt().coerceAtLeast(1)
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else {
            wanted
        }
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        layoutKeys(width)
        fillPaint.color = palette.background
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)
        keyPaint.typeface = typeface

        for ((key, rect) in keyRects) {
            val shiftOn = key.code == KeyDef.CODE_SHIFT && shifted
            fillPaint.color = when {
                key == pressedKey -> palette.keyPressed
                key.code == KeyDef.CODE_ENTER -> palette.accent
                shiftOn -> palette.accent
                !key.isText -> palette.specialKey
                else -> palette.key
            }
            canvas.drawRoundRect(rect, corner, corner, fillPaint)

            keyPaint.color = when {
                key.code == KeyDef.CODE_ENTER -> palette.accentOnSurface
                shiftOn -> palette.accentOnSurface
                !key.isText -> palette.accent
                else -> palette.text
            }
            val label = displayLabel(key)
            keyPaint.textSize = when {
                label.length >= 4 -> dp(14f)
                label.length >= 2 -> dp(17f)
                else -> dp(22f)
            }
            val baseline = rect.centerY() - (keyPaint.descent() + keyPaint.ascent()) / 2f
            canvas.drawText(label, rect.centerX(), baseline, keyPaint)
        }
    }

    private fun displayLabel(key: KeyDef): String {
        if (!key.isText) {
            val c = key.code
            if (c != null && labelOverrides.containsKey(c)) return labelOverrides.getValue(c)
            return key.label
        }
        if (shifted) {
            key.upper?.let { return it }
            if (key.label.length == 1 && key.label[0] in 'a'..'z') return key.label.uppercase()
        }
        return key.label
    }

    private fun layoutKeys(width: Int) {
        keyRects.clear()
        if (rows.isEmpty() || width <= 0) return
        var y = gap
        for (row in rows) {
            if (row.isEmpty()) continue
            val totalWeight = row.fold(0f) { acc, key -> acc + key.weight }
            val available = width - sidePadding * 2 - gap * (row.size - 1)
            var x = sidePadding
            for (key in row) {
                val keyWidth = available * key.weight / totalWeight
                keyRects.add(key to RectF(x, y, x + keyWidth, y + rowHeight))
                x += keyWidth + gap
            }
            y += rowHeight + gap
        }
    }

    private fun findKey(x: Float, y: Float): KeyDef? {
        for ((key, rect) in keyRects) {
            if (rect.contains(x, y)) return key
        }
        return null
    }

    private val longPressAction = Runnable {
        val key = pressedKey ?: return@Runnable
        val consumed = if (key.popup != null) {
            listener?.onKeyTap(KeyDef.text(key.popup))
            true
        } else {
            listener?.onKeyLongPress(key) ?: false
        }
        if (consumed) longPressFired = true
    }

    private fun startRepeat(key: KeyDef) {
        if (key.code != KeyDef.CODE_DELETE) return
        val runnable = object : Runnable {
            override fun run() {
                listener?.onKeyTap(key)
                handler.postDelayed(this, 75L)
            }
        }
        repeatRunnable = runnable
        handler.postDelayed(runnable, 380L)
    }

    private fun stopRepeat() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val key = findKey(event.x, event.y) ?: return false
                pressedKey = key
                longPressFired = false
                handler.postDelayed(longPressAction, 460L)
                startRepeat(key)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val key = findKey(event.x, event.y)
                if (key != pressedKey) {
                    handler.removeCallbacks(longPressAction)
                    stopRepeat()
                    pressedKey = key
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressAction)
                stopRepeat()
                val key = pressedKey
                pressedKey = null
                invalidate()
                if (key != null && !longPressFired) listener?.onKeyTap(key)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressAction)
                stopRepeat()
                pressedKey = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}