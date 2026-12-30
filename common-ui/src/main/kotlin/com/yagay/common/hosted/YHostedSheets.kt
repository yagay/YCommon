package com.yagay.common.hosted

import android.app.Dialog
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.yagay.common.ui.R
import java.util.function.Consumer

/** Bottom sheet with a title, scrollable body and optional footer actions. */
class YHostedSheet internal constructor(
    private val ui: YHostedUi,
    title: String,
    content: View?,
    actions: List<YHostedAction> = emptyList()
) : BottomSheetDialog(ui.theme.dialogContext()) {
    private val t = ui.theme
    private val titleView: TextView
    private val bodyHost = FrameLayout(t.context)
    private val actionHost = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END or Gravity.CENTER_VERTICAL }
    private val root = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL; setPadding(t.dp(16), t.dp(12), t.dp(16), t.dp(16)) }

    init {
        titleView = t.label(title, 18, t.text, true)
        root.addView(titleView, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = t.dp(8) })
        root.addView(bodyHost, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(actionHost, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(8) })
        if (content != null) setContent(content)
        setActions(actions)
        setContentView(root)
        val sheet = findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        sheet?.setBackgroundColor(Color.TRANSPARENT)
    }

    fun setTitle(value: String) { titleView.text = value }
    fun setContent(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        bodyHost.removeAllViews()
        bodyHost.addView(view, FrameLayout.LayoutParams(-1, -1))
    }
    fun setActions(actions: List<YHostedAction>) {
        actionHost.removeAllViews()
        actions.forEach { action ->
            val button = if (action.icon != null && action.label.isBlank()) {
                ui.iconButton(action.icon, action.label) { action.onClick.run(); dismiss() }
            } else {
                t.textAction(action.label, ui.toneColor(action.tone)) { action.onClick.run(); dismiss() }
            }
            button.isEnabled = action.enabled
            button.alpha = if (action.enabled) 1f else 0.45f
            actionHost.addView(button, LinearLayout.LayoutParams(-2, -2).apply { marginStart = t.dp(4) })
        }
    }
    fun setHeightFraction(fraction: Float) {
        val height = (context.resources.displayMetrics.heightPixels * fraction.coerceIn(0.25f, 0.95f)).toInt()
        val sheet = findViewById<View>(com.google.android.material.R.id.design_bottom_sheet) ?: return
        sheet.layoutParams = (sheet.layoutParams ?: ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)).apply {
            this.height = height
        }
        val behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(sheet)
        behavior.peekHeight = height
        behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }
}

/** Bottom action sheet listing actions with optional destructive styling. */
class YHostedActionSheet internal constructor(
    private val ui: YHostedUi,
    title: String,
    items: List<YHostedAction>,
    private val onCancel: Runnable? = null
) : BottomSheetDialog(ui.theme.dialogContext()) {
    private val t = ui.theme
    private val list = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL }
    private val root = LinearLayout(t.context).apply { orientation = LinearLayout.VERTICAL; setPadding(t.dp(12), t.dp(12), t.dp(12), t.dp(16)) }

    init {
        if (title.isNotBlank()) {
            root.addView(t.label(title, 16, t.text, true).apply { setPadding(t.dp(8), t.dp(8), t.dp(8), t.dp(8)) })
        }
        root.addView(list, LinearLayout.LayoutParams(-1, -2))
        root.addView(t.textAction(ui.hostedString(R.string.yc_hosted_cancel), t.secondary) { onCancel?.run(); dismiss() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(4) })
        setItems(items)
        setContentView(root)
    }

    fun setItems(items: List<YHostedAction>) {
        list.removeAllViews()
        items.forEach { action ->
            val row = LinearLayout(t.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = t.dp(52)
                setPadding(t.dp(10), t.dp(8), t.dp(10), t.dp(8))
                background = t.rowBackground()
                if (action.icon != null) addView(ui.icon(action.icon, ui.toneColor(action.tone), 22), LinearLayout.LayoutParams(t.dp(24), t.dp(24)).apply { marginEnd = t.dp(12) })
                addView(t.label(action.label, 15, if (action.tone == YHostedTone.DANGER) t.danger else t.text, true), LinearLayout.LayoutParams(0, -2, 1f))
                isEnabled = action.enabled
                alpha = if (action.enabled) 1f else 0.45f
                setOnClickListener { if (action.enabled) { action.onClick.run(); dismiss() } }
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
    }
}

/** Popup menu anchored to a view. */
class YHostedAnchorMenu internal constructor(
    private val ui: YHostedUi,
    private val anchor: View,
    title: String,
    private val items: List<YHostedAction>
) {
    private val popup = PopupMenu(ui.theme.dialogContext(), anchor)

    init {
        if (title.isNotBlank()) popup.menu.add(title).setEnabled(false)
        items.forEachIndexed { index, action ->
            popup.menu.add(0, index, index, action.label).apply { isEnabled = action.enabled }
        }
        popup.setOnMenuItemClickListener { item ->
            val action = items.getOrNull(item.itemId)
            if (action != null && action.enabled) { action.onClick.run(); true } else false
        }
    }

    fun show() { popup.show() }
    fun dismiss() { popup.dismiss() }
}

/** Dialog panel supporting half or full-screen height. */
open class YHostedFloatingPanel internal constructor(
    private val ui: YHostedUi,
    title: String,
    content: View? = null,
    actions: List<YHostedAction> = emptyList(),
    private val fullScreen: Boolean = false
) : Dialog(ui.theme.dialogContext()) {
    private val t = ui.theme
    private val titleView: TextView = t.label(title, 18, t.text, true)
    private val bodyHost = FrameLayout(t.context)
    private val actionHost = LinearLayout(t.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END or Gravity.CENTER_VERTICAL }
    private val root = LinearLayout(t.context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(t.surface)
        setPadding(t.dp(16), t.dp(14), t.dp(16), t.dp(14))
    }

    init {
        root.addView(titleView, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = t.dp(8) })
        root.addView(bodyHost, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(actionHost, LinearLayout.LayoutParams(-1, -2).apply { topMargin = t.dp(8) })
        if (content != null) setContent(content)
        setActions(actions)
        setContentView(root)
        window?.setBackgroundDrawableResource(android.R.color.transparent)
    }

    override fun onStart() {
        super.onStart()
        val metrics = context.resources.displayMetrics
        val width = if (fullScreen) metrics.widthPixels else (metrics.widthPixels * 0.92f).toInt()
        val height = if (fullScreen) metrics.heightPixels else (metrics.heightPixels * 0.62f).toInt()
        window?.setLayout(width, height)
    }

    fun setTitle(value: String) { titleView.text = value }
    fun setContent(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        bodyHost.removeAllViews()
        bodyHost.addView(view, FrameLayout.LayoutParams(-1, -1))
    }
    fun setActions(actions: List<YHostedAction>) {
        actionHost.removeAllViews()
        actions.forEach { action ->
            val button = t.textAction(action.label, ui.toneColor(action.tone)) { action.onClick.run(); dismiss() }
            button.isEnabled = action.enabled
            actionHost.addView(button, LinearLayout.LayoutParams(-2, -2).apply { marginStart = t.dp(4) })
        }
    }
}

/** Result panel showing a title, message and optional details/actions. */
class YHostedResultPanel internal constructor(
    ui: YHostedUi,
    title: String,
    message: String,
    details: String = "",
    actions: List<YHostedAction> = emptyList()
) : YHostedFloatingPanel(ui, title, null, actions, false) {
    init {
        val column = ui.theme.column().apply {
            setPadding(ui.theme.dp(4), ui.theme.dp(4), ui.theme.dp(4), ui.theme.dp(4))
            addView(ui.theme.pageSummary(message))
            if (details.isNotBlank()) addView(ui.logView(details).apply { setMaxHeightDp(240) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.theme.dp(8) })
        }
        setContent(ui.scroll(column))
    }
}

/** Draggable in-parent floating panel (a lightweight floating window without overlay permission). */
class YHostedDraggablePanel internal constructor(
    private val ui: YHostedUi,
    private val title: String,
    content: View? = null
) : FrameLayout(ui.theme.context) {
    private val t = ui.theme
    private val bodyHost = FrameLayout(t.context)
    private val header = LinearLayout(t.context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(t.dp(12), t.dp(8), t.dp(8), t.dp(8))
        setBackgroundColor(t.accentSoft)
        addView(t.label(title, 14, t.text, true), LinearLayout.LayoutParams(0, -2, 1f))
        addView(t.textAction(ui.hostedString(R.string.yc_hosted_close), t.secondary) { dismiss() })
    }
    private var dragX = 0f
    private var dragY = 0f
    private var startX = 0f
    private var startY = 0f
    private var moved = false

    init {
        background = t.shape(t.surface, t.cardRadius).apply { setStroke(t.dp(1), t.outline) }
        elevation = t.dp(8).toFloat()
        clipToOutline = true
        addView(header, LayoutParams(-1, -2))
        addView(bodyHost, LayoutParams(-1, -2))
        if (content != null) setContent(content)
        header.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startX = event.rawX - translationX; startY = event.rawY - translationY; dragX = translationX; dragY = translationY; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (kotlin.math.abs(dx - dragX) > 4 || kotlin.math.abs(dy - dragY) > 4) moved = true
                    translationX = dx
                    translationY = dy
                    true
                }
                MotionEvent.ACTION_UP -> { moved; true }
                else -> false
            }
        }
    }

    fun setContent(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        bodyHost.removeAllViews()
        bodyHost.addView(view, LayoutParams(-1, -2))
    }

    fun attach(parent: ViewGroup, x: Int = 16, y: Int = 120) {
        (parent as? FrameLayout)?.addView(this, FrameLayout.LayoutParams(t.dp(300), -2).apply {
            leftMargin = t.dp(x); topMargin = t.dp(y)
        }) ?: parent.addView(this, ViewGroup.LayoutParams(t.dp(300), -2))
    }

    fun dismiss() {
        (parent as? ViewGroup)?.removeView(this)
    }
}
