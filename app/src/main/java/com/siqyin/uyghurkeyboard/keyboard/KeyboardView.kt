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
 * Self-drawn keyboard. Layout data comes from [KeyboardLayouts].
 * Arabic shaping is left to the system: keys draw isolated forms, commit base letters.
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    interface Listener {
        fun onKey(key: KeyDef)
    }

    var listener: Listener? = null
    var palette: Palette = Palette.light()
    var fastUyghur: Boolean = true
    var shifted: Boolean = false

    var typeface: Typeface = Typeface.DEFAULT
        set(value) {
            field = value
            textPaint.typeface = value
            invalidate()
        }


    var rows: List<List<KeyDef>> = KeyboardLayouts.UEY
        set(value) {
            field = value
            pressedKey = null
            requestLayout()
            invalidate()
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }

    private val keyRects = ArrayList<Pair<KeyDef, RectF>>()
    private var pressedKey: KeyDef? = null
    private var longPressFired = false
    private var repeatRunnable: Runnable? = null

    private val handler = Handler(Looper.getMainLooper())
    private val gap = dp(4f)
    private val rowHeight = dp(50f)
    private val sidePadding = dp(4f)
    private val corner = dp(8f)

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val wanted = (rowHeight * rows.size + gap * (rows.size + 1)).toInt()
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
        textPaint.typeface = typeface

        for ((key, rect) in keyRects) {
            val special = !key.isText
            fillPaint.color = when {
                key == pressedKey -> palette.keyPressed
                special -> palette.specialKey
                else -> palette.key
            }
            canvas.drawRoundRect(rect, corner, corner, fillPaint)

            textPaint.color = if (special) palette.accent else palette.text
            val label = displayLabel(key)
            textPaint.textSize = if (label.length > 2) dp(14f) else dp(22f)
            val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, rect.centerX(), baseline, textPaint)
        }
    }

    private fun displayLabel(key: KeyDef): String {
        if (!key.isText) return key.label
        if (shifted && key.label.length == 1 && key.label[0] in 'a'..'z') {
            return key.label.uppercase()
        }
        // Fast Uyghur: show the hamza form as the small hint on the key.
        if (fastUyghur && key.fastOutput != null && key.code == null) {
            return key.label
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
        val popup = popupFor(key)
        if (popup != null) {
            longPressFired = true
            listener?.onKey(KeyDef.text(popup))
        }
    }

    private fun popupFor(key: KeyDef): String? {
        if (!key.isText) return null
        return key.popup
    }

    private fun startRepeat(key: KeyDef) {
        if (key.code != KeyDef.CODE_DELETE) return
        val runnable = object : Runnable {
            override fun run() {
                listener?.onKey(key)
                handler.postDelayed(this, 80L)
            }
        }
        repeatRunnable = runnable
        handler.postDelayed(runnable, 400L)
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
                handler.postDelayed(longPressAction, 480L)
                startRepeat(key)
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val key = findKey(event.x, event.y)
                if (key != pressedKey) {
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
                if (key != null && !longPressFired) {
                    listener?.onKey(key)
                }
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