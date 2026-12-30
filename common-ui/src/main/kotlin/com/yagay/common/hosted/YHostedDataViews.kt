package com.yagay.common.hosted

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.yagay.common.ui.R
import java.util.Locale

/** Lightweight line/area sparkline with an optional max value. */
class YHostedSparkline internal constructor(private val ui: YHostedUi, private val maxOverride: Float?) : View(ui.theme.context) {
    private val t = ui.theme
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = t.accent; style = Paint.Style.STROKE; strokeWidth = t.dp(2).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = blend(t.surface, t.accent, if (t.dark) 0.20f else 0.12f); style = Paint.Style.FILL
    }
    private val baselinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = t.outline; style = Paint.Style.STROKE; strokeWidth = 1f
    }
    private var values: List<Float> = emptyList()

    init {
        minimumHeight = t.dp(56)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setValues(values: List<Float>) {
        this.values = values.takeLast(128)
        contentDescription = if (this.values.isEmpty()) ui.hostedString(R.string.yc_hosted_no_data) else ui.hostedString(R.string.yc_hosted_trend)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val pad = t.dp(4).toFloat()
        val bottom = h - pad
        val top = pad
        canvas.drawLine(pad, bottom, w - pad, bottom, baselinePaint)
        if (values.size < 2) return
        val maxValue = (maxOverride ?: values.maxOrNull() ?: 1f).coerceAtLeast(0.0001f)
        val step = (w - pad * 2) / (values.size - 1).toFloat()
        val path = Path()
        val fill = Path()
        values.forEachIndexed { index, raw ->
            val x = pad + index * step
            val ratio = (raw.coerceIn(0f, maxValue) / maxValue)
            val y = bottom - ratio * (bottom - top)
            if (index == 0) {
                path.moveTo(x, y)
                fill.moveTo(x, bottom)
                fill.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(w - pad, bottom)
        fill.close()
        canvas.drawPath(fill, fillPaint)
        canvas.drawPath(path, linePaint)
    }

    private fun blend(a: Int, b: Int, f: Float): Int = Color.rgb(
        (Color.red(a) * (1 - f) + Color.red(b) * f).toInt(),
        (Color.green(a) * (1 - f) + Color.green(b) * f).toInt(),
        (Color.blue(a) * (1 - f) + Color.blue(b) * f).toInt()
    )
}

/** Scrollable monospace log / code / hex viewer with bounded height. */
class YHostedLogView internal constructor(private val ui: YHostedUi, text: String, maxHeightDp: Int) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val body = t.label(text, 12, t.text).apply {
        typeface = android.graphics.Typeface.MONOSPACE
        setTextIsSelectable(true)
        setLineSpacing(t.dp(2).toFloat(), 1f)
        setPadding(t.dp(12), t.dp(10), t.dp(12), t.dp(10))
    }
    private val scroll = ScrollView(t.context).apply {
        isFillViewport = false
        setBackgroundColor(t.muted)
        addView(body, LayoutParams(-1, -2))
        layoutParams = LayoutParams(-1, t.dp(maxHeightDp))
    }
    private var autoScroll = true

    init {
        orientation = VERTICAL
        background = t.shape(t.muted, t.controlRadius).apply { setStroke(t.dp(1), t.outline) }
        clipToOutline = true
        addView(scroll, LayoutParams(-1, t.dp(maxHeightDp)))
        setOnClickListener { autoScroll = !autoScroll }
    }

    fun setText(value: String) {
        body.text = value
        if (autoScroll) scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
    fun append(line: String) {
        val current = body.text?.toString().orEmpty()
        setText(if (current.isEmpty()) line else current + "\n" + line)
    }
    fun text(): String = body.text?.toString().orEmpty()
    fun clear() { body.text = "" }
    fun setMaxHeightDp(value: Int) {
        val height = t.dp(value.coerceIn(80, 640))
        scroll.layoutParams = LayoutParams(-1, height)
    }
    fun scrollToBottom() { scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } }
    fun setAutoScroll(enabled: Boolean) { autoScroll = enabled }
}

/** Progress row with title, percentage and optional caption. */
class YHostedProgressRow internal constructor(
    private val ui: YHostedUi,
    title: String,
    max: Int,
    value: Int,
    showPercent: Boolean
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val titleView: TextView
    private val valueView: TextView
    private val bar: ProgressBar
    private var maxValue = max.coerceAtLeast(1)
    private var currentValue = 0
    private var percentVisible = showPercent

    init {
        orientation = VERTICAL
        setPaddingRelative(t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical), t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical))
        val header = t.row()
        titleView = t.label(title, t.metrics.rowText, t.text, true)
        valueView = t.label("", t.metrics.valueText, t.secondary).apply { gravity = android.view.Gravity.END }
        header.addView(titleView, LayoutParams(0, -2, 1f))
        header.addView(valueView, LayoutParams(-2, -2))
        addView(header, LayoutParams(-1, -2))
        bar = ProgressBar(t.context, null, android.R.attr.progressBarStyleHorizontal).apply {
            this.max = maxValue
            progressTintList = android.content.res.ColorStateList.valueOf(t.accent)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(t.muted)
        }
        addView(bar, LayoutParams(-1, t.dp(8)).apply { topMargin = t.dp(6) })
        setProgress(value, showPercent)
    }

    fun setProgress(value: Int, showPercent: Boolean = percentVisible) {
        percentVisible = showPercent
        currentValue = value.coerceIn(0, maxValue)
        bar.progress = currentValue
        valueView.visibility = if (showPercent) VISIBLE else GONE
        if (showPercent) valueView.text = String.format(Locale.US, "%d%%", (currentValue * 100L / maxValue).toInt())
    }
    fun setTitle(value: String) { titleView.text = value }
    fun setMax(max: Int) { maxValue = max.coerceAtLeast(1); bar.max = maxValue; setProgress(currentValue) }
}
