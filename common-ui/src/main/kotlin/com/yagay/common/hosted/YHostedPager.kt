package com.yagay.common.hosted

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import java.util.function.IntConsumer

/**
 * Hosted page pager with horizontally scrollable segmented tabs and lazy page factories.
 * Pages keep their view state once created; only the selected page is visible.
 */
class YHostedPager internal constructor(
    private val ui: YHostedUi,
    labels: List<String>,
    private val factories: List<java.util.function.Supplier<View>>,
    initialIndex: Int = 0,
    private val onChange: IntConsumer? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val titles = labels.toMutableList()
    private val pages = arrayOfNulls<View>(factories.size)
    private val strip = t.row()
    private val tabsScroll = HorizontalScrollView(t.context).apply {
        isHorizontalScrollBarEnabled = false
        clipToPadding = false
        setPadding(t.dp(t.metrics.pagePadding), t.dp(8), t.dp(t.metrics.pagePadding), t.dp(2))
        addView(strip, ViewGroup.LayoutParams(-2, -2))
    }
    private val body = FrameLayout(t.context)
    private var index = initialIndex.coerceIn(0, maxOf(0, factories.size - 1))
    private var rendered = -1

    init {
        require(labels.isNotEmpty() && labels.size == factories.size) { "labels/pages mismatch" }
        orientation = VERTICAL
        setBackgroundColor(t.page)
        addView(tabsScroll, LayoutParams(-1, -2))
        addView(body, LayoutParams(-1, 0, 1f))
        renderTabs()
        select(index, notify = false)
    }

    val selectedIndex: Int get() = index
    fun pageCount(): Int = factories.size

    fun select(position: Int) {
        select(position, notify = true)
    }

    private fun select(position: Int, notify: Boolean) {
        if (position !in factories.indices) return
        val changed = position != index
        index = position
        factories.indices.forEach { i ->
            if (i == index) {
                if (pages[i] == null) {
                    val created = factories[i].get()
                    pages[i] = created
                    body.addView(created, FrameLayout.LayoutParams(-1, -1))
                }
                pages[i]?.visibility = View.VISIBLE
            } else {
                pages[i]?.visibility = View.GONE
            }
        }
        renderTabs()
        if (notify && changed) onChange?.accept(index)
    }

    private fun renderTabs() {
        if (rendered == index) return
        rendered = index
        strip.removeAllViews()
        titles.forEachIndexed { i, label ->
            val segment = t.segment(label, i == index) { if (i != index) select(i) }
            strip.addView(segment, LayoutParams(-2, -2).apply { marginEnd = t.dp(6) })
        }
        strip.post { tabsScroll.smoothScrollTo(maxOf(0, strip.getChildAt(index)?.left ?: 0), 0) }
    }

    fun setLabel(position: Int, label: String) {
        if (position !in titles.indices) return
        titles[position] = label
        rendered = -1
        renderTabs()
    }

    fun currentPage(): View? = pages.getOrNull(index)
}
