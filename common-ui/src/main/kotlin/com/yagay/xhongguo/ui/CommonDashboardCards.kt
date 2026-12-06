package com.yagay.xhongguo.ui

import android.view.View
import android.widget.LinearLayout

/** Shared dashboard primitives; intentionally no host-specific resource lookups. */
open class CommonDashboardCards(val theme: UiTheme, private val hostContainer: LinearLayout) {
    private val t get() = theme
    private val ctx get() = t.context
    fun heading(text: String) { hostContainer.addView(t.sectionTitle(text)) }
    fun card():LinearLayout=CommonUiComponents(t).card(hostContainer)
    fun hero(): LinearLayout = t.column().apply {
        t.applyCardSurface(this)
        setPadding(t.dp(12), t.dp(12), t.dp(12), t.dp(12))
        hostContainer.addView(this, LinearLayout.LayoutParams(-1, -2))
    }
    fun clientHeader(group: LinearLayout, name: String, status: String, tint: Int) {
        val row = t.row().apply {
            setPadding(t.dp(14), t.dp(14), t.dp(14), t.dp(8))
            val icon = UiIcon(ctx, "play", t.accent).apply { background = t.shape(t.accentSoft, 12) }
            addView(icon, LinearLayout.LayoutParams(t.dp(38), t.dp(38)).apply { marginEnd = t.dp(10) })
            addView(t.label(name, 17, t.text, true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(t.pill(status, tint))
        }
        group.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
    private fun divider(group: LinearLayout) {
        CommonUiComponents(t).divider(group)
    }
    fun line(group: LinearLayout, name: String, desc: String, icon: String, danger:Boolean=false, action: (() -> Unit)? = null) {
        divider(group)
        val row=CommonUiComponents(t).actionRow(name,desc,icon,danger=danger,click=action)
        group.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
    fun buttons(left: String, leftAction: () -> Unit, right: String, rightAction: () -> Unit, primary: Boolean = true) {
        val row = t.row()
        row.addView(t.button(left, primary, leftAction), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = t.dp(5) })
        row.addView(t.button(right, false, rightAction), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = t.dp(5) })
        hostContainer.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = t.dp(10) })
    }
    fun note(value:String) { hostContainer.addView(t.pageSummary(value)) }
    fun quiet(value:String,icon:String,action:()->Unit) { hostContainer.addView(t.quietAction(value,icon,action)) }
    fun quickActions(actions:List<Triple<String,String,()->Unit>>) {
        val main=actions.firstOrNull() ?: return
        hostContainer.addView(t.button(main.first,true,main.third),LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=t.dp(t.cardGap) })
        val secondary=actions.drop(1)
        if(secondary.isNotEmpty()) {
            val group=card()
            secondary.forEach { (title,icon,action)->line(group,title,"",icon,action=action) }
        }
    }
    fun evidence(group: LinearLayout, name: String, desc: String) {
        divider(group)
        val observed = desc.startsWith("已观察")
        val row = CommonUiComponents(t).listRow(interactive=false).apply {
            addView(View(ctx).apply { background = t.shape(if (observed) t.success else t.secondary, 50) },
                LinearLayout.LayoutParams(t.dp(8), t.dp(8)).apply { marginEnd = t.dp(10) })
            val labels = CommonUiComponents(t).labels(name,desc,true)
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        }
        group.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
}
