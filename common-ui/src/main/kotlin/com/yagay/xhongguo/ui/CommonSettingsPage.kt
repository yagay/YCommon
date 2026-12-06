package com.yagay.xhongguo.ui

import android.app.AlertDialog
import android.widget.LinearLayout
import android.widget.ScrollView

/** Shared presentation, not feature eligibility or storage policy. */
object CommonSettingsPage {
    data class Option(val key: String, val title: String, val group: String, val icon: String)
    data class ListFrame(val scroll: ScrollView, val content: LinearLayout)

    @JvmStatic fun content(theme: UiTheme, top: Int, bottom: Int): LinearLayout =
        theme.column().apply {
            setBackgroundColor(theme.page)
            setPadding(theme.dp(theme.pagePadding), theme.dp(top), theme.dp(theme.pagePadding), theme.dp(bottom))
        }

    @JvmStatic fun list(theme: UiTheme, top: Int, bottom: Int, scrollbar: Boolean, clip: Boolean): ListFrame {
        val body = content(theme, top, bottom)
        val scroll = ScrollView(theme.context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = scrollbar
            clipToPadding = clip
            setBackgroundColor(theme.page)
            addView(body, android.widget.FrameLayout.LayoutParams(-1, -2))
        }
        return ListFrame(scroll, body)
    }

    @JvmStatic fun favorites(theme: UiTheme, options: List<Option>, selected: Collection<String>,
                             apply: (Set<String>) -> Unit): AlertDialog {
        val eligible = options.distinctBy { it.key }
        val keys = eligible.map { it.key }.toSet()
        val draft = selected.filter { it in keys }.toCollection(LinkedHashSet())
        val body = UiDialogs.content(theme)
        val renderer = SettingsSectionRenderer(theme)
        eligible.groupBy { it.group }.forEach { (name, items) ->
            val section = renderer.create(body, name, items.first().icon, false)
            items.forEach { item ->
                val check = theme.checkBox().apply {
                    text = item.title
                    setTextColor(theme.text)
                    isChecked = item.key in draft
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) draft.add(item.key) else draft.remove(item.key)
                    }
                }
                section.body.addView(check, LinearLayout.LayoutParams(-1, -2).apply {
                    marginStart = theme.dp(8); marginEnd = theme.dp(8)
                })
            }
        }
        if (eligible.isEmpty()) body.addView(theme.pageSummary("没有可管理的功能"))
        return AlertDialog.Builder(theme.dialogContext()).setTitle("常用功能")
            .setView(UiDialogs.scrollable(theme, body)).setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ -> apply(draft.toSet()) }.showStyled(theme)
    }

    @JvmStatic fun confirm(theme: UiTheme, title: String, message: String, positive: String,
                           action: () -> Unit): AlertDialog =
        AlertDialog.Builder(theme.dialogContext()).setTitle(title).setMessage(message)
            .setNegativeButton("取消", null).setPositiveButton(positive) { _, _ -> action() }
            .showStyled(theme)
}
