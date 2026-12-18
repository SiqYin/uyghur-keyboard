package com.siqyin.uyghurkeyboard.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.siqyin.uyghurkeyboard.R
import com.siqyin.uyghurkeyboard.ui.Palette

/**
 * Material You clipboard history panel modeled on Fcitx5-Android's ClipboardUi:
 *  - Header with Back button, localized title, and Clear Unpinned button
 *  - Rounded Material cards with Pin/Unpin + Delete buttons
 *  - Centered empty state with tinted vector icon
 */
class ClipboardPanelView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onPasteEntry(text: String)
        fun onBackToKeyboard()
        fun onTogglePin(entry: ClipboardEntry)
        fun onDeleteEntry(entry: ClipboardEntry)
        fun onClearUnpinned()
    }

    var listener: Listener? = null

    private var palette: Palette = Palette.light()
    private var panelHeightPx = dp(240)
    private var entries: List<ClipboardEntry> = emptyList()

    private val headerBar: LinearLayout
    private val backBtn: ImageButton
    private val titleView: TextView
    private val clearBtn: ImageButton
    private val divider: View
    private val recyclerView: RecyclerView
    private val emptyState: LinearLayout
    private val emptyIcon: ImageView
    private val emptyLabel: TextView
    private val adapter = ClipAdapter()

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR

        headerBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        backBtn = makeHeaderIconBtn(R.drawable.ic_baseline_arrow_back_24, context.getString(R.string.key_letters)) {
            listener?.onBackToKeyboard()
        }
        titleView = TextView(context).apply {
            text = context.getString(R.string.key_clipboard)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, dp(8), 0)
        }
        clearBtn = makeHeaderIconBtn(R.drawable.ic_baseline_delete_sweep_24, context.getString(R.string.clipboard_clear_unpinned)) {
            listener?.onClearUnpinned()
        }

        headerBar.addView(backBtn, LayoutParams(dp(40), dp(40)))
        headerBar.addView(titleView, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        headerBar.addView(clearBtn, LayoutParams(dp(40), dp(40)))
        addView(headerBar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)))

        divider = View(context)
        addView(divider, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        recyclerView = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = this@ClipboardPanelView.adapter
            setPadding(dp(10), dp(6), dp(10), dp(10))
            clipToPadding = false
        }

        emptyIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_clipboard)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        emptyLabel = TextView(context).apply {
            text = context.getString(R.string.clipboard_empty)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(24), dp(10), dp(24), 0)
        }
        emptyState = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            addView(emptyIcon, LayoutParams(dp(44), dp(44)))
            addView(emptyLabel, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        val contentBox = android.widget.FrameLayout(context)
        contentBox.addView(recyclerView, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        contentBox.addView(emptyState, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(contentBox, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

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
        adapter.notifyDataSetChanged()
    }

    fun submitEntries(list: List<ClipboardEntry>) {
        entries = list
        adapter.notifyDataSetChanged()
        val isEmpty = list.isEmpty()
        emptyState.visibility = if (isEmpty) View.VISIBLE else View.GONE
        recyclerView.visibility = if (isEmpty) View.GONE else View.VISIBLE
        clearBtn.visibility = if (list.any { !it.pinned }) View.VISIBLE else View.INVISIBLE
    }

    private fun styleViews() {
        setBackgroundColor(palette.background)
        headerBar.setBackgroundColor(palette.barBackground)
        divider.setBackgroundColor(palette.divider)
        titleView.setTextColor(palette.text)
        backBtn.setColorFilter(palette.text)
        backBtn.background = circleRipple()
        clearBtn.setColorFilter(palette.hintText)
        clearBtn.background = circleRipple()
        emptyIcon.setColorFilter(palette.hintText)
        emptyLabel.setTextColor(palette.hintText)
    }

    private fun makeHeaderIconBtn(@DrawableRes resId: Int, desc: String, onClick: () -> Unit): ImageButton {
        return ImageButton(context).apply {
            setImageResource(resId)
            contentDescription = desc
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { onClick() }
        }
    }

    private fun circleRipple(): RippleDrawable {
        return RippleDrawable(
            ColorStateList.valueOf(palette.keyPressed),
            null,
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(android.graphics.Color.WHITE) },
        )
    }

    private inner class ClipAdapter : RecyclerView.Adapter<ClipVH>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ClipVH {
            val row = LinearLayout(parent.context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(6), dp(10))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = dp(6) }
            }
            val pinBadge = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            }
            val textView = TextView(parent.context).apply {
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                setLineSpacing(dp(2).toFloat(), 1f)
            }
            val pinBtn = ImageButton(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(6), dp(6), dp(6), dp(6))
            }
            val delBtn = ImageButton(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setImageResource(R.drawable.ic_baseline_delete_24)
                setPadding(dp(6), dp(6), dp(6), dp(6))
            }
            row.addView(pinBadge, LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(8) })
            row.addView(textView, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) })
            row.addView(pinBtn, LayoutParams(dp(34), dp(34)))
            row.addView(delBtn, LayoutParams(dp(34), dp(34)))
            return ClipVH(row, pinBadge, textView, pinBtn, delBtn)
        }

        override fun getItemCount(): Int = entries.size

        override fun onBindViewHolder(holder: ClipVH, position: Int) {
            val entry = entries[position]
            holder.textView.text = entry.text
            holder.textView.setTextColor(palette.text)

            val shape = GradientDrawable().apply {
                setColor(palette.cardBackground)
                cornerRadius = dp(11).toFloat()
                setStroke(dp(1), if (entry.pinned) palette.accent else palette.cardStroke)
            }
            holder.row.background = RippleDrawable(ColorStateList.valueOf(palette.keyPressed), shape, shape)
            holder.row.setOnClickListener { listener?.onPasteEntry(entry.text) }

            if (entry.pinned) {
                holder.pinBadge.visibility = View.VISIBLE
                holder.pinBadge.setImageResource(R.drawable.ic_baseline_push_pin_24)
                holder.pinBadge.setColorFilter(palette.accent)
                holder.pinBtn.setImageResource(R.drawable.ic_baseline_push_pin_24)
                holder.pinBtn.setColorFilter(palette.accent)
            } else {
                holder.pinBadge.visibility = View.GONE
                holder.pinBtn.setImageResource(R.drawable.ic_outline_push_pin_24)
                holder.pinBtn.setColorFilter(palette.hintText)
            }
            holder.pinBtn.background = circleRipple()
            holder.pinBtn.setOnClickListener { listener?.onTogglePin(entry) }

            holder.delBtn.setColorFilter(palette.hintText)
            holder.delBtn.background = circleRipple()
            holder.delBtn.setOnClickListener { listener?.onDeleteEntry(entry) }
        }
    }

    private class ClipVH(
        val row: LinearLayout,
        val pinBadge: ImageView,
        val textView: TextView,
        val pinBtn: ImageButton,
        val delBtn: ImageButton,
    ) : RecyclerView.ViewHolder(row)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
