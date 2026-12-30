package com.yagay.common.hosted

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.yagay.common.ui.R
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Multi-series line chart with optional grid, labels and legend. */
class YHostedLineChart internal constructor(private val ui: YHostedUi, private val maxOverride: Float?) : View(ui.theme.context) {
    private val t = ui.theme
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.outline; strokeWidth = 1f }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.outline; strokeWidth = 1f; alpha = 110 }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.secondary; textSize = t.dp(10).toFloat() }
    private val palette = intArrayOf(t.accent, t.success, t.warning, t.danger, 0xff8b5cf6.toInt(), 0xff06b6d4.toInt())
    private var series: List<YHostedChartSeries> = emptyList()
    private var labels: List<String> = emptyList()
    private var showGrid = true
    private var showLegend = true

    init {
        minimumHeight = t.dp(180)
    }

    fun setSeries(series: List<YHostedChartSeries>) {
        this.series = series
        contentDescription = if (series.isEmpty()) ui.hostedString(R.string.yc_hosted_no_data) else ui.hostedString(R.string.yc_hosted_trend)
        invalidate()
    }
    fun series(): List<YHostedChartSeries> = series
    fun setLabels(labels: List<String>) { this.labels = labels; invalidate() }
    fun setShowGrid(enabled: Boolean) { showGrid = enabled; invalidate() }
    fun setShowLegend(enabled: Boolean) { showLegend = enabled; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val left = t.dp(34).toFloat()
        val top = t.dp(if (showLegend) 22 else 8).toFloat()
        val right = w - t.dp(8)
        val bottom = h - t.dp(20)
        if (right <= left || bottom <= top) return
        canvas.drawLine(left, bottom, right, bottom, axisPaint)
        canvas.drawLine(left, top, left, bottom, axisPaint)
        val maxValue = (maxOverride ?: series.flatMap { it.values }.maxOrNull() ?: 1f).coerceAtLeast(0.0001f)
        if (showGrid) {
            for (i in 1..4) {
                val y = bottom - (bottom - top) * i / 4f
                canvas.drawLine(left, y, right, y, gridPaint)
                canvas.drawText(formatValue(maxValue * i / 4f), 2f, y + t.dp(3), textPaint)
            }
        }
        val count = series.maxOfOrNull { it.values.size } ?: 0
        if (count < 2) {
            canvas.drawText(ui.hostedString(R.string.yc_hosted_no_data), left + t.dp(8), (top + bottom) / 2, textPaint)
            return
        }
        series.forEachIndexed { seriesIndex, item ->
            if (item.values.size < 2) return@forEachIndexed
            val color = item.color ?: palette[seriesIndex % palette.size]
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; style = Paint.Style.STROKE; strokeWidth = t.dp(2).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            val path = Path()
            item.values.forEachIndexed { index, raw ->
                val x = left + (right - left) * index / (item.values.size - 1).coerceAtLeast(1)
                val ratio = raw.coerceIn(0f, maxValue) / maxValue
                val y = bottom - ratio * (bottom - top)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, line)
            if (showLegend) {
                val lx = left + seriesIndex * t.dp(96)
                canvas.drawRect(lx, t.dp(6).toFloat(), lx + t.dp(10), t.dp(14).toFloat(), Paint().apply { this.color = color })
                canvas.drawText(item.name, lx + t.dp(14), t.dp(15).toFloat(), textPaint)
            }
        }
        if (labels.isNotEmpty()) {
            val step = (right - left) / labels.size
            labels.forEachIndexed { index, label ->
                val x = left + step * index + step / 2
                canvas.drawText(label, x, h - t.dp(4), textPaint)
            }
        }
    }

    private fun formatValue(value: Float): String =
        if (value >= 1000) String.format(Locale.US, "%.0f", value) else String.format(Locale.US, "%.1f", value)
}

/** Simple vertical bar chart with labels. */
class YHostedBarChart internal constructor(private val ui: YHostedUi, private val maxOverride: Float?) : View(ui.theme.context) {
    private val t = ui.theme
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.accent }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.outline; strokeWidth = 1f }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.secondary; textSize = t.dp(10).toFloat() }
    private var values: List<Float> = emptyList()
    private var labels: List<String> = emptyList()
    private var colors: List<Int> = emptyList()

    init { minimumHeight = t.dp(150) }

    fun setValues(values: List<Float>) { this.values = values; invalidate() }
    fun setLabels(labels: List<String>) { this.labels = labels; invalidate() }
    fun setColors(colors: List<Int>) { this.colors = colors; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val left = t.dp(8).toFloat()
        val top = t.dp(8).toFloat()
        val right = w - t.dp(8)
        val bottom = h - t.dp(20)
        canvas.drawLine(left, bottom, right, bottom, axisPaint)
        if (values.isEmpty()) {
            canvas.drawText(ui.hostedString(R.string.yc_hosted_no_data), left, (top + bottom) / 2, textPaint)
            return
        }
        val maxValue = (maxOverride ?: values.maxOrNull() ?: 1f).coerceAtLeast(0.0001f)
        val slot = (right - left) / values.size
        val barWidth = (slot * 0.62f).coerceAtLeast(2f)
        values.forEachIndexed { index, value ->
            val ratio = (value / maxValue).coerceIn(0f, 1f)
            val barHeight = ratio * (bottom - top)
            val x = left + slot * index + (slot - barWidth) / 2
            barPaint.color = colors.getOrNull(index) ?: t.accent
            canvas.drawRoundRect(RectF(x, bottom - barHeight, x + barWidth, bottom), t.dp(3).toFloat(), t.dp(3).toFloat(), barPaint)
            val label = labels.getOrNull(index)
            if (!label.isNullOrEmpty()) canvas.drawText(label, x, h - t.dp(4), textPaint)
        }
    }
}

/** Circular gauge with value, unit and caption. */
class YHostedGaugeView internal constructor(private val ui: YHostedUi, private var maximum: Float = 100f) : View(ui.theme.context) {
    private val t = ui.theme
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.muted; style = Paint.Style.STROKE; strokeWidth = t.dp(10).toFloat(); strokeCap = Paint.Cap.ROUND }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.accent; style = Paint.Style.STROKE; strokeWidth = t.dp(10).toFloat(); strokeCap = Paint.Cap.ROUND }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.text; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.secondary; textAlign = Paint.Align.CENTER }
    private var value = 0f
    private var label = ""
    private var unit = ""

    init { minimumHeight = t.dp(140) }

    fun setValue(value: Float, label: String = "", unit: String = "") {
        this.value = value.coerceAtLeast(0f)
        this.label = label
        this.unit = unit
        contentDescription = "$label $value $unit".trim()
        invalidate()
    }
    fun setMaximum(maximum: Float) { this.maximum = maximum.coerceAtLeast(0.0001f); invalidate() }
    fun value(): Float = value

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width.toFloat(), height.toFloat())
        if (size <= 0f) return
        val stroke = t.dp(10).toFloat()
        val rect = RectF(stroke, stroke, size - stroke, size - stroke)
        canvas.drawArc(rect, 135f, 270f, false, track)
        val ratio = (value / maximum).coerceIn(0f, 1f)
        canvas.drawArc(rect, 135f, 270f * ratio, false, arc)
        valuePaint.textSize = size * 0.20f
        captionPaint.textSize = size * 0.075f
        val centerY = size / 2f
        canvas.drawText(if (unit.isBlank()) format(value) else "${format(value)} $unit", size / 2f, centerY + valuePaint.textSize * 0.2f, valuePaint)
        if (label.isNotBlank()) canvas.drawText(label, size / 2f, centerY + valuePaint.textSize * 0.9f, captionPaint)
    }

    private fun format(value: Float): String = if (value % 1f == 0f) value.toInt().toString() else String.format(Locale.US, "%.1f", value)
}

/** Level-filtered, color-coded log viewer with search, pause and clear. */
class YHostedLogcatView internal constructor(private val ui: YHostedUi, initialMax: Int = 1000) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val entries = ArrayList<YHostedLogEntry>()
    private val body = TextView(t.context).apply {
        typeface = Typeface.MONOSPACE
        textSize = 11f
        setTextIsSelectable(true)
        setPadding(t.dp(10), t.dp(8), t.dp(10), t.dp(8))
        setBackgroundColor(t.muted)
        setTextColor(t.text)
    }
    private val scroll = ScrollView(t.context).apply { addView(body, LayoutParams(-1, -2)) }
    private val filterRow = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val searchInput: android.widget.EditText = ui.search(ui.hostedString(R.string.yc_hosted_search))
    private var minLevel = YHostedLogLevel.VERBOSE
    private var paused = false
    private var maxEntries = initialMax.coerceAtLeast(50)
    private var query = ""
    private var autoScroll = true

    init {
        orientation = VERTICAL
        background = t.shape(t.muted, t.controlRadius).apply { setStroke(t.dp(1), t.outline) }
        clipToOutline = true
        addView(filterRow, LayoutParams(-1, -2))
        buildFilters()
        addView(searchInput, LayoutParams(-1, t.dp(38)).apply { setPadding(t.dp(8), 0, t.dp(8), 0) })
        addView(scroll, LayoutParams(-1, t.dp(240)))
        searchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { query = s?.toString().orEmpty(); render() }
        })
        render()
    }

    private fun buildFilters() {
        filterRow.removeAllViews()
        val levels = listOf(
            ui.hostedString(R.string.yc_hosted_all) to YHostedLogLevel.VERBOSE,
            "INFO" to YHostedLogLevel.INFO,
            "WARN" to YHostedLogLevel.WARN,
            "ERROR" to YHostedLogLevel.ERROR
        )
        levels.forEach { (label, level) ->
            val active = minLevel == level
            val chip = t.label(label, 11, if (active) t.onAccent else t.secondary, active).apply {
                setPadding(t.dp(8), t.dp(4), t.dp(8), t.dp(4))
                background = t.shape(if (active) t.accent else t.surface, 50)
                setOnClickListener { minLevel = level; buildFilters(); render() }
            }
            filterRow.addView(chip, LayoutParams(-2, -2).apply { setMargins(t.dp(3), t.dp(3), t.dp(3), t.dp(3)) })
        }
        filterRow.addView(View(t.context), LayoutParams(0, 1, 1f))
        filterRow.addView(t.textAction(if (paused) ui.hostedString(R.string.yc_hosted_resume) else ui.hostedString(R.string.yc_hosted_pause), t.accent) { paused = !paused; buildFilters() })
        filterRow.addView(t.textAction(ui.hostedString(R.string.yc_hosted_delete), t.secondary) { clear() })
    }

    fun setEntries(entries: List<YHostedLogEntry>) {
        this.entries.clear()
        this.entries.addAll(entries.takeLast(maxEntries))
        render()
    }
    fun append(entry: YHostedLogEntry) {
        entries.add(entry)
        while (entries.size > maxEntries) entries.removeAt(0)
        if (!paused) render()
    }
    fun append(level: YHostedLogLevel, tag: String, message: String, timestamp: String = "") {
        append(YHostedLogEntry(timestamp, level, tag, message))
    }
    fun entries(): List<YHostedLogEntry> = entries.toList()
    fun clear() { entries.clear(); render() }
    fun setPaused(value: Boolean) { paused = value; buildFilters() }
    fun isPaused(): Boolean = paused
    fun setAutoScroll(value: Boolean) { autoScroll = value }
    fun setMaxEntries(value: Int) { maxEntries = value.coerceAtLeast(50); while (entries.size > maxEntries) entries.removeAt(0); render() }

    private fun render() {
        val visible = entries.filter { it.level.ordinal >= minLevel.ordinal && (query.isEmpty() || it.message.contains(query, true) || it.tag.contains(query, true)) }
        val lines = visible.map { "${it.timestamp} ${it.level.name.first()} ${it.tag}: ${it.message}" }
        val text = SpannableString(lines.joinToString("\n"))
        var offset = 0
        visible.forEachIndexed { index, entry ->
            val line = lines[index]
            val end = offset + line.length
            if (entry.level != YHostedLogLevel.VERBOSE && end <= text.length) {
                val color = when (entry.level) {
                    YHostedLogLevel.ERROR -> t.danger
                    YHostedLogLevel.WARN -> t.warning
                    YHostedLogLevel.INFO -> t.accent
                    else -> t.secondary
                }
                text.setSpan(ForegroundColorSpan(color), offset, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            offset = end + 1
        }
        body.text = text
        if (autoScroll) scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
}

/** Collapsible JSON tree viewer for objects, arrays and primitives. */
class YHostedJsonTreeView internal constructor(private val ui: YHostedUi, json: String = "") : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val host = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private val scroll = ScrollView(t.context).apply { addView(host, LayoutParams(-1, -2)) }
    private var root: Any? = null
    private val expanded = HashMap<String, Boolean>()

    init {
        orientation = VERTICAL
        setBackgroundColor(t.muted)
        addView(scroll, LayoutParams(-1, -2))
        if (json.isNotBlank()) setJson(json)
    }

    fun setJson(raw: String) {
        expanded.clear()
        root = try {
            val trimmed = raw.trim()
            if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
        } catch (_: Exception) { raw }
        rebuild()
    }

    fun setJsonObject(value: JSONObject?) { expanded.clear(); root = value; rebuild() }
    fun setJsonArray(value: JSONArray?) { expanded.clear(); root = value; rebuild() }

    private fun rebuild() {
        host.removeAllViews()
        renderNode("", root, 0, "root")
        if (host.childCount == 0) host.addView(t.label(ui.hostedString(R.string.yc_hosted_no_data), t.metrics.bodyText, t.secondary).apply { setPadding(t.dp(10), t.dp(10), t.dp(10), t.dp(10)) })
    }

    private fun renderNode(key: String, value: Any?, depth: Int, path: String) {
        val container = value is JSONObject || value is JSONArray
        val isOpen = expanded[path] ?: true
        val label = when (value) {
            is JSONObject, is JSONArray -> {
                val size = if (value is JSONObject) value.length() else (value as JSONArray).length()
                val prefix = if (isOpen) "▾ " else "▸ "
                "$prefix$key ${if (value is JSONObject) "{" else "["}$size${if (value is JSONObject) "}" else "]"}"
            }
            else -> if (key.isEmpty()) JSONObject.quote(value?.toString() ?: "null") else "$key: ${JSONObject.quote(value?.toString() ?: "null")}"
        }
        val row = LinearLayout(t.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(t.dp(8 + depth * 14), t.dp(4), t.dp(8), t.dp(4))
        }
        val header = t.label(label, 12, if (container) t.accent else t.text).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            if (container) setOnClickListener { expanded[path] = !isOpen; rebuild() }
        }
        row.addView(header, LayoutParams(-1, -2))
        host.addView(row, LayoutParams(-1, -2))
        if (container && isOpen) {
            if (value is JSONObject) {
                val names = value.keys()
                while (names.hasNext()) {
                    val name = names.next()
                    renderNode(name, value.opt(name), depth + 1, "$path/$name")
                }
            } else if (value is JSONArray) {
                for (i in 0 until value.length()) renderNode("[$i]", value.opt(i), depth + 1, "$path/$i")
            }
        }
    }
}

/** Grouped evidence cards with tone markers and detail text. */
class YHostedEvidenceView internal constructor(private val ui: YHostedUi, items: List<YHostedEvidenceItem> = emptyList()) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private var entries: List<YHostedEvidenceItem> = items
    private val host = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }

    init {
        orientation = VERTICAL
        addView(host, LayoutParams(-1, -2))
        rebuild()
    }

    fun setItems(items: List<YHostedEvidenceItem>) { entries = items; rebuild() }

    private fun rebuild() {
        host.removeAllViews()
        entries.groupBy { it.group.ifBlank { "" } }.forEach { (group, list) ->
            if (group.isNotBlank()) host.addView(t.sectionHint(group).apply { setPadding(t.dp(4), t.dp(8), t.dp(4), t.dp(2)) })
            list.forEach { item ->
                val card = LinearLayout(t.context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(t.dp(10), t.dp(8), t.dp(10), t.dp(8))
                    background = t.card()
                    addView(View(t.context).apply { setBackgroundColor(ui.toneColor(item.tone)) }, LayoutParams(-1, t.dp(3)))
                    addView(t.label(item.title, 13, t.text, true))
                    if (item.detail.isNotBlank()) addView(t.label(item.detail, 12, t.secondary).apply { setPadding(0, t.dp(3), 0, 0) })
                    setOnClickListener { }
                }
                host.addView(card, LayoutParams(-1, -2).apply { setMargins(t.dp(4), t.dp(3), t.dp(4), t.dp(3)) })
            }
        }
    }
}

/** Before/after diff list. */
class YHostedDiffView internal constructor(private val ui: YHostedUi, items: List<YHostedDiffItem> = emptyList()) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private var entries: List<YHostedDiffItem> = items
    private val host = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }

    init {
        orientation = VERTICAL
        addView(host, LayoutParams(-1, -2))
        rebuild()
    }

    fun setItems(items: List<YHostedDiffItem>) { entries = items; rebuild() }

    private fun rebuild() {
        host.removeAllViews()
        entries.forEach { item ->
            val card = LinearLayout(t.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(t.dp(10), t.dp(8), t.dp(10), t.dp(8))
                background = t.card()
                addView(t.label(item.title, 13, t.text, true))
                if (item.changed) {
                    addView(t.label("- ${item.before}", 12, t.danger).apply { setPadding(0, t.dp(4), 0, 0) })
                    addView(t.label("+ ${item.after}", 12, t.success).apply { setPadding(0, t.dp(2), 0, 0) })
                } else {
                    addView(t.label(item.before.ifBlank { item.after }, 12, t.secondary).apply { setPadding(0, t.dp(4), 0, 0) })
                }
            }
            host.addView(card, LayoutParams(-1, -2).apply { setMargins(t.dp(4), t.dp(3), t.dp(4), t.dp(3)) })
        }
    }
}
