package com.yagay.common.hosted

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.yagay.xhongguo.ui.CommonUiComponents
import com.yagay.xhongguo.ui.UiTheme
import java.util.function.Consumer
import java.util.function.IntConsumer

/** Shared row helpers: rows own geometry and state binding, callers own persistence. */
internal class YHostedRowFactory(private val ui: YHostedUi) {
    val theme: UiTheme get() = ui.theme
    val components: CommonUiComponents get() = ui.components
}

/** Setting row with a title, summary and Switch. */
class YHostedSwitchRow internal constructor(
    ui: YHostedUi,
    title: String,
    checked: Boolean,
    summary: String,
    private val onChange: Consumer<Boolean>?
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val components = CommonUiComponents(t)
    private lateinit var titleView: TextView
    private lateinit var summaryView: TextView
    val toggle: Switch = t.toggle()
    private var suppress = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = t.dp(t.metrics.rowHeight)
        setPaddingRelative(t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical), t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical))
        background = t.rowBackground()
        val labels = t.column().apply {
            addView(t.label(title, t.metrics.rowText, t.text, true).also { titleView = it })
            addView(t.label(summary, t.metrics.bodyText, t.secondary).apply {
                setPadding(0, t.dp(2), 0, 0)
                visibility = if (summary.isBlank()) View.GONE else View.VISIBLE
            }.also { summaryView = it })
        }
        addView(labels, LayoutParams(0, -2, 1f))
        toggle.contentDescription = title
        toggle.isChecked = checked
        toggle.setOnCheckedChangeListener { _, value -> if (!suppress) onChange?.accept(value) }
        addView(toggle, LayoutParams(-2, -2).apply { marginStart = t.dp(8) })
        setOnClickListener { toggle.toggle() }
    }

    fun isChecked(): Boolean = toggle.isChecked
    fun setChecked(value: Boolean) {
        if (toggle.isChecked == value) return
        suppress = true
        toggle.isChecked = value
        suppress = false
    }
    fun setTitle(value: String) { titleView.text = value; toggle.contentDescription = value }
    fun setSummary(value: String) { summaryView.text = value; summaryView.visibility = if (value.isBlank()) View.GONE else View.VISIBLE }
    fun setRowEnabled(value: Boolean) {
        toggle.isEnabled = value
        alpha = if (value) 1f else 0.55f
        isEnabled = value
    }
}

/** Clickable row with optional icon, summary, value and chevron. */
open class YHostedActionRow internal constructor(
    ui: YHostedUi,
    title: String,
    summary: String,
    icon: String?,
    value: String,
    tone: YHostedTone,
    enabled: Boolean,
    onClick: Runnable?
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val components = CommonUiComponents(t)
    private lateinit var titleView: TextView
    private lateinit var summaryView: TextView
    private lateinit var valueView: TextView
    private val iconView: View?
    private val arrowView: View?
    private var clickAction: Runnable? = onClick

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = t.dp(t.metrics.rowHeight)
        setPaddingRelative(t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical), t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical))
        background = t.rowBackground()
        val tint = ui.toneColor(tone)
        if (icon != null) {
            iconView = components.symbol(icon, tint)
            addView(iconView, LayoutParams(t.dp(t.metrics.iconSize), t.dp(t.metrics.iconSize)).apply { marginEnd = t.dp(t.metrics.iconGap) })
        } else iconView = null
        val labels = t.column().apply {
            addView(t.label(title, t.metrics.rowText, if (enabled) t.text else t.secondary, true).also { titleView = it })
            addView(t.label(summary, t.metrics.bodyText, t.secondary).apply {
                setPadding(0, t.dp(2), 0, 0)
                visibility = if (summary.isBlank()) View.GONE else View.VISIBLE
            }.also { summaryView = it })
        }
        addView(labels, LayoutParams(0, -2, 1f))
        valueView = t.label(value, t.metrics.valueText, tint).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPaddingRelative(t.dp(6), 0, t.dp(2), 0)
            visibility = if (value.isBlank()) View.GONE else View.VISIBLE
        }
        addView(valueView, LayoutParams(-2, -2))
        if (onClick != null) {
            arrowView = components.arrow("chevron-right")
            addView(arrowView, LayoutParams(t.dp(20), t.dp(20)).apply { marginStart = t.dp(6) })
            isFocusable = true
            setOnClickListener { clickAction?.run() }
        } else arrowView = null
        setRowEnabled(enabled)
    }

    fun setTitle(value: String) { titleView.text = value }
    fun setSummary(value: String) { summaryView.text = value; summaryView.visibility = if (value.isBlank()) View.GONE else View.VISIBLE }
    fun setValue(value: String) { valueView.text = value; valueView.visibility = if (value.isBlank()) View.GONE else View.VISIBLE }
    fun setValueTone(tone: YHostedTone) { valueView.setTextColor(toneColor(tone)) }
    fun setRowEnabled(value: Boolean) {
        isEnabled = value
        alpha = if (value) 1f else 0.55f
        valueView.alpha = alpha
        isClickable = value && clickAction != null
    }
    fun setClickAction(action: Runnable?) {
        clickAction = action
        isClickable = isEnabled && action != null
        if (action != null && arrowView == null) {
            // Existing rows are immutable in structure; callers that need a chevron should create with onClick.
        }
    }
    private fun toneColor(tone: YHostedTone): Int = when (tone) {
        YHostedTone.NEUTRAL -> t.secondary
        YHostedTone.ACCENT, YHostedTone.INFO -> t.accent
        YHostedTone.SUCCESS -> t.success
        YHostedTone.WARNING -> t.warning
        YHostedTone.DANGER -> t.danger
    }
}

/** Non-interactive label/value row for summaries and detail cards. */
class YHostedValueRow internal constructor(
    ui: YHostedUi,
    label: String,
    value: String,
    summary: String,
    tone: YHostedTone
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private lateinit var labelView: TextView
    private lateinit var valueView: TextView
    private lateinit var summaryView: TextView

    init {
        orientation = VERTICAL
        setPaddingRelative(t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical), t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical))
        val top = t.row()
        labelView = t.label(label, t.metrics.bodyText, t.secondary)
        valueView = t.label(value, t.metrics.valueText, ui.toneColor(tone), true).apply {
            gravity = Gravity.END
            setPaddingRelative(t.dp(8), 0, 0, 0)
        }
        top.addView(labelView, LayoutParams(0, -2, 1f))
        top.addView(valueView, LayoutParams(-2, -2))
        addView(top, LayoutParams(-1, -2))
        summaryView = t.label(summary, t.metrics.bodyText, t.secondary).apply {
            setPadding(0, t.dp(2), 0, 0)
            visibility = if (summary.isBlank()) View.GONE else View.VISIBLE
        }
        addView(summaryView, LayoutParams(-1, -2))
    }

    fun setLabel(value: String) { labelView.text = value }
    fun setValue(value: String) { valueView.text = value }
    fun setSummary(value: String) { summaryView.text = value; summaryView.visibility = if (value.isBlank()) View.GONE else View.VISIBLE }
    fun setTone(tone: YHostedTone) { valueView.setTextColor(toneColor(tone)) }
    private fun toneColor(tone: YHostedTone): Int = when (tone) {
        YHostedTone.NEUTRAL -> t.text
        YHostedTone.ACCENT, YHostedTone.INFO -> t.accent
        YHostedTone.SUCCESS -> t.success
        YHostedTone.WARNING -> t.warning
        YHostedTone.DANGER -> t.danger
    }
}

/** Inline integer slider with a label/value header. */
class YHostedSliderRow internal constructor(
    ui: YHostedUi,
    title: String,
    summary: String,
    private val minimum: Int,
    private val maximum: Int,
    private val step: Int,
    value: Int,
    private val onChange: IntConsumer?
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private lateinit var titleView: TextView
    private lateinit var summaryView: TextView
    private lateinit var valueView: TextView
    private val bar: SeekBar
    private var suppress = false

    init {
        require(maximum > minimum) { "maximum must be greater than minimum" }
        require(step > 0) { "step must be positive" }
        orientation = VERTICAL
        setPaddingRelative(t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical), t.dp(t.metrics.horizontalInset), t.dp(t.metrics.rowVertical))
        val header = t.row()
        val labels = t.column().apply {
            addView(t.label(title, t.metrics.rowText, t.text, true).also { titleView = it })
            addView(t.label(summary, t.metrics.bodyText, t.secondary).apply {
                setPadding(0, t.dp(2), 0, 0)
                visibility = if (summary.isBlank()) View.GONE else View.VISIBLE
            }.also { summaryView = it })
        }
        header.addView(labels, LayoutParams(0, -2, 1f))
        valueView = t.label("", t.metrics.valueText, t.accent, true).apply { gravity = Gravity.END }
        header.addView(valueView, LayoutParams(-2, -2))
        addView(header, LayoutParams(-1, -2))
        bar = SeekBar(t.context).apply {
            max = ((maximum - minimum) / step).coerceAtLeast(1)
            progress = ((value.coerceIn(minimum, maximum) - minimum) / step).coerceIn(0, max)
            progressTintList = android.content.res.ColorStateList.valueOf(t.accent)
            thumbTintList = android.content.res.ColorStateList.valueOf(t.accent)
            contentDescription = title
        }
        addView(bar, LayoutParams(-1, -2))
        valueView.text = current().toString()
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                valueView.text = current().toString()
                if (!suppress && fromUser) onChange?.accept(current())
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun current(): Int = minimum + bar.progress * step
    fun value(): Int = current()
    fun setValue(value: Int) {
        suppress = true
        bar.progress = ((value.coerceIn(minimum, maximum) - minimum) / step).coerceIn(0, bar.max)
        valueView.text = current().toString()
        suppress = false
    }
    fun setTitle(value: String) { titleView.text = value; bar.contentDescription = value }
    fun setSummary(value: String) { summaryView.text = value; summaryView.visibility = if (value.isBlank()) View.GONE else View.VISIBLE }
}
