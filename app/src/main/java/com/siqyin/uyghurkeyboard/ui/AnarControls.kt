package com.siqyin.uyghurkeyboard.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.appcompat.R as AppCompatR
import androidx.core.graphics.ColorUtils
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Material You theme-aware color resolution helper shared by Anar Keyboard settings controls.
 */
object AnarColorTokens {

    fun resolvePrimary(context: Context): Int =
        MaterialColors.getColor(context, AppCompatR.attr.colorPrimary, Color.parseColor("#3B6939"))

    fun resolveOnPrimary(context: Context): Int =
        MaterialColors.getColor(context, MaterialR.attr.colorOnPrimary, Color.WHITE)

    fun resolvePrimaryContainer(context: Context): Int =
        MaterialColors.getColor(context, MaterialR.attr.colorPrimaryContainer, Color.parseColor("#BCEFB3"))

    fun resolveOnPrimaryContainer(context: Context): Int =
        MaterialColors.getColor(context, MaterialR.attr.colorOnPrimaryContainer, Color.parseColor("#002204"))

    fun resolveSurfaceContainer(context: Context): Int =
        MaterialColors.getColor(context, MaterialR.attr.colorSurfaceContainer, Color.parseColor("#ECEEE8"))

    fun resolveSurfaceContainerHigh(context: Context): Int =
        MaterialColors.getColor(context, MaterialR.attr.colorSurfaceContainerHigh, Color.parseColor("#E6E8E2"))

    fun resolveSurfaceContainerLow(context: Context): Int =
        MaterialColors.getColor(context, MaterialR.attr.colorSurfaceContainerLow, Color.parseColor("#F5F6F0"))

    fun resolveOnSurface(context: Context): Int =
        MaterialColors.getColor(context, MaterialR.attr.colorOnSurface, Color.parseColor("#191C18"))

    fun resolveOnSurfaceVariant(context: Context): Int =
        MaterialColors.getColor(context, MaterialR.attr.colorOnSurfaceVariant, Color.parseColor("#43483F"))

    fun resolveOutlineVariant(context: Context): Int =
        MaterialColors.getColor(context, MaterialR.attr.colorOutlineVariant, Color.parseColor("#C3C8BC"))
}

/**
 * Capsule-shaped two-way segmented toggle with smooth sliding pill thumb animation and touch drag.
 */
class PillSegmentedToggle @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var leftLabel: String = ""
        set(value) {
            field = value
            invalidate()
        }

    var rightLabel: String = ""
        set(value) {
            field = value
            invalidate()
        }

    var selectedIndex: Int = 0
        private set

    var onSelectionChanged: ((Int) -> Unit)? = null

    private var visualPosition: Float = 0f // 0f = left, 1f = right
    private var animator: ValueAnimator? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var startPos = 0f
    private var isDragging = false

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = sp(14f)
    }

    private val bgRect = RectF()
    private val pillRect = RectF()

    init {
        isClickable = true
        isFocusable = true
        refreshThemeColors()
    }

    fun refreshThemeColors() {
        val track = AnarColorTokens.resolveSurfaceContainerHigh(context)
        val outline = AnarColorTokens.resolveOutlineVariant(context)
        val primary = AnarColorTokens.resolvePrimary(context)
        bgPaint.color = track
        borderPaint.color = ColorUtils.setAlphaComponent(outline, 110)
        pillPaint.color = primary
        pillShadowPaint.color = ColorUtils.setAlphaComponent(primary, 38)
        invalidate()
    }

    fun setOptions(left: String, right: String, index: Int, animate: Boolean = false) {
        leftLabel = left
        rightLabel = right
        setSelectedIndex(index, animate = animate, notify = false)
    }

    fun setSelectedIndex(index: Int, animate: Boolean = true, notify: Boolean = false) {
        val clamped = index.coerceIn(0, 1)
        val changed = clamped != selectedIndex
        selectedIndex = clamped
        val target = clamped.toFloat()
        if (animate) {
            animateTo(target)
        } else {
            animator?.cancel()
            visualPosition = target
            invalidate()
        }
        if (notify && changed) {
            onSelectionChanged?.invoke(clamped)
        }
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        if (abs(visualPosition - target) < 0.001f) {
            visualPosition = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(visualPosition, target).apply {
            duration = 240L
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener { anim ->
                visualPosition = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredH = dp(52f).roundToInt()
        val w = resolveSize(dp(300f).roundToInt(), widthMeasureSpec)
        val h = resolveSize(desiredH, heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pad = dp(4f)
        val outerRadius = h / 2f
        bgRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f)
        canvas.drawRoundRect(bgRect, outerRadius, outerRadius, bgPaint)
        canvas.drawRoundRect(bgRect, outerRadius, outerRadius, borderPaint)

        val innerW = (w - pad * 2f).coerceAtLeast(0f)
        val segW = innerW / 2f
        val pillLeft = pad + segW * visualPosition.coerceIn(0f, 1f)
        val pillTop = pad
        val pillRight = pillLeft + segW
        val pillBottom = h - pad
        val innerRadius = (h - pad * 2f) / 2f

        pillRect.set(pillLeft, pillTop + dp(1.5f), pillRight, pillBottom + dp(1.5f))
        canvas.drawRoundRect(pillRect, innerRadius, innerRadius, pillShadowPaint)

        pillRect.set(pillLeft, pillTop, pillRight, pillBottom)
        canvas.drawRoundRect(pillRect, innerRadius, innerRadius, pillPaint)

        val onPrimary = AnarColorTokens.resolveOnPrimary(context)
        val onSurfaceVariant = AnarColorTokens.resolveOnSurfaceVariant(context)

        val fm = textPaint.fontMetrics
        val baseline = (h - fm.ascent - fm.descent) / 2f

        val leftBlend = (1f - visualPosition).coerceIn(0f, 1f)
        textPaint.color = ColorUtils.blendARGB(onSurfaceVariant, onPrimary, leftBlend)
        textPaint.typeface = if (leftBlend >= 0.5f) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        canvas.drawText(leftLabel, pad + segW * 0.5f, baseline, textPaint)

        val rightBlend = visualPosition.coerceIn(0f, 1f)
        textPaint.color = ColorUtils.blendARGB(onSurfaceVariant, onPrimary, rightBlend)
        textPaint.typeface = if (rightBlend >= 0.5f) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        canvas.drawText(rightLabel, pad + segW * 1.5f, baseline, textPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val segW = (width - dp(8f)) / 2f
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                startPos = visualPosition
                isDragging = false
                animator?.cancel()
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (!isDragging) {
                    if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.15f) {
                        isDragging = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                    } else if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                        parent?.requestDisallowInterceptTouchEvent(false)
                        return false
                    }
                }
                if (isDragging && segW > 1f) {
                    visualPosition = (startPos + dx / segW).coerceIn(0f, 1f)
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                val targetIndex = if (isDragging) {
                    if (visualPosition >= 0.5f) 1 else 0
                } else {
                    if (event.x >= width * 0.5f) 1 else 0
                }
                val changed = targetIndex != selectedIndex
                if (changed) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                setSelectedIndex(targetIndex, animate = true, notify = true)
                isDragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
}

/**
 * Stepless continuous slider backed by N invisible equal backend segments.
 * Supports smooth drag across segments and 250ms interpolated animation when tapping labels or track.
 */
class ContinuousSegmentSlider @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var labels: List<String> = emptyList()
    var selectedIndex: Int = 0
        private set

    var onSegmentChanged: ((Int) -> Unit)? = null

    private var visualPos: Float = 0f
    private var isPressedTrack = false
    private var animator: ValueAnimator? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var isDragging = false

    private val trackBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackActivePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = sp(12f)
    }

    private val trackRect = RectF()
    private val activeRect = RectF()

    init {
        isClickable = true
        isFocusable = true
        refreshThemeColors()
    }

    fun refreshThemeColors() {
        val primary = AnarColorTokens.resolvePrimary(context)
        val onPrimary = AnarColorTokens.resolveOnPrimary(context)
        val outline = AnarColorTokens.resolveOutlineVariant(context)
        trackBgPaint.color = ColorUtils.setAlphaComponent(outline, 130)
        trackActivePaint.color = primary
        haloPaint.color = ColorUtils.setAlphaComponent(primary, 42)
        thumbPaint.color = primary
        thumbInnerPaint.color = onPrimary
        invalidate()
    }

    fun setSegments(segmentLabels: List<String>, index: Int, animate: Boolean = false) {
        labels = segmentLabels
        if (labels.isEmpty()) return
        setSelectedIndex(index, animate = animate, notify = false)
    }

    fun setSelectedIndex(index: Int, animate: Boolean = true, notify: Boolean = false) {
        val count = labels.size
        if (count <= 0) return
        val clamped = index.coerceIn(0, count - 1)
        val changed = clamped != selectedIndex
        selectedIndex = clamped
        val target = if (count == 1) 0f else clamped.toFloat() / (count - 1).toFloat()
        if (animate) {
            animateTo(target)
        } else {
            animator?.cancel()
            visualPos = target
            invalidate()
        }
        if (notify && changed) {
            onSegmentChanged?.invoke(clamped)
        }
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        if (abs(visualPos - target) < 0.001f) {
            visualPos = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(visualPos, target).apply {
            duration = 250L
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener { anim ->
                visualPos = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredH = dp(64f).roundToInt()
        val w = resolveSize(dp(300f).roundToInt(), widthMeasureSpec)
        val h = resolveSize(desiredH, heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = labels.size
        if (count == 0 || width <= 0 || height <= 0) return

        val sidePad = dp(22f)
        val trackStart = sidePad
        val trackEnd = (width - sidePad).coerceAtLeast(trackStart + 1f)
        val trackW = trackEnd - trackStart

        val trackCenterY = dp(22f)
        val trackH = dp(6f)
        val thumbRadius = if (isPressedTrack) dp(11.5f) else dp(10f)
        val haloRadius = dp(20f)

        trackRect.set(trackStart, trackCenterY - trackH / 2f, trackEnd, trackCenterY + trackH / 2f)
        canvas.drawRoundRect(trackRect, trackH / 2f, trackH / 2f, trackBgPaint)

        val thumbX = trackStart + trackW * visualPos.coerceIn(0f, 1f)
        activeRect.set(trackStart, trackCenterY - trackH / 2f, thumbX, trackCenterY + trackH / 2f)
        canvas.drawRoundRect(activeRect, trackH / 2f, trackH / 2f, trackActivePaint)

        if (isPressedTrack) {
            canvas.drawCircle(thumbX, trackCenterY, haloRadius, haloPaint)
        }
        canvas.drawCircle(thumbX, trackCenterY, thumbRadius, thumbPaint)
        canvas.drawCircle(thumbX, trackCenterY, thumbRadius * 0.42f, thumbInnerPaint)

        val primary = AnarColorTokens.resolvePrimary(context)
        val onSurfaceVariant = AnarColorTokens.resolveOnSurfaceVariant(context)
        val labelY = dp(52f)
        val denom = (count - 1).coerceAtLeast(1).toFloat()

        for (i in 0 until count) {
            val anchorX = if (count == 1) (trackStart + trackEnd) * 0.5f else trackStart + trackW * (i / denom)
            val x = when (i) {
                0 -> anchorX.coerceAtLeast(dp(16f))
                count - 1 -> anchorX.coerceAtMost(width - dp(16f))
                else -> anchorX
            }
            val selected = i == selectedIndex
            labelPaint.color = if (selected) primary else onSurfaceVariant
            labelPaint.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            canvas.drawText(labels[i], x, labelY, labelPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val count = labels.size
        if (count <= 1) return false

        val sidePad = dp(22f)
        val trackStart = sidePad
        val trackEnd = (width - sidePad).coerceAtLeast(trackStart + 1f)
        val trackW = trackEnd - trackStart

        fun posFromX(x: Float): Float = ((x - trackStart) / trackW).coerceIn(0f, 1f)
        fun indexFromPos(pos: Float): Int = (pos * (count - 1)).roundToInt().coerceIn(0, count - 1)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                isDragging = false
                isPressedTrack = true
                invalidate()
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (!isDragging) {
                    if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.15f) {
                        isDragging = true
                        animator?.cancel()
                        parent?.requestDisallowInterceptTouchEvent(true)
                    } else if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                        isPressedTrack = false
                        invalidate()
                        parent?.requestDisallowInterceptTouchEvent(false)
                        return false
                    }
                }
                if (isDragging) {
                    val pos = posFromX(event.x)
                    visualPos = pos
                    val hoveredIndex = indexFromPos(pos)
                    if (hoveredIndex != selectedIndex) {
                        selectedIndex = hoveredIndex
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSegmentChanged?.invoke(hoveredIndex)
                    }
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                isPressedTrack = false
                val targetIndex = indexFromPos(if (isDragging) visualPos else posFromX(event.x))
                val changed = targetIndex != selectedIndex
                if (changed) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                setSelectedIndex(targetIndex, animate = true, notify = true)
                isDragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                isPressedTrack = false
                isDragging = false
                setSelectedIndex(selectedIndex, animate = true, notify = false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
}
