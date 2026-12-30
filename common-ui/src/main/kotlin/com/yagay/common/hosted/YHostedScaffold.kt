package com.yagay.common.hosted

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.yagay.common.ui.CommonUiComponents
import com.yagay.common.ui.R

/**
 * Standard hosted page frame: toolbar, optional banner, busy indicator and a weighted body.
 * Host owns window insets; the scaffold never adds system-bar padding.
 */
class YHostedScaffold internal constructor(
    private val ui: YHostedUi,
    title: String,
    subtitle: String,
    back: Runnable?,
    actions: List<YHostedAction>
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val components = CommonUiComponents(t)
    private val titleView: TextView
    private val subtitleView: TextView
    private val actionHost = t.row()
    private val bannerHost = t.column()
    private val busyView: ProgressBar
    private val bodyHost = FrameLayout(t.context)
    private var currentBanner: YHostedBanner? = null

    init {
        orientation = VERTICAL
        setBackgroundColor(t.page)
        val bar = t.row().apply {
            minimumHeight = t.dp(56)
            setPadding(t.dp(t.metrics.pagePadding), 0, t.dp(t.metrics.pagePadding), 0)
        }
        if (back != null) {
            bar.addView(components.iconButton("chevron-right", ui.hostedString(R.string.yc_hosted_back)) { back.run() }.apply { rotation = 180f },
                LayoutParams(t.dp(t.metrics.touchTarget), t.dp(t.metrics.touchTarget)).apply { marginEnd = t.dp(4) })
        }
        val titles = t.column().apply {
            addView(t.label(title, 20, t.text, true).apply { maxLines = 1 }.also { titleView = it })
            addView(t.label(subtitle, t.metrics.bodyText, t.secondary).apply {
                setPadding(0, t.dp(1), 0, 0)
                visibility = if (subtitle.isBlank()) View.GONE else View.VISIBLE
                maxLines = 2
            }.also { subtitleView = it })
        }
        bar.addView(titles, LayoutParams(0, -2, 1f))
        bar.addView(actionHost, LayoutParams(-2, -2))
        addView(bar, LayoutParams(-1, -2))
        bannerHost.setPadding(t.dp(t.metrics.pagePadding), 0, t.dp(t.metrics.pagePadding), 0)
        bannerHost.visibility = View.GONE
        addView(bannerHost, LayoutParams(-1, -2))
        busyView = ProgressBar(t.context, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(t.accent)
            visibility = View.GONE
        }
        addView(busyView, LayoutParams(-1, t.dp(3)))
        addView(bodyHost, LayoutParams(-1, 0, 1f))
        setActions(actions)
    }

    fun setTitle(value: String) { titleView.text = value }
    fun setSubtitle(value: String) {
        subtitleView.text = value
        subtitleView.visibility = if (value.isBlank()) View.GONE else View.VISIBLE
    }

    fun setActions(actions: List<YHostedAction>) {
        actionHost.removeAllViews()
        actions.forEach { action ->
            if (action.icon != null && action.label.isBlank()) {
                val button = components.iconButton(action.icon, action.label) { action.onClick.run() }
                button.alpha = if (action.enabled) 1f else 0.45f
                button.isEnabled = action.enabled
                actionHost.addView(button, LayoutParams(t.dp(t.metrics.touchTarget), t.dp(t.metrics.touchTarget)))
            } else {
                val button = t.textAction(action.label, ui.toneColor(action.tone)) { action.onClick.run() }
                button.alpha = if (action.enabled) 1f else 0.45f
                button.isEnabled = action.enabled
                actionHost.addView(button, LayoutParams(-2, -2))
            }
        }
    }

    fun setContent(view: View) {
        bodyHost.removeAllViews()
        bodyHost.addView(view, FrameLayout.LayoutParams(-1, -1))
    }

    fun content(): View? = bodyHost.getChildAt(0)

    fun setBusy(busy: Boolean) {
        busyView.visibility = if (busy) View.VISIBLE else View.GONE
    }

    fun showBanner(text: String, tone: YHostedTone = YHostedTone.NEUTRAL, actionLabel: String? = null, action: Runnable? = null): YHostedBanner {
        bannerHost.removeAllViews()
        val banner = YHostedBanner(ui, text, tone, actionLabel, action)
        bannerHost.addView(banner, LayoutParams(-1, -2).apply { topMargin = t.dp(4); bottomMargin = t.dp(4) })
        bannerHost.visibility = View.VISIBLE
        currentBanner = banner
        return banner
    }

    fun clearBanner() {
        bannerHost.removeAllViews()
        bannerHost.visibility = View.GONE
        currentBanner = null
    }

    fun banner(): YHostedBanner? = currentBanner

    /** Convenience for pages that want the standard page padding around a scrollable body. */
    fun padded(content: View): View {
        val holder = t.column().apply {
            setPadding(t.dp(t.metrics.pagePadding), t.dp(t.metrics.pagePadding), t.dp(t.metrics.pagePadding), t.dp(t.metrics.pagePadding))
            addView(content, LayoutParams(-1, -2))
        }
        return holder
    }
}
