package com.yagay.common.hosted

import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.yagay.common.ui.R

/** Permission/capability status matrix with per-item actions and system-settings jumps. */
class YHostedPermissionCenter internal constructor(
    private val ui: YHostedUi,
    groups: List<YHostedPermissionGroup> = emptyList(),
    private var onRefresh: Runnable? = null
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val header = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val summary = t.label("", 13, t.secondary)
    private val refreshButton = t.textAction(ui.hostedString(R.string.yc_hosted_refresh), t.accent) { onRefresh?.run() }
    private val list = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private var entries: List<YHostedPermissionGroup> = groups

    init {
        orientation = VERTICAL
        setBackgroundColor(t.page)
        setPadding(t.dp(8), t.dp(8), t.dp(8), t.dp(12))
        header.addView(summary, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(refreshButton, LinearLayout.LayoutParams(-2, -2))
        addView(header, LinearLayout.LayoutParams(-1, -2))
        addView(list, LinearLayout.LayoutParams(-1, -2))
        rebuild()
    }

    fun setOnRefresh(action: Runnable?) { onRefresh = action; refreshButton.setOnClickListener { onRefresh?.run() } }
    fun setGroups(groups: List<YHostedPermissionGroup>) { entries = groups; rebuild() }
    fun groups(): List<YHostedPermissionGroup> = entries

    private fun rebuild() {
        list.removeAllViews()
        val all = entries.flatMap { it.items }
        val granted = all.count { it.granted }
        summary.text = "${ui.hostedString(R.string.yc_hosted_permissions)} · $granted/${all.size}"
        entries.forEach { group ->
            if (group.title.isNotBlank()) list.addView(t.sectionHint(group.title).apply { setPadding(t.dp(4), t.dp(10), t.dp(4), t.dp(2)) })
            val card = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
            group.items.forEachIndexed { index, item ->
                if (index > 0) card.addView(View(t.context).apply { setBackgroundColor(t.separatorColor) }, LinearLayout.LayoutParams(-1, t.dp(1)))
                card.addView(itemRow(item), LinearLayout.LayoutParams(-1, -2))
            }
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { setMargins(t.dp(2), t.dp(4), t.dp(2), t.dp(4)) })
        }
        if (all.isEmpty()) list.addView(t.label(ui.hostedString(R.string.yc_hosted_no_data), t.metrics.bodyText, t.secondary).apply { setPadding(t.dp(8), t.dp(24), t.dp(8), t.dp(24)) })
    }

    private fun itemRow(item: YHostedPermissionItem): View {
        val row = LinearLayout(t.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = t.dp(58)
            setPadding(t.dp(10), t.dp(8), t.dp(8), t.dp(8))
        }
        val dot = View(t.context).apply { background = t.shape(if (item.granted) t.success else t.warning, 50) }
        row.addView(dot, LinearLayout.LayoutParams(t.dp(10), t.dp(10)).apply { marginEnd = t.dp(10) })
        val labels = LinearLayout(t.context).apply {
            orientation = LinearLayout.VERTICAL
            val titleRow = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(t.label(item.title, 14, t.text, true))
                if (item.required) addView(t.pill("*", t.danger), LinearLayout.LayoutParams(-2, -2).apply { marginStart = t.dp(6) })
                addView(t.pill(if (item.granted) "OK" else "!", if (item.granted) t.success else t.warning), LinearLayout.LayoutParams(-2, -2).apply { marginStart = t.dp(6) })
            }
            addView(titleRow)
            if (item.description.isNotBlank()) addView(t.label(item.description, 12, t.secondary).apply { setPadding(0, t.dp(2), 0, 0) })
        }
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        val action = item.onAction
        if (action != null) {
            val label = item.actionLabel.ifBlank { if (item.granted) ui.hostedString(R.string.yc_hosted_settings) else ui.hostedString(R.string.yc_hosted_apply) }
            row.addView(t.textAction(label, if (item.granted) t.secondary else t.accent) { action.run() })
        }
        item.settings?.let { intent ->
            row.addView(t.textAction(ui.hostedString(R.string.yc_hosted_settings), t.accent) {
                try { context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: RuntimeException) {}
            })
        }
        if (action == null && item.settings == null && item.granted) row.addView(t.pill(ui.hostedString(R.string.yc_hosted_done), t.success))
        row.setOnClickListener { if (action != null) action.run() }
        return row
    }
}
