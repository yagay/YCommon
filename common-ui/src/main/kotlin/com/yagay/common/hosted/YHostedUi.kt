package com.yagay.common.hosted

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.yagay.common.YAppearancePreferences
import com.yagay.common.ui.CommonSearchField
import com.yagay.common.ui.R
import com.yagay.common.ui.CommonSettingsEditors
import com.yagay.common.ui.CommonUiComponents
import com.yagay.common.ui.UiDialogs
import com.yagay.common.ui.UiIcon
import com.yagay.common.ui.UiTheme
import com.yagay.common.ui.showStyled
import java.util.function.Consumer
import java.util.function.Function
import java.util.function.IntConsumer

/**
 * Hosted UI toolkit for embedded plugin pages.
 *
 * It reuses the host [UiTheme] and [CommonUiComponents], and adds page-level building
 * blocks: scaffold, lazy pager, settings/action rows, rich lists, state surfaces, data
 * views, semantic banners, dialogs and a navigator stack. It never adds system-bar padding;
 * the host activity owns window insets.
 */
open class YHostedUi(val context: Context) {
    val theme: UiTheme = YAppearancePreferences.theme(context)
    internal val components = CommonUiComponents(theme)

    private fun dp(value: Int): Int = theme.dp(value)
    internal fun hostedString(id: Int): String = context.getString(id)

    fun toneColor(tone: YHostedTone): Int = when (tone) {
        YHostedTone.NEUTRAL -> theme.secondary
        YHostedTone.ACCENT, YHostedTone.INFO -> theme.accent
        YHostedTone.SUCCESS -> theme.success
        YHostedTone.WARNING -> theme.warning
        YHostedTone.DANGER -> theme.danger
    }

    private fun blend(a: Int, b: Int, f: Float): Int = Color.rgb(
        (Color.red(a) * (1 - f) + Color.red(b) * f).toInt(),
        (Color.green(a) * (1 - f) + Color.green(b) * f).toInt(),
        (Color.blue(a) * (1 - f) + Color.blue(b) * f).toInt()
    )

    // ---------------------------------------------------------------------
    // Page containers
    // ---------------------------------------------------------------------

    fun page(): LinearLayout = theme.column().apply {
        setBackgroundColor(theme.page)
        val p = theme.dp(theme.pagePadding)
        setPadding(p, p, p, p)
    }

    /** Padded card for hosted pages whose children are labels, rows, switches and pickers. */
    fun card(parent: LinearLayout): LinearLayout = object : LinearLayout(theme.context) {
        override fun onViewAdded(child: View) {
            super.onViewAdded(child)
            if (child is com.yagay.common.ui.CommonPageSummary) child.setHostedCard(true)
            val lp = child.layoutParams as? LinearLayout.LayoutParams ?: return
            if (childCount > 1 && lp.topMargin == 0) {
                lp.topMargin = theme.dp(if (child is com.yagay.common.ui.CommonPageSummary) 4 else 8)
            }
        }
        override fun onViewRemoved(child: View) {
            super.onViewRemoved(child)
            if (child is com.yagay.common.ui.CommonPageSummary) child.setHostedCard(false)
        }
    }.apply {
        orientation = LinearLayout.VERTICAL
        theme.applyCardSurface(this)
        val h = theme.dp(theme.metrics.horizontalInset)
        val v = theme.dp(if (theme.compact) 10 else 12)
        setPadding(h, v, h, v)
        parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = theme.dp(theme.cardGap) })
    }

    fun section(parent: LinearLayout, title: String): LinearLayout {
        if (title.isNotBlank()) parent.addView(theme.sectionTitle(title))
        return card(parent)
    }

    fun scroll(content: View): ScrollView = ScrollView(theme.context).apply {
        isFillViewport = true
        addView(content, android.widget.FrameLayout.LayoutParams(-1, -2))
    }

    /** Weighted body of a page that is not itself scrollable (for example a rich list). */
    fun body(parent: LinearLayout, content: View) {
        parent.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    @JvmOverloads
    fun toolbar(title: String, subtitle: String = "", back: Runnable? = null, actions: List<YHostedAction> = emptyList()): LinearLayout {
        val bar = theme.row().apply {
            minimumHeight = dp(56)
            setPadding(dp(theme.pagePadding), 0, dp(theme.pagePadding), 0)
        }
        if (back != null) {
            bar.addView(components.iconButton("chevron-right", hostedString(R.string.yc_hosted_back)) { back.run() }.apply { rotation = 180f },
                LinearLayout.LayoutParams(dp(theme.metrics.touchTarget), dp(theme.metrics.touchTarget)).apply { marginEnd = dp(4) })
        }
        val titles = theme.column().apply {
            addView(theme.label(title, 20, theme.text, true).apply { maxLines = 1 })
            if (subtitle.isNotBlank()) addView(theme.label(subtitle, theme.metrics.bodyText, theme.secondary).apply {
                setPadding(0, dp(1), 0, 0); maxLines = 2
            })
        }
        bar.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        actions.forEach { action ->
            if (action.icon != null && action.label.isBlank()) {
                val button = components.iconButton(action.icon, action.label) { action.onClick.run() }
                button.isEnabled = action.enabled
                button.alpha = if (action.enabled) 1f else 0.45f
                bar.addView(button, LinearLayout.LayoutParams(dp(theme.metrics.touchTarget), dp(theme.metrics.touchTarget)))
            } else {
                val button = theme.textAction(action.label, toneColor(action.tone)) { action.onClick.run() }
                button.isEnabled = action.enabled
                button.alpha = if (action.enabled) 1f else 0.45f
                bar.addView(button, LinearLayout.LayoutParams(-2, -2))
            }
        }
        return bar
    }

    @JvmOverloads
    fun scaffold(title: String, subtitle: String = "", back: Runnable? = null, actions: List<YHostedAction> = emptyList()): YHostedScaffold =
        YHostedScaffold(this, title, subtitle, back, actions)

    @JvmOverloads
    fun pager(labels: List<String>, pages: List<View>, initialIndex: Int = 0, onChange: IntConsumer? = null): YHostedPager =
        YHostedPager(this, labels, pages.map { view -> java.util.function.Supplier { view } }, initialIndex, onChange)

    @JvmOverloads
    fun lazyPager(labels: List<String>, factories: List<java.util.function.Supplier<View>>, initialIndex: Int = 0, onChange: IntConsumer? = null): YHostedPager =
        YHostedPager(this, labels, factories, initialIndex, onChange)

    /** Legacy pager entry point returning a plain view. */
    @JvmOverloads
    fun paged(labels: List<String>, pages: List<View>, initialIndex: Int = 0): LinearLayout =
        pager(labels, pages, initialIndex)

    fun navigator(): YHostedNavigator = YHostedNavigator(this)

    // ---------------------------------------------------------------------
    // Basic controls
    // ---------------------------------------------------------------------

    fun label(text: String): TextView = theme.label(text)
    fun pill(text: String, tint: Int = theme.secondary): TextView = theme.pill(text, tint)
    fun statusPill(text: String, tone: YHostedTone = YHostedTone.NEUTRAL): TextView = theme.pill(text, toneColor(tone))
    fun summary(text: String): TextView = theme.pageSummary(text)
    fun button(text: String, action: Runnable): TextView = theme.button(text, true) { action.run() }
    fun secondaryButton(text: String, action: Runnable): TextView = theme.button(text, false) { action.run() }
    fun progress(max: Int = 100): ProgressBar = ProgressBar(theme.context, null, android.R.attr.progressBarStyleHorizontal).apply {
        this.max = max
        progressTintList = ColorStateList.valueOf(theme.accent)
        progressBackgroundTintList = ColorStateList.valueOf(theme.muted)
    }
    fun switchControl(text: String, checked: Boolean): android.widget.Switch = theme.toggle().apply {
        this.text = text
        setTextColor(theme.text)
        isChecked = checked
    }
    fun search(hint: String): android.widget.EditText = CommonSearchField.create(theme, hint, "")
    fun choices(labels: List<String>): android.widget.Spinner = android.widget.Spinner(theme.dialogContext()).apply {
        adapter = object : android.widget.ArrayAdapter<String>(theme.context, android.R.layout.simple_spinner_item, labels) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                (convertView as? TextView ?: theme.label("")).apply {
                    text = getItem(position)
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                }
            override fun getDropDownView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                getView(position, convertView, parent).apply { setBackgroundColor(theme.surface) }
        }
        backgroundTintList = ColorStateList.valueOf(theme.secondary)
    }
    fun icon(name: String, tint: Int = theme.secondary, sizeDp: Int = 24): View = UiIcon(theme.context, name, tint, sizeDp)
    fun iconButton(name: String, description: String, action: Runnable): View = components.iconButton(name, description) { action.run() }
    fun divider(parent: LinearLayout) { components.divider(parent) }
    fun segmented(labels: List<String>, selected: Int, onSelect: IntConsumer?): YHostedSegmented = YHostedSegmented(this, labels, selected, onSelect)

    // ---------------------------------------------------------------------
    // Rows
    // ---------------------------------------------------------------------

    @JvmOverloads
    fun switchRow(parent: LinearLayout, title: String, checked: Boolean, summary: String = "", onChange: Consumer<Boolean>? = null): YHostedSwitchRow {
        val row = YHostedSwitchRow(this, title, checked, summary, onChange)
        parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        return row
    }

    @JvmOverloads
    fun switchRow(title: String, checked: Boolean, summary: String = "", onChange: Consumer<Boolean>? = null): YHostedSwitchRow =
        YHostedSwitchRow(this, title, checked, summary, onChange)

    fun actionRow(parent: LinearLayout, title: String, summary: String, icon: String?, onClick: Runnable): YHostedActionRow =
        actionRow(parent, title, summary, icon, "", YHostedTone.NEUTRAL, true, onClick)

    fun actionRow(parent: LinearLayout, title: String, summary: String, icon: String?, value: String, onClick: Runnable): YHostedActionRow =
        actionRow(parent, title, summary, icon, value, YHostedTone.NEUTRAL, true, onClick)

    fun actionRow(parent: LinearLayout, title: String, summary: String, icon: String?, value: String, tone: YHostedTone, enabled: Boolean, onClick: Runnable?): YHostedActionRow {
        val row = YHostedActionRow(this, title, summary, icon, value, tone, enabled, onClick)
        parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        return row
    }

    @JvmOverloads
    fun actionRow(title: String, summary: String = "", icon: String? = null, value: String = "", tone: YHostedTone = YHostedTone.NEUTRAL, enabled: Boolean = true, onClick: Runnable? = null): YHostedActionRow =
        YHostedActionRow(this, title, summary, icon, value, tone, enabled, onClick)

    @JvmOverloads
    fun valueRow(parent: LinearLayout, title: String, value: String, summary: String = "", tone: YHostedTone = YHostedTone.NEUTRAL): YHostedValueRow {
        val row = YHostedValueRow(this, title, value, summary, tone)
        parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        return row
    }

    @JvmOverloads
    fun valueRow(title: String, value: String, summary: String = "", tone: YHostedTone = YHostedTone.NEUTRAL): YHostedValueRow =
        YHostedValueRow(this, title, value, summary, tone)

    @JvmOverloads
    fun keyValueRow(parent: LinearLayout, title: String, value: String, summary: String = "", tone: YHostedTone = YHostedTone.NEUTRAL): YHostedValueRow =
        valueRow(parent, title, value, summary, tone)

    fun sliderRow(parent: LinearLayout, title: String, summary: String, min: Int, max: Int, step: Int, value: Int, onChange: IntConsumer?): YHostedSliderRow {
        val row = YHostedSliderRow(this, title, summary, min, max, step, value, onChange)
        parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        return row
    }

    @JvmOverloads
    fun sliderRow(title: String, summary: String = "", min: Int = 0, max: Int = 100, step: Int = 1, value: Int = min, onChange: IntConsumer? = null): YHostedSliderRow =
        YHostedSliderRow(this, title, summary, min, max, step, value, onChange)

    fun choiceRow(parent: LinearLayout, title: String, summary: String, labels: List<String>, selected: Int, onSelect: IntConsumer?): YHostedActionRow {
        var current = if (labels.isEmpty()) 0 else selected.coerceIn(0, labels.lastIndex)
        lateinit var row: YHostedActionRow
        val click = Runnable {
            choose(title, labels, current) { index ->
                current = index
                row.setValue(labels.getOrNull(index).orEmpty())
                onSelect?.accept(index)
            }
        }
        row = YHostedActionRow(this, title, summary, null, labels.getOrNull(current).orEmpty(), YHostedTone.NEUTRAL, true, click)
        parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        return row
    }

    // ---------------------------------------------------------------------
    // Lists and state
    // ---------------------------------------------------------------------

    fun richList(): YHostedList = YHostedList(this)
    fun hostedList(): YHostedList = richList()

    /** Legacy plain-text ListView; prefer [richList] for new pages. */
    fun list(): ListView = ListView(theme.context).apply {
        setBackgroundColor(theme.surface)
        divider = android.graphics.drawable.ColorDrawable(theme.separatorColor)
        dividerHeight = dp(1)
    }

    fun setRows(list: ListView, rows: List<String>) {
        list.adapter = object : android.widget.ArrayAdapter<String>(theme.context, android.R.layout.simple_list_item_1, rows) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                (convertView as? TextView ?: theme.label("")).apply {
                    text = getItem(position)
                    setTextColor(theme.text)
                    minHeight = dp(theme.metrics.touchTarget)
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                }
        }
    }

    fun stateHost(): YHostedStateHost = YHostedStateHost(this)

    fun loadingView(text: String = ""): LinearLayout = theme.column().apply {
        gravity = Gravity.CENTER
        setPadding(dp(16), dp(28), dp(16), dp(28))
        addView(ProgressBar(theme.context, null, android.R.attr.progressBarStyle).apply {
            isIndeterminate = true
            indeterminateTintList = ColorStateList.valueOf(theme.accent)
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        if (text.isNotBlank()) addView(theme.label(text, theme.metrics.bodyText, theme.secondary).apply {
            setPadding(0, dp(10), 0, 0); gravity = Gravity.CENTER
        })
    }

    @JvmOverloads
    fun emptyView(title: String, summary: String = "", actionLabel: String? = null, action: Runnable? = null): LinearLayout =
        messageView("info", title, summary, actionLabel, action, YHostedTone.NEUTRAL)

    @JvmOverloads
    fun errorView(title: String, summary: String = "", retryLabel: String = hostedString(R.string.yc_hosted_retry), retry: Runnable? = null): LinearLayout =
        messageView("warning", title, summary, retryLabel, retry, YHostedTone.DANGER)

    private fun messageView(icon: String, title: String, summary: String, actionLabel: String?, action: Runnable?, tone: YHostedTone): LinearLayout =
        theme.column().apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(28), dp(16), dp(28))
            addView(components.symbol(icon, toneColor(tone)), LinearLayout.LayoutParams(dp(32), dp(32)))
            addView(theme.label(title, theme.metrics.rowText, theme.text, true).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0)
            })
            if (summary.isNotBlank()) addView(theme.label(summary, theme.metrics.bodyText, theme.secondary).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0)
            })
            if (actionLabel != null && action != null) addView(theme.button(actionLabel, true) { action.run() },
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(14) })
        }

    @JvmOverloads
    fun banner(parent: LinearLayout, text: String, tone: YHostedTone = YHostedTone.NEUTRAL, actionLabel: String? = null, action: Runnable? = null): YHostedBanner {
        val banner = YHostedBanner(this, text, tone, actionLabel, action)
        parent.addView(banner, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        return banner
    }

    // ---------------------------------------------------------------------
    // Data views
    // ---------------------------------------------------------------------

    fun metricTile(parent: LinearLayout, metric: YHostedMetric): LinearLayout {
        val tile = theme.column().apply {
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = theme.shape(theme.muted, theme.controlRadius).apply { setStroke(dp(1), theme.outline) }
            addView(theme.label(metric.label, 12, theme.secondary))
            addView(theme.label(metric.value, 20, toneColor(metric.tone), true).apply { setPadding(0, dp(4), 0, 0) })
            if (metric.caption.isNotBlank()) addView(theme.label(metric.caption, 12, theme.secondary).apply { setPadding(0, dp(3), 0, 0) })
        }
        parent.addView(tile, LinearLayout.LayoutParams(-1, -2))
        return tile
    }

    @JvmOverloads
    fun metricGrid(parent: LinearLayout, metrics: List<YHostedMetric>, columns: Int = 2) {
        val cols = if (theme.metricsStacked) 1 else columns.coerceIn(1, 4)
        metrics.chunked(cols).forEach { chunk ->
            val row = theme.row().apply { gravity = Gravity.TOP }
            chunk.forEachIndexed { index, metric ->
                val cell = theme.column().apply {
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                }
                val tile = theme.column().apply {
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = theme.shape(theme.muted, theme.controlRadius).apply { setStroke(dp(1), theme.outline) }
                    addView(theme.label(metric.label, 12, theme.secondary))
                    addView(theme.label(metric.value, 20, toneColor(metric.tone), true).apply { setPadding(0, dp(4), 0, 0) })
                    if (metric.caption.isNotBlank()) addView(theme.label(metric.caption, 12, theme.secondary).apply { setPadding(0, dp(3), 0, 0) })
                }
                cell.addView(tile, LinearLayout.LayoutParams(-1, -2))
                row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
            }
            repeat(cols - chunk.size) { row.addView(View(theme.context), LinearLayout.LayoutParams(0, 0, 1f)) }
            parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
    }

    @JvmOverloads
    fun sparkline(values: List<Float>, maxValue: Float? = null): YHostedSparkline =
        YHostedSparkline(this, maxValue).apply { setValues(values) }

    @JvmOverloads
    fun logView(text: String = "", maxHeightDp: Int = 240): YHostedLogView = YHostedLogView(this, text, maxHeightDp)

    @JvmOverloads
    fun progressRow(parent: LinearLayout, title: String, value: Int, max: Int = 100, showPercent: Boolean = true): YHostedProgressRow {
        val row = YHostedProgressRow(this, title, max, value, showPercent)
        parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        return row
    }

    // ---------------------------------------------------------------------
    // Dialogs and feedback
    // ---------------------------------------------------------------------

    fun dialog(title: String, message: String): AlertDialog.Builder =
        AlertDialog.Builder(theme.dialogContext()).setTitle(title).setMessage(message)
            .setNegativeButton(android.R.string.cancel, null)

    fun confirm(title: String, message: String, onConfirm: Runnable): AlertDialog =
        confirm(title, message, hostedString(R.string.yc_hosted_confirm), hostedString(R.string.yc_hosted_cancel), false, onConfirm)

    fun confirm(title: String, message: String, confirmLabel: String, cancelLabel: String, danger: Boolean, onConfirm: Runnable): AlertDialog {
        val dialog = AlertDialog.Builder(theme.dialogContext()).setTitle(title).setMessage(message)
            .setNegativeButton(cancelLabel, null)
            .setPositiveButton(confirmLabel) { _, _ -> onConfirm.run() }
            .showStyled(theme)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(if (danger) theme.danger else theme.accent)
        return dialog
    }

    fun prompt(title: String, initial: String, hint: String, onSave: Consumer<String>): AlertDialog =
        promptValidated(title, initial, hint, false, null, hostedString(R.string.yc_hosted_save), hostedString(R.string.yc_hosted_cancel), onSave)

    fun promptValidated(
        title: String,
        initial: String,
        hint: String,
        numeric: Boolean,
        validator: Function<String, String?>?,
        saveLabel: String,
        cancelLabel: String,
        onSave: Consumer<String>
    ): AlertDialog {
        val field = CommonSettingsEditors.input(theme, initial, hint, numeric)
        val body = UiDialogs.content(theme)
        body.addView(field, LinearLayout.LayoutParams(-1, -2))
        val dialog = AlertDialog.Builder(theme.dialogContext()).setTitle(title).setView(body)
            .setNegativeButton(cancelLabel, null)
            .setPositiveButton(saveLabel, null)
            .create()
        dialog.show()
        UiDialogs.style(dialog, theme)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val value = field.text.toString().trim()
            val error = validator?.apply(value)
            if (error != null) {
                field.error = error
                return@setOnClickListener
            }
            dialog.dismiss()
            onSave.accept(value)
        }
        return dialog
    }

    fun choose(title: String, labels: List<String>, onSelect: IntConsumer): AlertDialog =
        choose(title, labels, -1, onSelect)

    fun choose(title: String, labels: List<String>, selected: Int, onSelect: IntConsumer): AlertDialog {
        require(labels.isNotEmpty()) { "labels must not be empty" }
        val checked = selected.takeIf { it in labels.indices } ?: -1
        val dialog = AlertDialog.Builder(theme.dialogContext()).setTitle(title)
            .setSingleChoiceItems(labels.toTypedArray(), checked) { dialog, index ->
                if (index in labels.indices) {
                    dialog.dismiss()
                    onSelect.accept(index)
                }
            }
            .setNegativeButton(hostedString(R.string.yc_hosted_cancel), null)
            .showStyled(theme)
        return dialog
    }

    fun multiChoose(title: String, labels: List<String>, selected: Set<Int>, onDone: Consumer<Set<Int>>): AlertDialog =
        multiChoose(title, labels, selected, hostedString(R.string.yc_hosted_confirm), onDone)

    fun multiChoose(title: String, labels: List<String>, selected: Set<Int>, confirmLabel: String, onDone: Consumer<Set<Int>>): AlertDialog {
        val draft = selected.filter { it in labels.indices }.toMutableSet()
        val body = UiDialogs.content(theme)
        labels.forEachIndexed { index, label ->
            val check = theme.checkBox().apply {
                text = label
                setTextColor(theme.text)
                isChecked = index in draft
                setOnCheckedChangeListener { _, checked -> if (checked) draft.add(index) else draft.remove(index) }
            }
            body.addView(check, LinearLayout.LayoutParams(-1, -2))
        }
        return AlertDialog.Builder(theme.dialogContext()).setTitle(title)
            .setView(UiDialogs.scrollable(theme, body))
            .setNegativeButton(hostedString(R.string.yc_hosted_cancel), null)
            .setPositiveButton(confirmLabel) { _, _ -> onDone.accept(draft.toSet()) }
            .showStyled(theme)
    }

    fun searchChoose(title: String, labels: List<String>, onSelect: IntConsumer): AlertDialog =
        searchChoose(title, labels, hostedString(R.string.yc_hosted_search), onSelect)

    fun searchChoose(title: String, labels: List<String>, hint: String, onSelect: IntConsumer): AlertDialog {
        val body = theme.column().apply { setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val input = search(hint)
        body.addView(input, LinearLayout.LayoutParams(-1, -2))
        val list = list()
        body.addView(list, LinearLayout.LayoutParams(-1, dp(320)))
        val filtered = ArrayList<Int>()
        fun render() {
            val query = input.text.toString().trim()
            filtered.clear()
            val rows = ArrayList<String>()
            labels.forEachIndexed { index, label ->
                if (query.isEmpty() || label.contains(query, ignoreCase = true)) {
                    filtered.add(index); rows.add(label)
                }
            }
            setRows(list, rows)
        }
        render()
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        val dialog = AlertDialog.Builder(theme.dialogContext()).setTitle(title)
            .setView(body).setNegativeButton(hostedString(R.string.yc_hosted_cancel), null).create()
        list.setOnItemClickListener { _, _, position, _ ->
            if (position in filtered.indices) {
                val index = filtered[position]
                dialog.dismiss()
                onSelect.accept(index)
            }
        }
        dialog.show()
        UiDialogs.style(dialog, theme)
        return dialog
    }

    fun toast(text: String) {
        Toast.makeText(theme.context, text, Toast.LENGTH_SHORT).show()
    }

    fun form(title: String): YHostedFormDialog = YHostedFormDialog(this, title)

    // ---------------------------------------------------------------------
    // Hosted UI 2.0: navigation, sheets, rich content, pickers and templates
    // ---------------------------------------------------------------------

    @JvmOverloads
    fun tabStrip(items: List<YHostedNavItem>, selectedId: String? = null, onSelect: Consumer<YHostedNavItem>? = null): YHostedTabStrip =
        YHostedTabStrip(this, items, selectedId, onSelect)

    @JvmOverloads
    fun navigationShell(items: List<YHostedNavItem>, selectedId: String? = null, onSelect: Consumer<YHostedNavItem>? = null): YHostedNavigationShell =
        YHostedNavigationShell(this, items, selectedId, onSelect)

    @JvmOverloads
    fun splitLayout(list: View? = null, detail: View? = null, breakpointDp: Int = 720): YHostedSplitLayout =
        YHostedSplitLayout(this, list, detail, breakpointDp)

    fun pageStack(): YHostedPageStack = YHostedPageStack(this)

    @JvmOverloads
    fun drawer(widthDp: Int = 300): YHostedDrawer = YHostedDrawer(this, widthDp)

    @JvmOverloads
    fun sheet(title: String, content: View? = null, actions: List<YHostedAction> = emptyList()): YHostedSheet =
        YHostedSheet(this, title, content, actions)

    @JvmOverloads
    fun actionSheet(title: String, items: List<YHostedAction>, onCancel: Runnable? = null): YHostedActionSheet =
        YHostedActionSheet(this, title, items, onCancel)

    fun anchorMenu(anchor: View, title: String, items: List<YHostedAction>): YHostedAnchorMenu =
        YHostedAnchorMenu(this, anchor, title, items)

    @JvmOverloads
    fun floatingPanel(title: String, content: View? = null, actions: List<YHostedAction> = emptyList(), fullScreen: Boolean = false): YHostedFloatingPanel =
        YHostedFloatingPanel(this, title, content, actions, fullScreen)

    @JvmOverloads
    fun resultPanel(title: String, message: String, details: String = "", actions: List<YHostedAction> = emptyList()): YHostedResultPanel =
        YHostedResultPanel(this, title, message, details, actions)

    fun draggablePanel(title: String, content: View? = null): YHostedDraggablePanel = YHostedDraggablePanel(this, title, content)

    @JvmOverloads
    fun richGrid(columns: Int = 2): YHostedRichGrid = YHostedRichGrid(this, columns)

    @JvmOverloads
    fun searchBar(
        hint: String = hostedString(R.string.yc_hosted_search),
        onQuery: Consumer<String>? = null,
        onFilter: Consumer<String>? = null,
        onSort: Consumer<String>? = null
    ): YHostedSearchBar = YHostedSearchBar(this, hint, onQuery, onFilter, onSort)

    fun selectionBar(): YHostedSelectionBar = YHostedSelectionBar(this)

    @JvmOverloads
    fun sectionedList(
        sections: List<YHostedAccordionSection> = emptyList(),
        onItemClick: java.util.function.BiConsumer<Int, Int>? = null
    ): YHostedSectionedList = YHostedSectionedList(this, sections, onItemClick)

    @JvmOverloads
    fun accordionList(
        sections: List<YHostedAccordionSection> = emptyList(),
        onItemClick: Consumer<Int>? = null,
        onSectionToggle: Consumer<String>? = null
    ): YHostedAccordionList = YHostedAccordionList(this, sections, onItemClick, onSectionToggle)

    @JvmOverloads
    fun lineChart(series: List<YHostedChartSeries> = emptyList(), labels: List<String> = emptyList(), maxValue: Float? = null): YHostedLineChart =
        YHostedLineChart(this, maxValue).apply { setSeries(series); setLabels(labels) }

    @JvmOverloads
    fun barChart(values: List<Float> = emptyList(), labels: List<String> = emptyList(), maxValue: Float? = null): YHostedBarChart =
        YHostedBarChart(this, maxValue).apply { setValues(values); setLabels(labels) }

    @JvmOverloads
    fun gauge(value: Float, max: Float = 100f, label: String = "", unit: String = ""): YHostedGaugeView =
        YHostedGaugeView(this, max).apply { setValue(value, label, unit) }

    @JvmOverloads
    fun logcatView(maxEntries: Int = 1000): YHostedLogcatView = YHostedLogcatView(this, maxEntries)

    @JvmOverloads
    fun jsonTree(json: String = ""): YHostedJsonTreeView = YHostedJsonTreeView(this, json)

    @JvmOverloads
    fun evidenceView(items: List<YHostedEvidenceItem> = emptyList()): YHostedEvidenceView = YHostedEvidenceView(this, items)

    @JvmOverloads
    fun diffView(items: List<YHostedDiffItem> = emptyList()): YHostedDiffView = YHostedDiffView(this, items)

    @JvmOverloads
    fun imageView(url: String = "", aspectWidth: Float = 0f, aspectHeight: Float = 0f): YHostedImageView =
        YHostedImageView(theme.context, aspectWidth, aspectHeight).apply { if (url.isNotBlank()) setImageUrl(url) }

    @JvmOverloads
    fun previewImage(title: String, bitmap: android.graphics.Bitmap? = null, url: String? = null): YHostedImagePreview =
        YHostedImagePreview(this, title, bitmap, url)

    @JvmOverloads
    fun cropView(bitmap: android.graphics.Bitmap? = null): YHostedCropView = YHostedCropView(theme.context).apply { setBitmap(bitmap) }

    @JvmOverloads
    fun permissionCenter(groups: List<YHostedPermissionGroup> = emptyList(), onRefresh: Runnable? = null): YHostedPermissionCenter =
        YHostedPermissionCenter(this, groups, onRefresh)

    @JvmOverloads
    fun fileExplorer(listener: YHostedFileExplorerListener? = null): YHostedFileExplorer = YHostedFileExplorer(this, listener)

    @JvmOverloads
    fun downloadCenter(listener: YHostedDownloadCenterListener? = null): YHostedDownloadCenter = YHostedDownloadCenter(this, listener)

    @JvmOverloads
    fun diagnosticCenter(onExport: Runnable? = null): YHostedDiagnosticCenter = YHostedDiagnosticCenter(this, onExport)

    @JvmOverloads
    fun backupWizard(listener: YHostedBackupWizardListener? = null): YHostedBackupWizard = YHostedBackupWizard(this, listener)

    @JvmOverloads
    fun updateCenter(listener: YHostedUpdateCenterListener? = null): YHostedUpdateCenter = YHostedUpdateCenter(this, listener)

    @JvmOverloads
    fun credentialsEditor(listener: YHostedCredentialsListener? = null): YHostedCredentialsEditor = YHostedCredentialsEditor(this, listener)

    @JvmOverloads
    fun datePicker(initialMillis: Long = 0L, onPicked: Consumer<Long>): YHostedDatePickerDialog =
        YHostedDatePickerDialog(this, initialMillis, onPicked)

    @JvmOverloads
    fun timePicker(initialMinutes: Int = -1, onPicked: java.util.function.BiConsumer<Int, Int>): YHostedTimePickerDialog =
        YHostedTimePickerDialog(this, initialMinutes, onPicked)

    fun dateRangePicker(initialStart: Long, initialEnd: Long, onPicked: java.util.function.BiConsumer<Long, Long>): YHostedDateRangePicker =
        YHostedDateRangePicker(this, initialStart, initialEnd, onPicked)

    @JvmOverloads
    fun colorPicker(initialColor: Int = android.graphics.Color.BLACK, onPicked: Consumer<Int>): YHostedColorPickerDialog =
        YHostedColorPickerDialog(this, initialColor, onPicked)

    fun captureKey(onCaptured: java.util.function.BiConsumer<Int, String>, onCancel: Runnable? = null): YHostedKeyCaptureDialog =
        YHostedKeyCaptureDialog(this, onCaptured, onCancel)

    @JvmOverloads
    fun multiPicker(
        title: String,
        options: List<YHostedPickerOption>,
        selected: Set<String> = emptySet(),
        single: Boolean = false,
        onApply: Consumer<Set<String>>
    ): YHostedMultiPickerDialog = YHostedMultiPickerDialog(this, title, options, selected, single, onApply)

    @JvmOverloads
    fun appPicker(
        title: String,
        protectedPackages: Set<String> = emptySet(),
        selectedPackages: Set<String> = emptySet(),
        includeSystem: Boolean = false,
        onApply: Consumer<List<YHostedAppEntry>>
    ): YHostedAppPickerDialog = YHostedAppPickerDialog(this, title, protectedPackages, selectedPackages, includeSystem, onApply)

    @JvmOverloads
    fun componentPicker(
        title: String,
        packageName: String,
        protectedComponents: Set<String> = emptySet(),
        selected: Set<String> = emptySet(),
        onApply: Consumer<Set<String>>
    ): YHostedMultiPickerDialog {
        val options = ArrayList<YHostedPickerOption>()
        try {
            val pm = theme.context.packageManager
            val info = pm.getPackageInfo(packageName, android.content.pm.PackageManager.GET_ACTIVITIES)
            info.activities?.forEach { activity ->
                val name = activity.name
                val label = activity.nonLocalizedLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: try { activity.loadLabel(pm).toString() } catch (_: RuntimeException) { name }
                options.add(YHostedPickerOption(name, label, packageName, group = packageName, locked = name in protectedComponents))
            }
        } catch (_: RuntimeException) {}
        return YHostedMultiPickerDialog(this, title, options, selected, false, onApply)
    }

    @JvmOverloads
    fun schemaForm(
        schema: YHostedFormSchema,
        initial: Map<String, String> = emptyMap(),
        onSave: Consumer<Map<String, String>>,
        onTest: Consumer<Map<String, String>>? = null
    ): YHostedSchemaFormDialog = YHostedSchemaFormDialog(this, schema, initial, onSave, onTest)

    @JvmOverloads
    fun codeEditor(title: String, initial: String = "", onSave: Consumer<String>, readOnly: Boolean = false): YHostedCodeEditorDialog =
        YHostedCodeEditorDialog(this, title, initial, onSave, readOnly)
}
