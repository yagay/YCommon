package com.yagay.common.hosted

import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import java.util.function.IntConsumer

/** Single-choice segmented filter strip, horizontally scrollable when labels overflow. */
class YHostedSegmented internal constructor(
    private val ui: YHostedUi,
    private val labels: List<String>,
    initial: Int,
    private val onSelect: IntConsumer?
) : HorizontalScrollView(ui.theme.context) {
    private val t = ui.theme
    private val strip = t.row()
    private var selected = if (labels.isEmpty()) -1 else initial.coerceIn(0, labels.lastIndex)

    init {
        isHorizontalScrollBarEnabled = false
        clipToPadding = false
        setPadding(t.dp(t.metrics.pagePadding), t.dp(4), t.dp(t.metrics.pagePadding), t.dp(4))
        addView(strip, ViewGroup.LayoutParams(-2, -2))
        render()
    }

    fun selectedIndex(): Int = selected

    @JvmOverloads
    fun select(index: Int, notify: Boolean = true) {
        if (index !in labels.indices || index == selected) return
        selected = index
        render()
        if (notify) onSelect?.accept(index)
    }

    private fun render() {
        strip.removeAllViews()
        labels.forEachIndexed { index, label ->
            val segment = t.segment(label, index == selected) { select(index) }
            strip.addView(segment, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = t.dp(6) })
        }
    }
}
