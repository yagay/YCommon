package com.yagay.common.hosted

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.yagay.common.ui.CommonUiComponents
import com.yagay.common.ui.R

/** Toggleable content/loading/empty/error surface. */
class YHostedStateHost internal constructor(private val ui: YHostedUi) : FrameLayout(ui.theme.context) {
    private val t = ui.theme
    private var content: View? = null
    private val stateLayer = LinearLayout(t.context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(t.dp(16), t.dp(28), t.dp(16), t.dp(28))
    }

    init {
        addView(stateLayer, LayoutParams(-1, -1))
        stateLayer.visibility = View.GONE
    }

    fun setContent(view: View) {
        if (content === view) { showContent(); return }
        content?.let { removeView(it) }
        content = view
        addView(view, 0, LayoutParams(-1, -1))
        showContent()
    }

    fun showContent() {
        content?.visibility = View.VISIBLE
        stateLayer.visibility = View.GONE
    }

    private fun showState(builder: (LinearLayout) -> Unit) {
        content?.visibility = View.GONE
        stateLayer.removeAllViews()
        builder(stateLayer)
        stateLayer.visibility = View.VISIBLE
    }

    fun showLoading(text: String = "") {
        showState { body ->
            val bar = ProgressBar(t.context, null, android.R.attr.progressBarStyle).apply {
                isIndeterminate = true
                indeterminateTintList = android.content.res.ColorStateList.valueOf(t.accent)
            }
            body.addView(bar, LayoutParams(t.dp(40), t.dp(40)))
            if (text.isNotBlank()) body.addView(t.label(text, t.metrics.bodyText, t.secondary).apply {
                setPadding(0, t.dp(10), 0, 0); gravity = Gravity.CENTER
            })
        }
    }

    fun showEmpty(title: String, summary: String = "", actionLabel: String? = null, action: Runnable? = null) {
        showState { body -> fillMessage(body, "info", title, summary, actionLabel, action, YHostedTone.NEUTRAL) }
    }

    fun showError(title: String, summary: String = "", retryLabel: String = ui.hostedString(R.string.yc_hosted_retry), retry: Runnable? = null) {
        showState { body -> fillMessage(body, "warning", title, summary, retryLabel, retry, YHostedTone.DANGER) }
    }

    private fun fillMessage(body: LinearLayout, icon: String, title: String, summary: String,
                            actionLabel: String?, action: Runnable?, tone: YHostedTone) {
        val components = CommonUiComponents(t)
        val tint = ui.toneColor(tone)
        body.addView(components.symbol(icon, tint), LayoutParams(t.dp(32), t.dp(32)))
        body.addView(t.label(title, t.metrics.rowText, t.text, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, t.dp(10), 0, 0)
        })
        if (summary.isNotBlank()) body.addView(t.label(summary, t.metrics.bodyText, t.secondary).apply {
            gravity = Gravity.CENTER
            setPadding(0, t.dp(4), 0, 0)
        })
        if (actionLabel != null && action != null) {
            body.addView(t.button(actionLabel, true) { action.run() }, LayoutParams(-2, -2).apply {
                topMargin = t.dp(14)
                leftMargin = t.dp(16)
                rightMargin = t.dp(16)
            })
        }
    }

    fun isShowingContent(): Boolean = stateLayer.visibility != View.VISIBLE
}

/** Inline semantic notice/banner with optional action. */
class YHostedBanner internal constructor(
    private val ui: YHostedUi,
    text: String,
    tone: YHostedTone,
    actionLabel: String? = null,
    action: Runnable? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val textView = t.label(text, t.metrics.bodyText, t.text)
    private val actionView = t.textAction(actionLabel.orEmpty(), t.accent) { action?.run() }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(t.dp(12), t.dp(8), t.dp(12), t.dp(8))
        addView(textView, LayoutParams(0, -2, 1f))
        if (actionLabel != null && action != null) addView(actionView, LayoutParams(-2, -2))
        applyTone(tone)
    }

    private fun applyTone(tone: YHostedTone) {
        val color = ui.toneColor(tone)
        background = t.shape(blend(t.surface, color, if (t.dark) 0.18f else 0.10f), t.controlRadius).apply {
            setStroke(t.dp(1), blend(t.surface, color, 0.28f))
        }
        textView.setTextColor(if (tone == YHostedTone.DANGER) t.danger else t.text)
    }

    fun setText(value: String) { textView.text = value }
    fun setTone(tone: YHostedTone) { applyTone(tone) }
    private fun blend(a: Int, b: Int, f: Float): Int = android.graphics.Color.rgb(
        (android.graphics.Color.red(a) * (1 - f) + android.graphics.Color.red(b) * f).toInt(),
        (android.graphics.Color.green(a) * (1 - f) + android.graphics.Color.green(b) * f).toInt(),
        (android.graphics.Color.blue(a) * (1 - f) + android.graphics.Color.blue(b) * f).toInt()
    )
}
