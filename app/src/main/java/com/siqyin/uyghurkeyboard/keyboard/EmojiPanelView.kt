package com.siqyin.uyghurkeyboard.keyboard

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.siqyin.uyghurkeyboard.R
import com.siqyin.uyghurkeyboard.ui.Palette

/**
 * Polished 10-category Material You emoji picker (Recent + 9 full Unicode categories):
 *  - Crisp vector category tabs with animated sliding underline/pill indicator
 *  - Fast RecyclerView grid (8 columns) with ripple touch states
 *  - Persistent recent-emoji tracking
 *  - Unified Material bottom bar (ABC / ?123 / Space icon / Repeatable Backspace / Accent Enter)
 */
class EmojiPanelView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onEmojiSelected(emoji: String)
        fun onReturnToLetters()
        fun onOpenNumbers()
        fun onSpace()
        fun onBackspace()
        fun onEnter()
    }

    var listener: Listener? = null

    private val recentPrefs = context.applicationContext.getSharedPreferences("anar_emoji_recent", Context.MODE_PRIVATE)
    private val recentEmojis = ArrayList<String>()

    private var currentCategory = 1 // Default to Smileys; switches to Recent automatically if populated
    private var displayedEmojis: List<String> = emptyList()
    private var palette: Palette = Palette.light()
    private var panelHeightPx = dp(240)

    private val tabContainer: FrameLayout
    private val tabRow: LinearLayout
    private val tabIndicator: View
    private var indicatorFraction = 1f
    private var indicatorAnimator: ValueAnimator? = null
    private val tabButtons = ArrayList<ImageButton>(EmojiCatalog.CATEGORIES.size)

    private val topDivider: View
    private val gridBox: FrameLayout
    private val recyclerView: RecyclerView
    private val emptyRecentView: TextView
    private val emojiAdapter = EmojiAdapter()

    private val bottomBar: LinearLayout
    private val lettersBtn: TextView
    private val numbersBtn: TextView
    private val spaceBtn: ImageView
    private val backspaceBtn: ImageView
    private val enterBtn: ImageView

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        loadRecent()
        currentCategory = if (recentEmojis.isNotEmpty()) 0 else 1
        indicatorFraction = currentCategory.toFloat()

        // Top 10 vector tabs + sliding indicator
        tabContainer = FrameLayout(context)
        tabRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(4))
        }
        EmojiCatalog.CATEGORIES.forEachIndexed { idx, cat ->
            val btn = ImageButton(context).apply {
                setImageResource(cat.iconRes)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(6), dp(8), dp(6), dp(8))
                setOnClickListener { selectCategory(idx, animate = true) }
            }
            tabButtons.add(btn)
            tabRow.addView(btn, LayoutParams(0, dp(38), 1f))
        }
        tabContainer.addView(tabRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)))

        tabIndicator = View(context)
        tabContainer.addView(tabIndicator, FrameLayout.LayoutParams(dp(24), dp(3), Gravity.BOTTOM or Gravity.START))
        addView(tabContainer, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)))

        topDivider = View(context)
        addView(topDivider, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        // Grid + empty state
        gridBox = FrameLayout(context)
        recyclerView = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, 8)
            adapter = emojiAdapter
            setPadding(dp(4), dp(4), dp(4), dp(4))
            clipToPadding = false
        }
        emptyRecentView = TextView(context).apply {
            text = context.getString(R.string.emoji_recent_empty)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        gridBox.addView(recyclerView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        gridBox.addView(emptyRecentView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(gridBox, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Material bottom bar
        bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(4), dp(5), dp(6))
        }
        lettersBtn = makeTextBottomBtn("ABC", 1.4f) { listener?.onReturnToLetters() }
        numbersBtn = makeTextBottomBtn("?123", 1.2f) { listener?.onOpenNumbers() }
        spaceBtn = makeIconBottomBtn(R.drawable.ic_baseline_space_bar_24, 3.0f, repeatable = false) { listener?.onSpace() }
        backspaceBtn = makeIconBottomBtn(R.drawable.ic_baseline_backspace_24, 1.35f, repeatable = true) { listener?.onBackspace() }
        enterBtn = makeIconBottomBtn(R.drawable.ic_baseline_keyboard_return_24, 1.45f, repeatable = false) { listener?.onEnter() }

        bottomBar.addView(lettersBtn)
        bottomBar.addView(numbersBtn)
        bottomBar.addView(spaceBtn)
        bottomBar.addView(backspaceBtn)
        bottomBar.addView(enterBtn)
        addView(bottomBar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))

        refreshCategoryContent()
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

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        positionIndicator(indicatorFraction)
    }

    fun applyPalette(pal: Palette) {
        palette = pal
        styleViews()
        emojiAdapter.notifyDataSetChanged()
    }

    fun selectCategory(index: Int, animate: Boolean = true) {
        val clamped = index.coerceIn(0, EmojiCatalog.CATEGORIES.lastIndex)
        if (currentCategory != clamped) {
            currentCategory = clamped
            refreshCategoryContent()
            recyclerView.scrollToPosition(0)
        }
        animateIndicatorTo(clamped.toFloat(), animate)
        styleTabs()
    }

    private fun refreshCategoryContent() {
        val cat = EmojiCatalog.CATEGORIES[currentCategory]
        displayedEmojis = if (cat.isRecent) recentEmojis.toList() else cat.emojis
        emojiAdapter.notifyDataSetChanged()
        val isEmpty = displayedEmojis.isEmpty()
        emptyRecentView.visibility = if (isEmpty) View.VISIBLE else View.GONE
        recyclerView.visibility = if (isEmpty) View.GONE else View.VISIBLE
    }

    private fun recordEmoji(emoji: String) {
        recentEmojis.remove(emoji)
        recentEmojis.add(0, emoji)
        while (recentEmojis.size > MAX_RECENT) {
            recentEmojis.removeAt(recentEmojis.lastIndex)
        }
        recentPrefs.edit().putString("items", recentEmojis.joinToString("\u0001")).apply()
    }

    private fun loadRecent() {
        recentEmojis.clear()
        val raw = recentPrefs.getString("items", "") ?: ""
        if (raw.isNotEmpty()) {
            for (part in raw.split("\u0001")) {
                if (part.isNotBlank()) recentEmojis.add(part)
            }
        }
    }

    private fun animateIndicatorTo(target: Float, animate: Boolean) {
        indicatorAnimator?.cancel()
        if (!animate || tabContainer.width <= 0) {
            indicatorFraction = target
            positionIndicator(target)
            return
        }
        indicatorAnimator = ValueAnimator.ofFloat(indicatorFraction, target).apply {
            duration = 220L
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener {
                indicatorFraction = it.animatedValue as Float
                positionIndicator(indicatorFraction)
            }
            start()
        }
    }

    private fun positionIndicator(fraction: Float) {
        val count = EmojiCatalog.CATEGORIES.size
        val rowW = (tabRow.width - tabRow.paddingLeft - tabRow.paddingRight).coerceAtLeast(1)
        val segW = rowW.toFloat() / count.toFloat()
        val indW = (segW * 0.56f).toInt().coerceAtLeast(dp(16))
        val cx = tabRow.paddingLeft + (fraction + 0.5f) * segW
        tabIndicator.layoutParams = (tabIndicator.layoutParams as FrameLayout.LayoutParams).apply {
            width = indW
            marginStart = (cx - indW / 2f).toInt().coerceAtLeast(0)
        }
        tabIndicator.requestLayout()
    }

    private fun styleViews() {
        setBackgroundColor(palette.background)
        tabContainer.setBackgroundColor(palette.barBackground)
        topDivider.setBackgroundColor(palette.divider)
        tabIndicator.background = roundedRect(palette.accent, dp(2).toFloat())
        emptyRecentView.setTextColor(palette.hintText)
        styleTabs()

        lettersBtn.setTextColor(palette.text)
        lettersBtn.background = keyRipple(palette.specialKey, palette.specialKeyPressed, dp(8).toFloat())
        numbersBtn.setTextColor(palette.text)
        numbersBtn.background = keyRipple(palette.specialKey, palette.specialKeyPressed, dp(8).toFloat())
        spaceBtn.setColorFilter(palette.hintText)
        spaceBtn.background = keyRipple(palette.key, palette.keyPressed, dp(8).toFloat())
        backspaceBtn.setColorFilter(palette.text)
        backspaceBtn.background = keyRipple(palette.specialKey, palette.specialKeyPressed, dp(8).toFloat())
        enterBtn.setColorFilter(palette.accentOnSurface)
        enterBtn.background = keyRipple(palette.accent, palette.specialKeyPressed, dp(11).toFloat())
    }

    private fun styleTabs() {
        tabButtons.forEachIndexed { idx, btn ->
            val active = idx == currentCategory
            btn.setColorFilter(if (active) palette.accent else palette.hintText)
            btn.background = RippleDrawable(
                ColorStateList.valueOf(palette.keyPressed),
                null,
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) },
            )
        }
    }

    private fun makeTextBottomBtn(label: String, weight: Float, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setOnClickListener { onClick() }
            layoutParams = LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
        }
    }

    private fun makeIconBottomBtn(
        @DrawableRes resId: Int,
        weight: Float,
        repeatable: Boolean,
        onClick: () -> Unit,
    ): ImageView {
        return ImageView(context).apply {
            setImageResource(resId)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
            if (repeatable) {
                setOnTouchListener { v, ev ->
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            v.isPressed = true
                            onClick()
                            val r = object : Runnable {
                                override fun run() {
                                    onClick()
                                    repeatHandler.postDelayed(this, 65L)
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
                setOnClickListener { onClick() }
            }
        }
    }

    private fun keyRipple(bg: Int, ripple: Int, radius: Float): RippleDrawable {
        val shape = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = radius
        }
        return RippleDrawable(ColorStateList.valueOf(ripple), shape, shape)
    }

    private fun roundedRect(color: Int, radius: Float): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = radius }

    private inner class EmojiAdapter : RecyclerView.Adapter<EmojiVH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EmojiVH {
            val tv = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(44),
                )
            }
            return EmojiVH(tv)
        }

        override fun getItemCount(): Int = displayedEmojis.size

        override fun onBindViewHolder(holder: EmojiVH, position: Int) {
            val emoji = displayedEmojis[position]
            holder.tv.text = emoji
            holder.tv.background = RippleDrawable(
                ColorStateList.valueOf(palette.keyPressed),
                null,
                roundedRect(Color.WHITE, dp(8).toFloat()),
            )
            holder.tv.setOnClickListener {
                recordEmoji(emoji)
                listener?.onEmojiSelected(emoji)
            }
        }
    }

    private class EmojiVH(val tv: TextView) : RecyclerView.ViewHolder(tv)

    override fun onDetachedFromWindow() {
        indicatorAnimator?.cancel()
        repeatHandler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val MAX_RECENT = 32
    }
}
