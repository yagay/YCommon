package com.yagay.common.hosted

import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.yagay.common.ui.R
import java.util.Locale
import java.util.function.Consumer

interface YHostedFileExplorerListener {
    fun onNavigate(entry: YHostedFileEntry) {}
    fun onOpen(entry: YHostedFileEntry) {}
    fun onRefresh() {}
    fun onCreateFolder() {}
    fun onRename(entry: YHostedFileEntry) {}
    fun onDelete(entry: YHostedFileEntry) {}
    fun onDownload(entry: YHostedFileEntry) {}
    fun onUpload() {}
    fun onSearch(query: String) {}
    fun onSelectionChanged(selected: Set<String>) {}
}

/** File browser template: breadcrumbs, search, multi-select, row actions and batch bar. */
class YHostedFileExplorer internal constructor(
    private val ui: YHostedUi,
    private var listener: YHostedFileExplorerListener? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val titleView = t.label("", 17, t.text, true)
    private val breadcrumbRow = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val search = ui.search(ui.hostedString(R.string.yc_hosted_search))
    private val list = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private val selectionBar = YHostedSelectionBar(ui)
    private var entries: List<YHostedFileEntry> = emptyList()
    private val selected = LinkedHashSet<String>()
    private var selectionMode = false

    init {
        orientation = VERTICAL
        setBackgroundColor(t.page)
        val header = LinearLayout(t.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(t.dp(10), t.dp(6), t.dp(6), t.dp(6))
            addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_new_folder), t.accent) { listener?.onCreateFolder() })
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_upload), t.accent) { listener?.onUpload() })
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_refresh), t.secondary) { listener?.onRefresh() })
        }
        addView(header, LinearLayout.LayoutParams(-1, -2))
        breadcrumbRow.setPadding(t.dp(10), 0, t.dp(10), t.dp(4))
        addView(breadcrumbRow, LinearLayout.LayoutParams(-1, -2))
        addView(search, LinearLayout.LayoutParams(-1, t.dp(42)).apply { setPadding(t.dp(8), 0, t.dp(8), 0) })
        val scroll = ScrollView(t.context).apply { addView(list, LayoutParams(-1, -2)) }
        addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(selectionBar, LinearLayout.LayoutParams(-1, -2))
        selectionBar.setOnSelectAll { selectAll() }
        selectionBar.setOnClear { clearSelection() }
        selectionBar.setOnInvert { invertSelection() }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { listener?.onSearch(s?.toString().orEmpty()); rebuild() }
        })
        rebuild()
    }

    fun setListener(listener: YHostedFileExplorerListener?) { this.listener = listener }
    fun setTitle(value: String) { titleView.text = value }
    fun setPath(path: String) {
        breadcrumbRow.removeAllViews()
        val parts = path.split("/").filter { it.isNotEmpty() }
        parts.forEachIndexed { index, part ->
            if (index > 0) breadcrumbRow.addView(t.label("/", 12, t.secondary))
            breadcrumbRow.addView(t.label(part, 12, if (index == parts.lastIndex) t.text else t.accent, index == parts.lastIndex))
        }
        if (parts.isEmpty()) breadcrumbRow.addView(t.label("/", 12, t.text, true))
    }
    fun setEntries(entries: List<YHostedFileEntry>) {
        this.entries = entries.toList()
        val ids = this.entries.map { it.id }.toSet()
        selected.retainAll(ids)
        if (selected.isEmpty()) selectionMode = false
        rebuild()
    }
    fun entries(): List<YHostedFileEntry> = entries
    fun selectedIds(): Set<String> = LinkedHashSet(selected)
    fun setSelectionMode(enabled: Boolean) { selectionMode = enabled; if (!enabled) selected.clear(); rebuild() }

    private fun selectAll() {
        entries.forEach { selected.add(it.id) }
        selectionMode = selected.isNotEmpty()
        rebuild()
        listener?.onSelectionChanged(selectedIds())
    }
    private fun clearSelection() {
        selected.clear(); selectionMode = false; rebuild()
        listener?.onSelectionChanged(selectedIds())
    }
    private fun invertSelection() {
        val next = entries.map { it.id }.filter { it !in selected }.toSet()
        selected.clear(); selected.addAll(next); selectionMode = selected.isNotEmpty(); rebuild()
        listener?.onSelectionChanged(selectedIds())
    }

    private fun rebuild() {
        list.removeAllViews()
        val query = search.text?.toString().orEmpty().trim().lowercase(Locale.ROOT)
        val visible = if (query.isEmpty()) entries else entries.filter { it.name.lowercase(Locale.ROOT).contains(query) || it.path.lowercase(Locale.ROOT).contains(query) }
        visible.forEach { entry ->
            val row = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = t.dp(54)
                setPadding(t.dp(10), t.dp(6), t.dp(6), t.dp(6))
                background = t.rowBackground()
                addView(ui.icon(if (entry.directory) "folder" else "file", if (entry.directory) t.accent else t.secondary, 22),
                    LinearLayout.LayoutParams(t.dp(26), t.dp(26)).apply { marginEnd = t.dp(10) })
                val labels = LinearLayout(t.context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(t.label(entry.name, 14, t.text, true).apply { maxLines = 1 })
                    val meta = buildString {
                        if (entry.directory) append(ui.hostedString(R.string.yc_hosted_folder)) else append(YHostedFormat.humanBytes(entry.bytes.coerceAtLeast(0)))
                        if (entry.modified > 0) append(" · ").append(YHostedFormat.humanDate(entry.modified))
                        if (entry.mime.isNotBlank()) append(" · ").append(entry.mime)
                    }
                    addView(t.label(meta, 11, t.secondary).apply { maxLines = 1 })
                }
                addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
                if (selectionMode || entry.id in selected) {
                    val check = CheckBox(t.context).apply {
                        isChecked = entry.id in selected
                        setOnCheckedChangeListener { _, checked -> if (checked) selected.add(entry.id) else selected.remove(entry.id); listener?.onSelectionChanged(selectedIds()) }
                    }
                    addView(check, LinearLayout.LayoutParams(t.dp(36), t.dp(36)))
                }
                if (entry.directory) {
                    addView(ui.icon("chevron-right", t.secondary, 18), LinearLayout.LayoutParams(t.dp(20), t.dp(20)))
                } else {
                    addView(t.textAction(ui.hostedString(R.string.yc_hosted_download), t.accent) { listener?.onDownload(entry) })
                }
                setOnClickListener {
                    if (selectionMode) {
                        if (entry.id in selected) selected.remove(entry.id) else selected.add(entry.id)
                        if (selected.isEmpty()) selectionMode = false
                        rebuild(); listener?.onSelectionChanged(selectedIds())
                    } else if (entry.directory) listener?.onNavigate(entry) else listener?.onOpen(entry)
                }
                setOnLongClickListener {
                    selectionMode = true
                    selected.add(entry.id)
                    rebuild(); listener?.onSelectionChanged(selectedIds())
                    true
                }
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        if (visible.isEmpty()) {
            list.addView(t.label(ui.hostedString(R.string.yc_hosted_empty), t.metrics.bodyText, t.secondary).apply {
                gravity = Gravity.CENTER; setPadding(t.dp(16), t.dp(32), t.dp(16), t.dp(32))
            }, LinearLayout.LayoutParams(-1, -2))
        }
        selectionBar.update(selected.size, entries.size)
    }
}

interface YHostedDownloadCenterListener {
    fun onPause(item: YHostedDownloadItem) {}
    fun onResume(item: YHostedDownloadItem) {}
    fun onCancel(item: YHostedDownloadItem) {}
    fun onRetry(item: YHostedDownloadItem) {}
    fun onRemove(item: YHostedDownloadItem) {}
    fun onClearFinished() {}
    fun onOpen(item: YHostedDownloadItem) {}
}

/** Download/transfer center template with progress rows and per-item controls. */
class YHostedDownloadCenter internal constructor(
    private val ui: YHostedUi,
    private var listener: YHostedDownloadCenterListener? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val summary = t.label("", 13, t.secondary)
    private val list = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private var items: List<YHostedDownloadItem> = emptyList()

    init {
        orientation = VERTICAL
        setBackgroundColor(t.page)
        val header = LinearLayout(t.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(t.dp(12), t.dp(8), t.dp(8), t.dp(8))
            addView(summary, LinearLayout.LayoutParams(0, -2, 1f))
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_clear), t.secondary) { listener?.onClearFinished() })
        }
        addView(header, LinearLayout.LayoutParams(-1, -2))
        val scroll = ScrollView(t.context).apply { addView(list, LayoutParams(-1, -2)) }
        addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        rebuild()
    }

    fun setListener(listener: YHostedDownloadCenterListener?) { this.listener = listener }
    fun setItems(items: List<YHostedDownloadItem>) { this.items = items.toList(); rebuild() }
    fun items(): List<YHostedDownloadItem> = items

    fun updateItem(item: YHostedDownloadItem) {
        val index = items.indexOfFirst { it.id == item.id }
        items = if (index < 0) items + item else items.toMutableList().also { it[index] = item }
        updateSummary()
        if (index >= 0 && list.childCount == items.size) {
            list.removeViewAt(index)
            list.addView(buildRow(item), index, LinearLayout.LayoutParams(-1, -2).apply { setMargins(t.dp(6), t.dp(4), t.dp(6), t.dp(4)) })
        } else rebuild()
    }

    private fun updateSummary() {
        val active = items.count { !it.finished && !it.failed && !it.paused }
        summary.text = "${ui.hostedString(R.string.yc_hosted_download)} · ${items.size} · $active"
    }

    private fun buildRow(item: YHostedDownloadItem): LinearLayout =
            LinearLayout(t.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(t.dp(10), t.dp(8), t.dp(10), t.dp(8))
                background = t.card()
                val top = LinearLayout(t.context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(t.label(item.title, 14, t.text, true).apply { maxLines = 1 }, LinearLayout.LayoutParams(0, -2, 1f))
                    if (item.state.isNotBlank()) addView(t.pill(item.state, ui.toneColor(item.tone)), LinearLayout.LayoutParams(-2, -2))
                }
                addView(top)
                if (item.subtitle.isNotBlank()) addView(t.label(item.subtitle, 12, t.secondary).apply { setPadding(0, t.dp(2), 0, 0) })
                if (item.progress in 0..100) {
                    val bar = ProgressBar(t.context, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = 100; progress = item.progress.coerceIn(0, 100)
                        progressTintList = android.content.res.ColorStateList.valueOf(ui.toneColor(item.tone))
                        progressBackgroundTintList = android.content.res.ColorStateList.valueOf(t.muted)
                    }
                    addView(bar, LinearLayout.LayoutParams(-1, t.dp(6)).apply { topMargin = t.dp(6) })
                    addView(t.label("${item.progress}%", 11, t.secondary).apply { gravity = Gravity.END })
                }
                val actions = LinearLayout(t.context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                    if (item.failed) addView(t.textAction(ui.hostedString(R.string.yc_hosted_retry), t.accent) { listener?.onRetry(item) })
                    if (item.paused) addView(t.textAction(ui.hostedString(R.string.yc_hosted_resume), t.accent) { listener?.onResume(item) })
                    else if (!item.finished && !item.failed) addView(t.textAction(ui.hostedString(R.string.yc_hosted_pause), t.secondary) { listener?.onPause(item) })
                    if (item.finished) addView(t.textAction(ui.hostedString(R.string.yc_hosted_open), t.accent) { listener?.onOpen(item) })
                    if (!item.finished) addView(t.textAction(ui.hostedString(R.string.yc_hosted_cancel), t.secondary) { listener?.onCancel(item) })
                    addView(t.textAction(ui.hostedString(R.string.yc_hosted_delete), t.danger) { listener?.onRemove(item) })
                }
                addView(actions, LinearLayout.LayoutParams(-1, -2))
            }

    private fun rebuild() {
        updateSummary()
        list.removeAllViews()
        items.forEach { item ->
            list.addView(buildRow(item), LinearLayout.LayoutParams(-1, -2).apply { setMargins(t.dp(6), t.dp(4), t.dp(6), t.dp(4)) })
        }
        if (items.isEmpty()) list.addView(t.label(ui.hostedString(R.string.yc_hosted_empty), t.metrics.bodyText, t.secondary).apply {
            gravity = Gravity.CENTER; setPadding(t.dp(16), t.dp(32), t.dp(16), t.dp(32))
        }, LinearLayout.LayoutParams(-1, -2))
    }
}

/** Diagnostic center template combining metrics, chart, logcat, evidence and export. */
class YHostedDiagnosticCenter internal constructor(
    private val ui: YHostedUi,
    private var onExport: Runnable? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val metricHost = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private val chart: YHostedLineChart
    private val logcat = YHostedLogcatView(ui)
    private val evidenceHost = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private lateinit var exportAction: TextView

    init {
        orientation = VERTICAL
        setBackgroundColor(t.page)
        setPadding(t.dp(8), t.dp(8), t.dp(8), t.dp(12))
        chart = YHostedLineChart(ui, null).apply { layoutParams = LinearLayout.LayoutParams(-1, t.dp(180)) }
        val header = LinearLayout(t.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(t.label(ui.hostedString(R.string.yc_hosted_diagnostics), 18, t.text, true), LinearLayout.LayoutParams(0, -2, 1f))
            exportAction = t.textAction(ui.hostedString(R.string.yc_hosted_export), t.accent) { onExport?.run() }
            addView(exportAction)
        }
        addView(header, LinearLayout.LayoutParams(-1, -2))
        addView(metricHost, LinearLayout.LayoutParams(-1, -2))
        addView(t.sectionHint(ui.hostedString(R.string.yc_hosted_trend)).apply { setPadding(t.dp(4), t.dp(8), t.dp(4), t.dp(2)) })
        addView(chart, LinearLayout.LayoutParams(-1, t.dp(180)))
        addView(t.sectionHint(ui.hostedString(R.string.yc_hosted_logcat)).apply { setPadding(t.dp(4), t.dp(10), t.dp(4), t.dp(2)) })
        addView(logcat, LinearLayout.LayoutParams(-1, -2))
        addView(evidenceHost, LinearLayout.LayoutParams(-1, -2))
    }

    fun setOnExport(action: Runnable?) { onExport = action; exportAction.setOnClickListener { onExport?.run() } }
    fun setMetrics(metrics: List<YHostedMetric>) {
        metricHost.removeAllViews()
        val grid = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
        ui.metricGrid(grid, metrics)
        metricHost.addView(grid, LinearLayout.LayoutParams(-1, -2))
    }
    fun setChart(series: List<YHostedChartSeries>, labels: List<String> = emptyList()) {
        chart.setSeries(series); chart.setLabels(labels)
    }
    fun logcat(): YHostedLogcatView = logcat
    fun appendLog(entry: YHostedLogEntry) = logcat.append(entry)
    fun setEvidence(items: List<YHostedEvidenceItem>) {
        evidenceHost.removeAllViews()
        evidenceHost.addView(YHostedEvidenceView(ui, items), LinearLayout.LayoutParams(-1, -2))
    }
}

interface YHostedBackupWizardListener {
    fun onStepSelected(index: Int, step: YHostedBackupStep) {}
    fun onBack(index: Int) {}
    fun onNext(index: Int, step: YHostedBackupStep) {}
    fun onFinish() {}
}

/** Multi-step backup/restore wizard template. */
class YHostedBackupWizard internal constructor(
    private val ui: YHostedUi,
    private var listener: YHostedBackupWizardListener? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val titleView = t.label("", 18, t.text, true)
    private val summaryView = t.label("", 13, t.secondary)
    private val stepsHost = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private val actionRow = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END; setPadding(t.dp(8), t.dp(8), t.dp(8), t.dp(8)) }
    private val backButton = t.textAction(ui.hostedString(R.string.yc_hosted_back), t.secondary) { if (current > 0) select(current - 1); listener?.onBack(current) }
    private val nextButton = t.textAction(ui.hostedString(R.string.yc_hosted_continue), t.accent) {
        val step = steps.getOrNull(current)
        if (current >= steps.lastIndex) listener?.onFinish() else { listener?.onNext(current, step ?: return@textAction); select(current + 1) }
    }
    private var steps: List<YHostedBackupStep> = emptyList()
    private var current = 0

    init {
        orientation = VERTICAL
        setBackgroundColor(t.page)
        setPadding(t.dp(10), t.dp(10), t.dp(10), t.dp(10))
        addView(titleView)
        addView(summaryView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
        val scroll = ScrollView(t.context).apply { addView(stepsHost, LayoutParams(-1, -2)) }
        addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = t.dp(8) })
        actionRow.addView(backButton)
        actionRow.addView(nextButton)
        addView(actionRow, LinearLayout.LayoutParams(-1, -2))
        rebuild()
    }

    fun setListener(listener: YHostedBackupWizardListener?) { this.listener = listener }
    fun setSteps(steps: List<YHostedBackupStep>) {
        this.steps = steps.toList()
        current = current.coerceIn(0, maxOf(0, steps.lastIndex))
        rebuild()
    }
    fun steps(): List<YHostedBackupStep> = steps
    fun currentIndex(): Int = current

    fun select(index: Int) {
        if (steps.isEmpty()) return
        current = index.coerceIn(0, steps.lastIndex)
        listener?.onStepSelected(current, steps[current])
        rebuild()
    }

    private fun rebuild() {
        titleView.text = if (steps.isEmpty()) ui.hostedString(R.string.yc_hosted_backup) else steps.getOrNull(current)?.title.orEmpty()
        summaryView.text = steps.getOrNull(current)?.summary.orEmpty()
        stepsHost.removeAllViews()
        steps.forEachIndexed { index, step ->
            val active = index == current
            val row = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = t.dp(54)
                setPadding(t.dp(8), t.dp(6), t.dp(8), t.dp(6))
                background = t.card()
                addView(t.pill((index + 1).toString(), if (active) t.accent else t.secondary), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = t.dp(10) })
                val labels = LinearLayout(t.context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(t.label(step.title, 14, if (step.enabled) t.text else t.secondary, true))
                    if (step.summary.isNotBlank()) addView(t.label(step.summary, 12, t.secondary))
                }
                addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
                if (step.status.isNotBlank()) addView(t.pill(step.status, ui.toneColor(step.tone)))
                alpha = if (step.enabled) 1f else 0.5f
                setOnClickListener { if (step.enabled) select(index) }
            }
            stepsHost.addView(row, LinearLayout.LayoutParams(-1, -2).apply { setMargins(t.dp(2), t.dp(3), t.dp(2), t.dp(3)) })
        }
        backButton.isEnabled = current > 0
        backButton.alpha = if (current > 0) 1f else 0.4f
        nextButton.text = if (current >= steps.lastIndex) ui.hostedString(R.string.yc_hosted_done) else ui.hostedString(R.string.yc_hosted_continue)
    }
}

interface YHostedUpdateCenterListener {
    fun onCheck() {}
    fun onDownload(update: YHostedUpdateInfo) {}
    fun onInstall(update: YHostedUpdateInfo) {}
    fun onCancelDownload() {}
}

/** Update center template with version comparison, notes, progress and install action. */
class YHostedUpdateCenter internal constructor(
    private val ui: YHostedUi,
    private var listener: YHostedUpdateCenterListener? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val titleView = t.label("", 18, t.text, true)
    private val statusView = t.label("", 13, t.secondary)
    private val notesView = t.label("", 13, t.text).apply { setLineSpacing(t.dp(2).toFloat(), 1f) }
    private val progress = ProgressBar(t.context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100; visibility = View.GONE; progressTintList = android.content.res.ColorStateList.valueOf(t.accent)
    }
    private val checkButton = t.textAction(ui.hostedString(R.string.yc_hosted_refresh), t.accent) { listener?.onCheck() }
    private val downloadButton = t.textAction(ui.hostedString(R.string.yc_hosted_download), t.accent) { current?.let { listener?.onDownload(it) } }
    private val installButton = t.textAction(ui.hostedString(R.string.yc_hosted_apply), t.accent) { current?.let { listener?.onInstall(it) } }
    private val cancelButton = t.textAction(ui.hostedString(R.string.yc_hosted_cancel), t.secondary) { listener?.onCancelDownload() }
    private var current: YHostedUpdateInfo? = null

    init {
        orientation = VERTICAL
        setBackgroundColor(t.page)
        setPadding(t.dp(12), t.dp(12), t.dp(12), t.dp(12))
        addView(titleView)
        addView(statusView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
        addView(progress, LinearLayout.LayoutParams(-1, t.dp(8)).apply { topMargin = t.dp(8) })
        addView(t.sectionHint(ui.hostedString(R.string.yc_hosted_update)).apply { setPadding(0, t.dp(10), 0, t.dp(2)) })
        addView(notesView, LinearLayout.LayoutParams(-1, -2))
        val actions = LinearLayout(t.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, t.dp(8), 0, 0)
            addView(checkButton); addView(downloadButton); addView(installButton); addView(cancelButton)
        }
        addView(actions, LinearLayout.LayoutParams(-1, -2))
        updateButtons()
    }

    fun setListener(listener: YHostedUpdateCenterListener?) { this.listener = listener }
    fun setCurrentVersion(version: String) { titleView.text = "YCommon $version" }
    fun setUpdate(info: YHostedUpdateInfo?) {
        current = info
        if (info == null) {
            statusView.text = ui.hostedString(R.string.yc_hosted_done)
            notesView.text = ""
        } else {
            statusView.text = "${info.version} · ${info.publishedAt}".trim()
            notesView.text = info.notes
        }
        updateButtons()
    }
    fun update(): YHostedUpdateInfo? = current
    fun setProgress(percent: Int, status: String = "") {
        progress.visibility = if (percent in 0..100) View.VISIBLE else View.GONE
        progress.progress = percent.coerceIn(0, 100)
        if (status.isNotBlank()) statusView.text = status
        updateButtons()
    }
    fun setStatus(text: String) { statusView.text = text }

    private fun updateButtons() {
        val info = current
        checkButton.visibility = View.VISIBLE
        downloadButton.visibility = if (info != null && info.downloadUrl.isNotBlank()) View.VISIBLE else View.GONE
        installButton.visibility = if (info != null) View.VISIBLE else View.GONE
        cancelButton.visibility = if (progress.visibility == View.VISIBLE) View.VISIBLE else View.GONE
    }
}

interface YHostedCredentialsListener {
    fun onSave(server: String, username: String, password: String, token: String) {}
    fun onTest(server: String, username: String, password: String, token: String) {}
    fun onClear() {}
}

/** WebDAV / remote service credential editor with basic and bearer options. */
class YHostedCredentialsEditor internal constructor(
    private val ui: YHostedUi,
    private var listener: YHostedCredentialsListener? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    val server: EditText = input("https://")
    val username: EditText = input(ui.hostedString(R.string.yc_hosted_username))
    val password: EditText = input(ui.hostedString(R.string.yc_hosted_password), true)
    val token: EditText = input(ui.hostedString(R.string.yc_hosted_bearer_token), true)

    init {
        orientation = VERTICAL
        setPadding(t.dp(12), t.dp(8), t.dp(12), t.dp(12))
        setBackgroundColor(t.page)
        addView(t.label(ui.hostedString(R.string.yc_hosted_settings), 16, t.text, true))
        addView(t.label(ui.hostedString(R.string.yc_hosted_server_url), 12, t.secondary).apply { setPadding(0, t.dp(8), 0, t.dp(2)) })
        addView(server, LayoutParams(-1, t.dp(44)))
        addView(t.label(ui.hostedString(R.string.yc_hosted_username), 12, t.secondary).apply { setPadding(0, t.dp(8), 0, t.dp(2)) })
        addView(username, LayoutParams(-1, t.dp(44)))
        addView(t.label(ui.hostedString(R.string.yc_hosted_password), 12, t.secondary).apply { setPadding(0, t.dp(8), 0, t.dp(2)) })
        addView(password, LayoutParams(-1, t.dp(44)))
        addView(t.label(ui.hostedString(R.string.yc_hosted_bearer_token), 12, t.secondary).apply { setPadding(0, t.dp(8), 0, t.dp(2)) })
        addView(token, LayoutParams(-1, t.dp(44)))
        val actions = LinearLayout(t.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, t.dp(8), 0, 0)
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_clear), t.secondary) { clear() })
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_test), t.accent) { val v = values(); listener?.onTest(v[0], v[1], v[2], v[3]) })
            addView(t.textAction(ui.hostedString(R.string.yc_hosted_save), t.accent) { val v = values(); listener?.onSave(v[0], v[1], v[2], v[3]) })
        }
        addView(actions, LayoutParams(-1, -2))
    }

    fun setListener(listener: YHostedCredentialsListener?) { this.listener = listener }
    fun setValues(serverUrl: String, user: String = "", pass: String = "", bearer: String = "") {
        server.setText(serverUrl); username.setText(user); password.setText(pass); token.setText(bearer)
    }
    fun values(): List<String> = listOf(server.text?.toString().orEmpty().trim(), username.text?.toString().orEmpty(),
        password.text?.toString().orEmpty(), token.text?.toString().orEmpty())
    fun clear() {
        server.setText(""); username.setText(""); password.setText(""); token.setText("")
        listener?.onClear()
    }
    private fun input(hint: String, secret: Boolean = false): EditText = ui.search(hint).apply {
        if (secret) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
    }
}
