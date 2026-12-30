package com.yagay.common.hosted

import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.yagay.common.ui.R
import java.util.function.Consumer

/** Search field with optional filter chips and sort selector. */
class YHostedSearchBar internal constructor(
    private val ui: YHostedUi,
    hint: String,
    private var onQuery: Consumer<String>?,
    private var onFilter: Consumer<String>?,
    private var onSort: Consumer<String>?
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val input: EditText = ui.search(hint)
    private val chipRow = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val chipScroll = HorizontalScrollView(t.context).apply {
        isHorizontalScrollBarEnabled = false
        addView(chipRow, LayoutParams(-2, -2))
    }
    private var chips: List<YHostedFilterChip> = emptyList()
    private var sortOptions: List<String> = emptyList()
    private var selectedFilter: String = ""
    private var selectedSort: String = ""

    init {
        orientation = VERTICAL
        setPadding(t.dp(8), t.dp(4), t.dp(8), t.dp(4))
        addView(input, LayoutParams(-1, t.dp(44)))
        addView(chipScroll, LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { onQuery?.accept(s?.toString().orEmpty()) }
        })
        chipScroll.visibility = View.GONE
    }

    fun setOnQuery(listener: Consumer<String>?) { onQuery = listener }
    fun setOnFilter(listener: Consumer<String>?) { onFilter = listener }
    fun setOnSort(listener: Consumer<String>?) { onSort = listener }
    fun query(): String = input.text?.toString().orEmpty()
    fun setQuery(value: String) { input.setText(value) }
    fun selectedFilter(): String = selectedFilter
    fun selectedSort(): String = selectedSort

    fun setChips(chips: List<YHostedFilterChip>) {
        this.chips = chips
        selectedFilter = chips.firstOrNull { it.selected }?.id.orEmpty()
        rebuild()
    }

    fun setSortOptions(options: List<String>) {
        sortOptions = options
        rebuild()
    }

    fun selectFilter(id: String) {
        selectedFilter = id
        chips = chips.map { it.copy(selected = it.id == id) }
        rebuild()
        onFilter?.accept(id)
    }

    private fun rebuild() {
        chipRow.removeAllViews()
        chips.forEach { chip ->
            val active = chip.id == selectedFilter
            val label = if (chip.count >= 0) "${chip.label} ${chip.count}" else chip.label
            val pill = t.label(label, 12, if (active) t.onAccent else t.secondary, active).apply {
                setPadding(t.dp(10), t.dp(6), t.dp(10), t.dp(6))
                background = t.shape(if (active) t.accent else t.muted, 50)
                setOnClickListener { selectFilter(if (selectedFilter == chip.id) "" else chip.id) }
            }
            chipRow.addView(pill, LayoutParams(-2, -2).apply { marginEnd = t.dp(6) })
        }
        sortOptions.forEachIndexed { index, option ->
            val label = "↕ $option"
            val active = option == selectedSort
            val pill = t.label(label, 12, if (active) t.accent else t.secondary, active).apply {
                setPadding(t.dp(10), t.dp(6), t.dp(10), t.dp(6))
                background = t.shape(if (active) t.accentSoft else t.muted, 50)
                setOnClickListener { selectedSort = option; rebuild(); onSort?.accept(option) }
            }
            chipRow.addView(pill, LayoutParams(-2, -2).apply { marginStart = t.dp(6) })
        }
        chipScroll.visibility = if (chips.isEmpty() && sortOptions.isEmpty()) View.GONE else View.VISIBLE
    }
}

/** Bottom batch-action bar shown while a grid/list selection is active. */
class YHostedSelectionBar internal constructor(private val ui: YHostedUi) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val countView = t.label("", 13, t.text, true)
    private val actionHost = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END or Gravity.CENTER_VERTICAL }
    private var selectAll: Runnable? = null
    private var clear: Runnable? = null
    private var invert: Runnable? = null
    private var total = 0

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(t.surface)
        setPadding(t.dp(10), t.dp(6), t.dp(6), t.dp(6))
        addView(countView, LayoutParams(0, -2, 1f))
        val controls = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        controls.addView(t.textAction(ui.hostedString(R.string.yc_hosted_select_all), t.accent) { selectAll?.run() })
        controls.addView(t.textAction(ui.hostedString(R.string.yc_hosted_clear_selection), t.secondary) { clear?.run() })
        addView(controls, LayoutParams(-2, -2))
        addView(actionHost, LayoutParams(-2, -2))
        visibility = View.GONE
    }

    fun setOnSelectAll(action: Runnable?) { selectAll = action }
    fun setOnClear(action: Runnable?) { clear = action }
    fun setOnInvert(action: Runnable?) { invert = action }

    fun setActions(actions: List<YHostedAction>) {
        actionHost.removeAllViews()
        actions.forEach { action ->
            val button = if (action.icon != null && action.label.isBlank()) ui.iconButton(action.icon, action.label) { action.onClick.run() }
            else t.textAction(action.label, ui.toneColor(action.tone)) { action.onClick.run() }
            button.isEnabled = action.enabled
            actionHost.addView(button, LayoutParams(-2, -2).apply { marginStart = t.dp(4) })
        }
    }

    fun update(selectedCount: Int, totalCount: Int = total) {
        total = totalCount
        visibility = if (selectedCount > 0) View.VISIBLE else View.GONE
        countView.text = "${ui.hostedString(R.string.yc_hosted_selected)} $selectedCount"
    }

    fun bind(grid: YHostedRichGrid, actions: List<YHostedAction> = emptyList()) {
        setActions(actions)
        setOnSelectAll { grid.selectAll() }
        setOnClear { grid.exitSelectionMode() }
        setOnInvert { grid.invertSelection() }
        grid.setSelectionObserver { update(grid.selectedCount(), grid.items().size) }
        update(grid.selectedCount(), grid.items().size)
    }
}

/** Grouped section list with header rows and clickable hosted items. */
class YHostedSectionedList internal constructor(
    private val ui: YHostedUi,
    sections: List<YHostedAccordionSection> = emptyList(),
    private val onItemClick: java.util.function.BiConsumer<Int, Int>? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private var entries: List<YHostedAccordionSection> = sections
    private val host = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }

    init {
        orientation = VERTICAL
        setBackgroundColor(t.page)
        addView(host, LayoutParams(-1, -2))
        rebuild()
    }

    fun setSections(sections: List<YHostedAccordionSection>) { entries = sections; rebuild() }

    private fun rebuild() {
        host.removeAllViews()
        entries.forEachIndexed { sectionIndex, section ->
            val header = t.label(section.title, 13, t.accent, true).apply {
                setPadding(t.dp(12), t.dp(10), t.dp(12), t.dp(4))
                setBackgroundColor(t.surface)
            }
            host.addView(header, LayoutParams(-1, -2))
            section.items.forEachIndexed { itemIndex, item ->
                val row = ui.actionRow(item.title, item.summary, item.icon, item.value, item.badgeTone, item.enabled) {
                    onItemClick?.accept(sectionIndex, itemIndex)
                }
                row.setValue(item.value)
                host.addView(row, LayoutParams(-1, -2))
            }
        }
    }
}

/** Grouped accordion list with expandable sections and hosted rows. */
class YHostedAccordionList internal constructor(
    private val ui: YHostedUi,
    sections: List<YHostedAccordionSection> = emptyList(),
    private val onItemClick: Consumer<Int>? = null,
    private val onSectionToggle: Consumer<String>? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private var entries: List<YHostedAccordionSection> = sections
    private val host = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }

    init {
        orientation = VERTICAL
        setBackgroundColor(t.page)
        addView(host, LayoutParams(-1, -2))
        rebuild()
    }

    fun setSections(sections: List<YHostedAccordionSection>) {
        entries = sections
        rebuild()
    }
    fun sections(): List<YHostedAccordionSection> = entries

    fun toggle(id: String) {
        entries = entries.map { if (it.id == id) it.copy(expanded = !it.expanded) else it }
        rebuild()
        onSectionToggle?.accept(id)
    }

    private fun rebuild() {
        host.removeAllViews()
        entries.forEach { section ->
            val header = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = t.dp(48)
                setPadding(t.dp(12), t.dp(8), t.dp(12), t.dp(8))
                setBackgroundColor(t.surface)
                addView(t.label(section.title, 15, t.text, true), LayoutParams(0, -2, 1f))
                if (section.summary.isNotBlank()) addView(t.label(section.summary, 12, t.secondary), LayoutParams(-2, -2).apply { marginEnd = t.dp(8) })
                addView(t.pill(section.items.size.toString(), t.secondary), LayoutParams(-2, -2))
                addView(ui.icon(if (section.expanded) "chevron-up" else "chevron-down", t.secondary, 20), LayoutParams(t.dp(22), t.dp(22)).apply { marginStart = t.dp(6) })
                setOnClickListener { toggle(section.id) }
            }
            host.addView(header, LayoutParams(-1, -2))
            if (section.expanded) {
                section.items.forEachIndexed { index, item ->
                    val row = ui.actionRow(item.title, item.summary, item.icon, item.value, item.badgeTone, item.enabled) {
                        onItemClick?.accept(index)
                    }
                    row.setValue(item.value)
                    host.addView(row, LayoutParams(-1, -2))
                }
            }
        }
    }
}
