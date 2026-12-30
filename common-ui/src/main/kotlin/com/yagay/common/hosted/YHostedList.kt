package com.yagay.common.hosted

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.yagay.common.ui.CommonIcons
import com.yagay.common.ui.CommonUiComponents
import com.yagay.common.ui.R
import java.util.function.IntConsumer
import java.util.function.IntPredicate

/**
 * Rich list hosted inside a FrameLayout. Rows carry title, summary, value, badge,
 * icon and chevron; empty state is built in. Use [listView] for advanced ListView access.
 */
class YHostedList internal constructor(private val ui: YHostedUi) : FrameLayout(ui.theme.context) {
    private val t = ui.theme
    private val components = CommonUiComponents(t)
    private var items: List<YHostedListItem> = emptyList()
    private var emptyText: String = ""
    private var onItemClick: IntConsumer? = null
    private var onItemLongClick: IntPredicate? = null
    private val emptyView: TextView = t.label("", t.metrics.bodyText, t.secondary).apply {
        gravity = Gravity.CENTER
        setPadding(t.dp(16), t.dp(32), t.dp(16), t.dp(32))
        visibility = View.GONE
    }
    val listView: ListView = ListView(t.context).apply {
        setBackgroundColor(t.surface)
        divider = android.graphics.drawable.ColorDrawable(t.separatorColor)
        dividerHeight = t.dp(1)
        clipToPadding = false
        setPadding(0, 0, 0, 0)
        adapter = object : BaseAdapter() {
            override fun getCount(): Int = items.size
            override fun getItem(position: Int): Any = items[position]
            override fun getItemId(position: Int): Long = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val row = convertView as? RowView ?: RowView(ui).also { it.layoutParams = ViewGroup.LayoutParams(-1, -2) }
                row.bind(items[position])
                return row
            }
        }
        setOnItemClickListener { _, _, position, _ -> onItemClick?.accept(position) }
        setOnItemLongClickListener { _, _, position, _ -> onItemLongClick?.test(position) ?: false }
    }

    init {
        addView(listView, LayoutParams(-1, -1))
        addView(emptyView, LayoutParams(-1, -2).apply { gravity = Gravity.CENTER })
    }

    fun setItems(items: List<YHostedListItem>) {
        this.items = items.toList()
        emptyView.text = emptyText.ifBlank { if (this.items.isEmpty()) ui.hostedString(R.string.yc_hosted_empty) else "" }
        emptyView.visibility = if (this.items.isEmpty()) View.VISIBLE else View.GONE
        listView.visibility = if (this.items.isEmpty()) View.GONE else View.VISIBLE
        (listView.adapter as BaseAdapter).notifyDataSetChanged()
    }

    fun items(): List<YHostedListItem> = items
    fun setEmptyText(text: String) {
        emptyText = text
        emptyView.text = text
        emptyView.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        listView.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
    }
    fun setOnItemClick(listener: IntConsumer?) { onItemClick = listener }
    fun setOnItemLongClick(listener: IntPredicate?) { onItemLongClick = listener }
    fun notifyChanged() { (listView.adapter as BaseAdapter).notifyDataSetChanged() }
    fun scrollToPosition(position: Int) { listView.setSelection(position.coerceIn(0, maxOf(0, items.size - 1))) }
    fun scrollToTop() { listView.setSelection(0) }

    private class RowView(private val ui: YHostedUi) : LinearLayout(ui.theme.context) {
        private val t = ui.theme
        private val components = CommonUiComponents(t)
        private val iconView = ImageView(t.context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        private val titleView = t.label("", t.metrics.rowText, t.text, true)
        private val summaryView = t.label("", t.metrics.bodyText, t.secondary)
        private val valueView = t.label("", t.metrics.valueText, t.secondary).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPaddingRelative(t.dp(6), 0, t.dp(2), 0)
        }
        private val badgeView = t.pill("")
        private val arrowView = components.arrow("chevron-right")
        private val labels = t.column()

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = t.dp(t.metrics.rowHeight)
            setPaddingRelative(t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical), t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical))
            addView(iconView, LayoutParams(t.dp(t.metrics.iconSize), t.dp(t.metrics.iconSize)).apply { marginEnd = t.dp(t.metrics.iconGap) })
            labels.addView(titleView)
            labels.addView(summaryView.apply { setPadding(0, t.dp(2), 0, 0) })
            addView(labels, LayoutParams(0, -2, 1f))
            addView(valueView, LayoutParams(-2, -2))
            addView(badgeView, LayoutParams(-2, -2).apply { marginStart = t.dp(6) })
            addView(arrowView, LayoutParams(t.dp(20), t.dp(20)).apply { marginStart = t.dp(6) })
        }

        fun bind(item: YHostedListItem) {
            titleView.text = item.title
            titleView.setTextColor(if (item.enabled) t.text else t.secondary)
            summaryView.text = item.summary
            summaryView.visibility = if (item.summary.isBlank()) View.GONE else View.VISIBLE
            valueView.text = item.value
            valueView.visibility = if (item.value.isBlank()) View.GONE else View.VISIBLE
            badgeView.text = item.badge
            badgeView.visibility = if (item.badge.isBlank()) View.GONE else View.VISIBLE
            badgeView.setTextColor(ui.toneColor(item.badgeTone))
            badgeView.background = t.shape(blend(t.surface, ui.toneColor(item.badgeTone), 0.13f), 50)
            if (item.icon != null) {
                iconView.visibility = View.VISIBLE
                iconView.setImageDrawable(CommonIcons.drawable(item.icon, t.secondary))
            } else {
                iconView.visibility = View.GONE
            }
            arrowView.visibility = if (item.showChevron) View.VISIBLE else View.GONE
            alpha = if (item.enabled) 1f else 0.55f
            background = t.rowBackground()
        }

        private fun blend(a: Int, b: Int, f: Float): Int = android.graphics.Color.rgb(
            (android.graphics.Color.red(a) * (1 - f) + android.graphics.Color.red(b) * f).toInt(),
            (android.graphics.Color.green(a) * (1 - f) + android.graphics.Color.green(b) * f).toInt(),
            (android.graphics.Color.blue(a) * (1 - f) + android.graphics.Color.blue(b) * f).toInt()
        )
    }
}
