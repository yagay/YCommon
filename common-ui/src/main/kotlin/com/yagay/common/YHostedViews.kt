package com.yagay.common

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.yagay.xhongguo.ui.CommonSearchField
import com.yagay.xhongguo.ui.CommonUiComponents
import com.yagay.xhongguo.ui.UiTheme

/** Native embedded pages use the existing shared theme and controls, not framework default widgets.
 * Host owns window insets; this helper deliberately never adds system bar padding. */
class YHostedViews(context: Context) {
    val theme: UiTheme = YAppearancePreferences.theme(context)
    private val components = CommonUiComponents(theme)

    fun page(): LinearLayout = theme.column().apply {
        setBackgroundColor(theme.page)
        val p = theme.dp(theme.pagePadding)
        setPadding(p, p, p, p)
    }
    /** Padded card for hosted pages whose children are raw labels, switches, pickers and buttons. */
    fun card(parent: LinearLayout): LinearLayout = object : LinearLayout(theme.context) {
        override fun onViewAdded(child: View) {
            super.onViewAdded(child)
            if (child is com.yagay.xhongguo.ui.CommonPageSummary) child.setHostedCard(true)
            val lp = child.layoutParams as? LinearLayout.LayoutParams ?: return
            if (childCount > 1 && lp.topMargin == 0) {
                lp.topMargin = theme.dp(if (child is com.yagay.xhongguo.ui.CommonPageSummary) 4 else 8)
            }
        }
        override fun onViewRemoved(child: View) {
            super.onViewRemoved(child)
            if (child is com.yagay.xhongguo.ui.CommonPageSummary) child.setHostedCard(false)
        }
    }.apply {
        orientation = LinearLayout.VERTICAL
        theme.applyCardSurface(this)
        val h = theme.dp(theme.metrics.horizontalInset)
        val v = theme.dp(if (theme.compact) 10 else 12)
        setPadding(h, v, h, v)
        parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = theme.dp(theme.cardGap) })
    }
    /** Multi-page hosted surface: a horizontal page selector plus one visible page at a time.
     * Each page is a complete hosted page view (usually ui.scroll(page) or a page with ui.body list). */
    fun paged(labels: List<String>, pages: List<View>): LinearLayout {
        require(labels.isNotEmpty() && labels.size == pages.size) { "labels/pages mismatch" }
        val root = LinearLayout(theme.context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.page)
        }
        val pad = theme.dp(theme.pagePadding)
        val strip = theme.row()
        val tabs = HorizontalScrollView(theme.context).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(pad, theme.dp(8), pad, theme.dp(2))
            addView(strip, ViewGroup.LayoutParams(-2, -2))
        }
        val body = FrameLayout(theme.context)
        pages.forEach { page ->
            page.visibility = View.GONE
            body.addView(page, FrameLayout.LayoutParams(-1, -1))
        }
        fun select(index: Int) {
            pages.forEachIndexed { i, page -> page.visibility = if (i == index) View.VISIBLE else View.GONE }
            strip.removeAllViews()
            labels.forEachIndexed { i, label ->
                strip.addView(theme.segment(label, i == index) { if (i != index) select(i) },
                    LinearLayout.LayoutParams(-2, -2).apply { marginEnd = theme.dp(6) })
            }
        }
        select(0)
        root.addView(tabs, LinearLayout.LayoutParams(-1, -2))
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }
    fun section(parent: LinearLayout, title: String): LinearLayout {
        if (title.isNotBlank()) parent.addView(theme.sectionTitle(title))
        return card(parent)
    }
    fun label(text: String): TextView = theme.label(text)
    fun pill(text: String, tint: Int = theme.secondary): TextView = theme.pill(text, tint)
    fun summary(text: String): TextView = theme.pageSummary(text)
    fun button(text: String, action: Runnable): TextView = theme.button(text, true) { action.run() }
    fun secondaryButton(text: String, action: Runnable): TextView = theme.button(text, false) { action.run() }
    fun progress(max: Int = 100): ProgressBar = ProgressBar(theme.context, null, android.R.attr.progressBarStyleHorizontal).apply {
        this.max = max
        progressTintList = ColorStateList.valueOf(theme.accent)
        progressBackgroundTintList = ColorStateList.valueOf(theme.muted)
    }
    fun switchControl(text: String, checked: Boolean): Switch = theme.toggle().apply {
        this.text = text
        setTextColor(theme.text)
        isChecked = checked
    }
    fun search(hint: String): EditText = CommonSearchField.create(theme, hint, "")
    fun scroll(content: View): ScrollView = ScrollView(theme.context).apply {
        isFillViewport = true
        addView(content, FrameLayout.LayoutParams(-1, -2))
    }
    /** Flexible body of a native embedded screen. */
    fun body(parent: LinearLayout, content: View) {
        parent.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
    }
    fun choices(labels: List<String>): Spinner = Spinner(theme.dialogContext()).apply {
        adapter = object : ArrayAdapter<String>(theme.context, android.R.layout.simple_spinner_item, labels) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (convertView as? TextView ?: theme.label("")).apply {
                    text = getItem(position); setPadding(theme.dp(12), theme.dp(12), theme.dp(12), theme.dp(12))
                }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
                getView(position, convertView, parent).apply { setBackgroundColor(theme.surface) }
        }
        backgroundTintList = ColorStateList.valueOf(theme.secondary)
    }
    fun list(): ListView = ListView(theme.context).apply {
        setBackgroundColor(theme.surface)
        divider = android.graphics.drawable.ColorDrawable(theme.separatorColor)
        dividerHeight = theme.dp(1)
    }
    fun setRows(list: ListView, rows: List<String>) {
        list.adapter = object : ArrayAdapter<String>(theme.context, android.R.layout.simple_list_item_1, rows) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (convertView as? TextView ?: theme.label("")).apply {
                    text = getItem(position); setTextColor(theme.text)
                    minHeight = theme.dp(theme.metrics.touchTarget)
                    setPadding(theme.dp(12), theme.dp(8), theme.dp(12), theme.dp(8))
                }
        }
    }
    fun dialog(title: String, message: String): AlertDialog.Builder =
        AlertDialog.Builder(theme.dialogContext()).setTitle(title).setMessage(message)
            .setNegativeButton(android.R.string.cancel, null)
}
