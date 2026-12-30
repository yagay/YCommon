package com.yagay.common.hosted

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.Consumer

/** Horizontally scrollable top tab strip. */
class YHostedTabStrip internal constructor(
    private val ui: YHostedUi,
    items: List<YHostedNavItem>,
    selectedId: String?,
    private val onSelect: Consumer<YHostedNavItem>?
) : HorizontalScrollView(ui.theme.context) {
    private val t = ui.theme
    private val row = LinearLayout(t.context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private var entries: List<YHostedNavItem> = items
    private var selected: String? = selectedId ?: items.firstOrNull()?.id

    init {
        isHorizontalScrollBarEnabled = false
        addView(row, LayoutParams(-2, -2))
        rebuild()
    }

    fun setItems(items: List<YHostedNavItem>) {
        entries = items
        if (entries.none { it.id == selected }) selected = entries.firstOrNull()?.id
        rebuild()
    }

    fun items(): List<YHostedNavItem> = entries
    fun selectedId(): String? = selected

    fun select(id: String) {
        if (entries.none { it.id == id }) return
        selected = id
        rebuild()
        onSelect?.accept(entries.first { it.id == id })
    }

    fun setBadge(id: String, badge: String) {
        entries = entries.map { if (it.id == id) it.copy(badge = badge) else it }
        rebuild()
    }

    private fun rebuild() {
        row.removeAllViews()
        entries.forEach { item ->
            val active = item.id == selected
            val tab = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = t.dp(44)
                setPadding(t.dp(12), t.dp(8), t.dp(12), t.dp(8))
                background = t.clickBackground(if (active) t.accentSoft else android.graphics.Color.TRANSPARENT, t.controlRadius)
                addView(ui.icon(item.icon, if (active) t.accent else t.secondary, 18), LayoutParams(t.dp(20), t.dp(20)).apply { marginEnd = t.dp(6) })
                addView(t.label(item.title, 14, if (active) t.accent else t.secondary, active))
                if (item.badge.isNotBlank()) addView(t.pill(item.badge, if (active) t.accent else t.secondary), LayoutParams(-2, -2).apply { marginStart = t.dp(6) })
                setOnClickListener { select(item.id) }
            }
            row.addView(tab, LayoutParams(-2, -2).apply { marginEnd = t.dp(4) })
        }
    }
}

/** Adaptive navigation shell: bottom bar on compact widths, navigation rail on wide widths. */
class YHostedNavigationShell internal constructor(
    private val ui: YHostedUi,
    items: List<YHostedNavItem>,
    selectedId: String?,
    private val onSelect: Consumer<YHostedNavItem>?
) : LinearLayout(ui.theme.context) {
    private val t = ui.theme
    private val headerHost = FrameLayout(t.context)
    private val railHost = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(t.surface) }
    private val bottomHost = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(t.surface) }
    private val body = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL }
    private val contentHost = FrameLayout(t.context)
    private var entries: List<YHostedNavItem> = items
    private var selected: String? = selectedId ?: items.firstOrNull()?.id
    private var breakpointDp: Int = 720
    private var twoPane = false
    private var expanded = false

    init {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(t.page)
        addView(headerHost, LayoutParams(-1, -2))
        body.addView(railHost, LayoutParams(t.dp(76), -1))
        body.addView(contentHost, LayoutParams(0, -1, 1f))
        addView(body, LayoutParams(-1, 0, 1f))
        addView(bottomHost, LayoutParams(-1, -2))
        rebuildBars()
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateMode() }
    }

    fun setItems(items: List<YHostedNavItem>) {
        entries = items
        if (entries.none { it.id == selected }) selected = entries.firstOrNull()?.id
        rebuildBars()
    }
    fun items(): List<YHostedNavItem> = entries
    fun selectedId(): String? = selected
    fun setHeader(view: View?) {
        headerHost.removeAllViews()
        if (view != null) headerHost.addView(view, LayoutParams(-1, -2))
    }
    fun setContent(view: View) {
        contentHost.removeAllViews()
        contentHost.addView(view, FrameLayout.LayoutParams(-1, -1))
    }
    fun content(): View? = contentHost.getChildAt(0)
    fun setBreakpointDp(value: Int) { breakpointDp = value.coerceAtLeast(320); updateMode() }
    fun isExpanded(): Boolean = expanded

    fun select(id: String) {
        if (entries.none { it.id == id }) return
        selected = id
        rebuildBars()
        onSelect?.accept(entries.first { it.id == id })
    }

    fun setBadge(id: String, badge: String) {
        entries = entries.map { if (it.id == id) it.copy(badge = badge) else it }
        rebuildBars()
    }

    private fun updateMode() {
        val widthDp = (width / t.context.resources.displayMetrics.density).toInt()
        val wide = widthDp >= breakpointDp
        if (wide == expanded) return
        expanded = wide
        railHost.visibility = if (wide) View.VISIBLE else View.GONE
        bottomHost.visibility = if (wide) View.GONE else View.VISIBLE
    }

    private fun rebuildBars() {
        railHost.removeAllViews()
        bottomHost.removeAllViews()
        entries.forEach { item ->
            val active = item.id == selected
            val tint = if (active) t.accent else t.secondary
            val railItem = LinearLayout(t.context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = t.dp(64)
                setPadding(t.dp(4), t.dp(8), t.dp(4), t.dp(8))
                background = t.clickBackground(if (active) t.accentSoft else android.graphics.Color.TRANSPARENT, t.controlRadius)
                addView(ui.icon(item.icon, tint, 22), LayoutParams(t.dp(24), t.dp(24)))
                addView(t.label(item.title, 11, tint, active).apply { gravity = Gravity.CENTER; maxLines = 1 }, LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
                if (item.badge.isNotBlank()) addView(t.pill(item.badge, tint), LayoutParams(-2, -2).apply { topMargin = t.dp(2) })
                setOnClickListener { select(item.id) }
            }
            railHost.addView(railItem, LayoutParams(-1, -2))
            val bottomItem = LinearLayout(t.context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = t.dp(56)
                setPadding(t.dp(2), t.dp(6), t.dp(2), t.dp(6))
                addView(ui.icon(item.icon, tint, 22), LayoutParams(t.dp(24), t.dp(24)))
                addView(t.label(item.title, 11, tint, active).apply { gravity = Gravity.CENTER; maxLines = 1 }, LayoutParams(-1, -2).apply { topMargin = t.dp(2) })
                if (item.badge.isNotBlank()) addView(t.pill(item.badge, tint), LayoutParams(-2, -2).apply { topMargin = t.dp(1) })
                setOnClickListener { select(item.id) }
            }
            bottomHost.addView(bottomItem, LayoutParams(0, -2, 1f))
        }
        updateMode()
    }
}

/** List/detail layout that folds to one pane on compact widths and exposes back handling. */
class YHostedSplitLayout internal constructor(
    private val ui: YHostedUi,
    list: View? = null,
    detail: View? = null,
    private var breakpointDp: Int = 720
) : FrameLayout(ui.theme.context), YHostedBackHandler {
    private val t = ui.theme
    private val host = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL }
    private var listView: View? = list
    private var detailView: View? = detail
    private var showingDetail = false
    private var twoPane = false
    private var lastWidth = 0

    init {
        setBackgroundColor(t.page)
        addView(host, LayoutParams(-1, -1))
        if (list != null) (list.parent as? ViewGroup)?.removeView(list)
        if (detail != null) (detail.parent as? ViewGroup)?.removeView(detail)
        addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
            val width = right - left
            if (width != lastWidth && width > 0) { lastWidth = width; applyMode() }
        }
        applyMode()
    }

    fun setList(view: View?) {
        (listView?.parent as? ViewGroup)?.removeView(listView)
        listView = view
        (view?.parent as? ViewGroup)?.removeView(view)
        applyMode()
    }
    fun setDetail(view: View?) {
        (detailView?.parent as? ViewGroup)?.removeView(detailView)
        detailView = view
        (view?.parent as? ViewGroup)?.removeView(view)
        applyMode()
    }
    fun showList() { showingDetail = false; applyMode() }
    fun showDetail() { showingDetail = true; applyMode() }
    fun isTwoPane(): Boolean = twoPane
    fun isShowingDetail(): Boolean = showingDetail
    fun setBreakpointDp(value: Int) { breakpointDp = value.coerceAtLeast(320); applyMode() }

    override fun onBackPressed(): Boolean {
        if (twoPane || !showingDetail) return false
        showList()
        return true
    }

    private fun applyMode() {
        val widthDp = (width / resources.displayMetrics.density).toInt()
        val wide = width > 0 && widthDp >= breakpointDp
        twoPane = wide
        host.removeAllViews()
        if (wide) {
            listView?.let {
                (it.parent as? ViewGroup)?.removeView(it)
                host.addView(it, LinearLayout.LayoutParams(t.dp(340), -1))
            }
            if (listView != null && detailView != null) {
                host.addView(View(t.context).apply { setBackgroundColor(t.outline) }, LinearLayout.LayoutParams(t.dp(1), -1))
            }
            detailView?.let {
                (it.parent as? ViewGroup)?.removeView(it)
                host.addView(it, LinearLayout.LayoutParams(0, -1, 1f))
            }
        } else {
            val visible = if (showingDetail) detailView ?: listView else listView ?: detailView
            visible?.let {
                (it.parent as? ViewGroup)?.removeView(it)
                host.addView(it, LayoutParams(-1, -1))
            }
        }
    }
}

/** Retained-view route stack with state preservation while pages are on the stack. */
class YHostedPageStack internal constructor(private val ui: YHostedUi) : FrameLayout(ui.theme.context), YHostedBackHandler {
    private data class Route(val id: String, val title: String, val view: View)
    private val stack = ArrayList<Route>()
    private var onChanged: Runnable? = null

    init { setBackgroundColor(ui.theme.page) }

    fun setOnChanged(listener: Runnable?) { onChanged = listener }
    fun depth(): Int = stack.size
    fun canGoBack(): Boolean = stack.size > 1
    fun currentId(): String? = stack.lastOrNull()?.id
    fun currentTitle(): String = stack.lastOrNull()?.title.orEmpty()
    fun currentView(): View? = stack.lastOrNull()?.view

    fun setRoot(id: String, title: String, view: View) {
        stack.forEach { removeView(it.view) }
        stack.clear()
        pushInternal(Route(id, title, view))
    }

    fun push(id: String, title: String, view: View) {
        if (stack.any { it.id == id }) {
            while (stack.size > 1 && stack.last().id != id) removeView(stack.removeAt(stack.lastIndex).view)
            return
        }
        pushInternal(Route(id, title, view))
    }

    fun replace(id: String, title: String, view: View) {
        if (stack.isNotEmpty()) removeView(stack.removeAt(stack.lastIndex).view)
        if (stack.isEmpty()) setRoot(id, title, view) else push(id, title, view)
    }

    private fun pushInternal(route: Route) {
        (route.view.parent as? ViewGroup)?.removeView(route.view)
        stack.add(route)
        addView(route.view, LayoutParams(-1, -1))
        onChanged?.run()
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        val removed = stack.removeAt(stack.lastIndex)
        removeView(removed.view)
        onChanged?.run()
        return true
    }

    fun clearToRoot(): Boolean {
        if (stack.size <= 1) return false
        while (stack.size > 1) removeView(stack.removeAt(stack.lastIndex).view)
        onChanged?.run()
        return true
    }

    override fun onBackPressed(): Boolean = pop()
}

/** Simple edge drawer with scrim and animation, usable without DrawerLayout. */
class YHostedDrawer internal constructor(private val ui: YHostedUi, private val widthDp: Int = 300) : FrameLayout(ui.theme.context) {
    private val t = ui.theme
    private val contentHost = FrameLayout(t.context)
    private val scrim = View(t.context).apply {
        setBackgroundColor(0x66000000)
        alpha = 0f
        visibility = View.GONE
        setOnClickListener { close() }
    }
    private val drawerHost = FrameLayout(t.context).apply { setBackgroundColor(t.surface) }
    private var open = false

    init {
        addView(contentHost, LayoutParams(-1, -1))
        addView(scrim, LayoutParams(-1, -1))
        addView(drawerHost, LayoutParams(t.dp(widthDp), -1).apply { gravity = Gravity.START })
        drawerHost.translationX = -t.dp(widthDp).toFloat()
        drawerHost.elevation = t.dp(8).toFloat()
    }

    fun setContent(view: View) { contentHost.removeAllViews(); contentHost.addView(view, LayoutParams(-1, -1)) }
    fun setDrawer(view: View) { drawerHost.removeAllViews(); drawerHost.addView(view, LayoutParams(-1, -1)) }
    fun isOpen(): Boolean = open

    fun open() {
        if (open) return
        open = true
        scrim.visibility = View.VISIBLE
        scrim.animate().alpha(1f).setDuration(180).start()
        drawerHost.animate().translationX(0f).setDuration(180).start()
    }

    fun close() {
        if (!open) return
        open = false
        scrim.animate().alpha(0f).setDuration(160).withEndAction { if (!open) scrim.visibility = View.GONE }.start()
        drawerHost.animate().translationX(-t.dp(widthDp).toFloat()).setDuration(160).start()
    }

    fun toggle() { if (open) close() else open() }
}
