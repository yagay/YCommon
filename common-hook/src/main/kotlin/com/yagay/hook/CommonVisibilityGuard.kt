package com.yagay.hook

import android.os.Looper
import android.view.View
import android.view.ViewTreeObserver
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Pre-draw guard for explicitly identified views only. One observer per window root.
 * A callback reports whether it changed layout. No global View hook, no tree scan or polling.
 */
class CommonVisibilityGuard {
    private val targets = WeakHashMap<View, (View) -> Boolean>()
    private val roots = WeakHashMap<View, Scope>()
    private val memberships = WeakHashMap<View, WeakReference<View>>()
    private val attachment = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) { join(v) }
        override fun onViewDetachedFromWindow(v: View) { leave(v) }
    }
    private inner class Scope(root: View) : ViewTreeObserver.OnPreDrawListener {
        val root = WeakReference(root)
        val views = WeakHashMap<View, Boolean>()
        val budget = CommonFirstFrameBudget()
        var observer: ViewTreeObserver? = null
        fun arm() {
            val next = root.get()?.viewTreeObserver ?: return
            if (observer === next && next.isAlive) return
            close()
            if (next.isAlive) { observer = next; next.addOnPreDrawListener(this) }
        }
        fun close() {
            val old = observer; observer = null
            if (old?.isAlive == true) old.removeOnPreDrawListener(this)
            else root.get()?.viewTreeObserver?.let { if (it.isAlive) it.removeOnPreDrawListener(this) }
            budget.reset()
        }
        override fun onPreDraw(): Boolean {
            val window = root.get() ?: return true
            var changed = false
            for (view in views.keys.toList()) {
                val callback = targets[view] ?: continue
                if (!view.isAttachedToWindow || view.rootView !== window) { leave(view); continue }
                try { if (callback(view)) changed = true }
                catch (e: RuntimeException) { unwatch(view) }
                catch (e: LinkageError) { unwatch(view) }
            }
            if (views.isEmpty()) { close(); roots.remove(window); return true }
            val allow = budget.allowDraw(changed)
            if (!allow) { window.requestLayout(); window.postInvalidateOnAnimation() }
            return allow
        }
    }
    private fun main() = Looper.myLooper() == Looper.getMainLooper()
    fun watch(view: View, check: (View) -> Boolean) {
        if (!main()) return
        if (!targets.containsKey(view)) {
            if (targets.size >= 512) return
            view.addOnAttachStateChangeListener(attachment)
        }
        targets[view] = check
        if (view.isAttachedToWindow) join(view)
    }
    private fun join(view:View){
        if(!targets.containsKey(view))return
        val root=view.rootView
        val prior=memberships[view]?.get()
        if(prior!==root){leave(view);memberships[view]=WeakReference(root)}
        val scope=roots.getOrPut(root){Scope(root)}
        scope.views[view]=true;scope.arm()
    }
    private fun leave(view:View){
        val root=memberships.remove(view)?.get()?:return
        val scope=roots[root]?:return
        scope.views.remove(view)
        if(scope.views.isEmpty()){scope.close();roots.remove(root)}
    }
    fun unwatch(view:View){
        if(!main())return
        if(targets.remove(view)!=null)view.removeOnAttachStateChangeListener(attachment)
        leave(view)
    }
}
