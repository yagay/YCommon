package com.yagay.common.hosted

import android.view.View
import android.widget.FrameLayout

/** Optional contract hosts can use to route Android back presses into a hosted plugin view. */
interface YHostedBackHandler {
    /** Returns true when the handler consumed the back press. */
    fun onBackPressed(): Boolean
}

/**
 * In-view navigation stack for hosted pages. Pushed pages are wrapped in a [YHostedScaffold]
 * with a back button; the host may call [onBackPressed] from its own back dispatcher.
 */
class YHostedNavigator(private val ui: YHostedUi) : FrameLayout(ui.theme.context), YHostedBackHandler {
    private val stack = ArrayList<View>()
    private var onChanged: Runnable? = null

    init {
        setBackgroundColor(ui.theme.page)
    }

    fun setOnStackChanged(listener: Runnable?) { onChanged = listener }
    fun depth(): Int = stack.size
    fun canGoBack(): Boolean = stack.size > 1
    fun current(): View? = stack.lastOrNull()

    fun setRoot(view: View) {
        stack.forEach { removeView(it) }
        stack.clear()
        stack.add(view)
        addView(view, LayoutParams(-1, -1))
        onChanged?.run()
    }

    /** Push a complete page without adding a scaffold. */
    fun push(view: View) {
        stack.add(view)
        addView(view, LayoutParams(-1, -1))
        onChanged?.run()
    }

    /** Push content wrapped in a scaffold with title, subtitle, actions and a back button. */
    @JvmOverloads
    fun push(title: String, content: View, subtitle: String = "", actions: List<YHostedAction> = emptyList()): YHostedScaffold {
        val scaffold = ui.scaffold(title, subtitle, Runnable { pop() }, actions)
        scaffold.setContent(content)
        push(scaffold)
        return scaffold
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        val removed = stack.removeAt(stack.lastIndex)
        removeView(removed)
        onChanged?.run()
        return true
    }

    fun clearToRoot(): Boolean {
        if (stack.size <= 1) return false
        while (stack.size > 1) {
            val removed = stack.removeAt(stack.lastIndex)
            removeView(removed)
        }
        onChanged?.run()
        return true
    }

    override fun onBackPressed(): Boolean = pop()
}
