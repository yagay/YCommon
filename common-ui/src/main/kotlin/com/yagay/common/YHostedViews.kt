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
    fun card(parent: LinearLayout): LinearLayout = components.card(parent)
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
