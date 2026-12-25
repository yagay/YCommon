package com.yagay.xhongguo.ui

import android.app.AlertDialog
import android.widget.*
import android.view.View

/** Generic structured evidence/diff dialogs, independent of diagnostic transport or host policy. */
object CommonDetailDialogs {
    data class Detail(val group: String, val title: String, val description: String)
    @JvmStatic fun details(theme: UiTheme, title: String, note: String, entries: List<Detail>, filter: Boolean): AlertDialog {
        val body = UiDialogs.content(theme)
        if (note.isNotBlank()) body.addView(theme.pageSummary(note))
        val list = theme.column()
        val scroll = UiDialogs.scrollable(theme, list).apply { layoutParams = LinearLayout.LayoutParams(-1, theme.dp(340)) }
        val groups = entries.map { it.group }.distinct()
        fun render(index: Int) {
            list.removeAllViews()
            val cards = CommonDashboardCards(theme, list)
            val visible = if (index == 0) entries else entries.filter { it.group == groups.getOrNull(index - 1) }
            if (visible.isEmpty()) cards.note("暂无记录")
            visible.groupBy { it.group }.forEach { (group, items) -> cards.heading(group + " · " + items.size); val card = cards.card(); items.forEach { cards.evidence(card, it.title, it.description) } }
            scroll.scrollTo(0, 0)
        }
        if (filter && groups.isNotEmpty()) {
            val spinner = Spinner(theme.dialogContext())
            spinner.adapter = ArrayAdapter(theme.dialogContext(), android.R.layout.simple_spinner_item, listOf("全部状态 · " + entries.size) + groups.map { g -> g + " · " + entries.count { it.group == g } }).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) { render(position) }
                override fun onNothingSelected(parent: AdapterView<*>?) { render(0) }
            }; body.addView(spinner)
        }
        body.addView(scroll); render(0)
        return AlertDialog.Builder(theme.dialogContext()).setTitle(title).setView(body).setPositiveButton("关闭", null).showStyled(theme)
    }
    @JvmStatic fun confirm(theme: UiTheme, title: String, note: String, entries: List<Detail>, apply: () -> Unit): AlertDialog {
        val body = UiDialogs.content(theme); body.addView(theme.pageSummary(note))
        val cards = CommonDashboardCards(theme, body)
        entries.groupBy { it.group }.forEach { (group, items) -> cards.heading(group); val card = cards.card(); items.forEach { cards.line(card, it.title, it.description, "tune") } }
        return AlertDialog.Builder(theme.dialogContext()).setTitle(title).setView(UiDialogs.scrollable(theme, body))
            .setNegativeButton("取消", null).setPositiveButton("应用") { _, _ -> apply() }.showStyled(theme)
    }
    data class Option(val id: String, val label: String, val locked: Boolean)
    @JvmStatic fun choose(theme: UiTheme, title: String, options: List<Option>, selected: Set<String>, apply: (Set<String>) -> Unit): AlertDialog {
        val body = UiDialogs.content(theme); val input = CommonSearchField.create(theme, "搜索", ""); body.addView(input)
        val list = theme.column(); val scroll = UiDialogs.scrollable(theme, list); body.addView(scroll, LinearLayout.LayoutParams(-1, theme.dp(340)))
        val next = LinkedHashSet(selected); options.filter { it.locked }.forEach { next.remove(it.id) }
        var visible = options
        fun render(q: String) { visible = options.filter { it.label.contains(q, true) || it.id.contains(q, true) }; list.removeAllViews()
            for (option in visible) { val row = CommonSettingsRow(theme, option.label, false, true, false); val check = row.booleanControl(true, option.label)
                check.isChecked = option.id in next; check.isEnabled = !option.locked
                if (option.locked) row.detail("受保护")
                check.setOnCheckedChangeListener { _, checked -> if (checked) next.add(option.id) else next.remove(option.id) }
                row.row.setOnClickListener { if (check.isEnabled) check.isChecked = !check.isChecked }; list.addView(row.row)
            } }
        val controls = theme.row()
        controls.addView(theme.action("全选当前结果") { visible.filterNot { it.locked }.forEach { next.add(it.id) }; render(input.text.toString()) }, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(theme.action("取消当前选择") { visible.filterNot { it.locked }.forEach { next.remove(it.id) }; render(input.text.toString()) }, LinearLayout.LayoutParams(0, -2, 1f))
        body.addView(controls, 1); CommonSearchField.observe(input) { render(it) }; render("")
        return AlertDialog.Builder(theme.dialogContext()).setTitle(title).setView(body).setNegativeButton("取消", null)
            .setPositiveButton("应用") { _, _ -> apply(next.toSet()) }.showStyled(theme)
    }
    @JvmStatic fun order(theme: UiTheme, title: String, note: String, options: List<Option>, apply: (List<String>) -> Unit, reset: () -> Unit): AlertDialog {
        val body = UiDialogs.content(theme); body.addView(theme.pageSummary(note)); val list = theme.column()
        body.addView(UiDialogs.scrollable(theme, list), LinearLayout.LayoutParams(-1, theme.dp(340)))
        val items = options.filterNot { it.locked }.toMutableList()
        fun render() {
            list.removeAllViews(); items.forEachIndexed { index, item ->
                val row = theme.row(); row.addView(theme.label(item.label, 14, theme.text), LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(theme.button("↑", false) { if (index > 0) { java.util.Collections.swap(items, index, index - 1); render() } }, LinearLayout.LayoutParams(theme.dp(48), -2))
                row.addView(theme.button("↓", false) { if (index + 1 < items.size) { java.util.Collections.swap(items, index, index + 1); render() } }, LinearLayout.LayoutParams(theme.dp(48), -2))
                list.addView(row)
            }
        }; render()
        return AlertDialog.Builder(theme.dialogContext()).setTitle(title).setView(body).setNegativeButton("取消", null)
            .setNeutralButton("恢复默认") { _, _ -> reset() }.setPositiveButton("应用") { _, _ -> apply(items.map { it.id }) }.showStyled(theme)
    }
}
