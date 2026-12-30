package com.yagay.common.ui

import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Standalone dashboard system bars, not an immersive-mode or host-window hook.
 * The full-window root paints the page under the status bar and the same surface
 * as the visible app navigation under the system navigation bar. Inset
 * padding belongs only to that root; the three-button platform scrim is disabled.
 * Apply icon contrast only to an attached decor (API 37 PhoneWindow safety).
 */
object CommonSystemBars {
    private val bindings=java.util.WeakHashMap<View,java.lang.ref.WeakReference<View.OnAttachStateChangeListener>>()
    /** Main thread, detach ownership before rebinding or disposing. */
    @JvmStatic fun unbind(root:View){
        val listener=bindings.remove(root)?.get()?:return
        listener.onViewDetachedFromWindow(root)
        root.removeOnAttachStateChangeListener(listener)
        ViewCompat.setOnApplyWindowInsetsListener(root,null)
    }
    @JvmStatic fun bind(window:Window,root:View,page:Int,dark:Boolean){
        bind(window,root,page,dark,null,page)
    }
    @Suppress("DEPRECATION")
    @JvmStatic fun bind(window:Window,root:View,page:Int,dark:Boolean,navigation:View?,navigationColor:Int){
        unbind(root)
        val background=NavigationBackdrop(page,navigationColor,navigation)
        root.background=background
        // No controller access at setup time. The root may not yet be attached.
        WindowCompat.setDecorFitsSystemWindows(window,false)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        backdrop(window,page)
        ViewCompat.setOnApplyWindowInsetsListener(root){view,insets->
            val bars=insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime=insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left,bars.top,bars.right,maxOf(bars.bottom,ime.bottom))
            val nav=insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            background.insets(nav.bottom,nav.left,nav.right,bars.top)
            insets
        }
        val listener=object:View.OnAttachStateChangeListener {
            private var observer:ViewTreeObserver?=null
            private val focus=ViewTreeObserver.OnWindowFocusChangeListener{hasFocus->
                if(hasFocus)refresh(window,root,page,dark)
            }
            override fun onViewAttachedToWindow(view:View){
                observer=view.viewTreeObserver.also{if(it.isAlive)it.addOnWindowFocusChangeListener(focus)}
                ViewCompat.requestApplyInsets(view)
                refresh(window,view,page,dark)
                view.post{if(view.isAttachedToWindow)refresh(window,view,page,dark)}
            }
            override fun onViewDetachedFromWindow(view:View){
                observer?.let{if(it.isAlive)it.removeOnWindowFocusChangeListener(focus)}
                observer=null
            }
        }
        bindings[root]=java.lang.ref.WeakReference(listener)
        root.addOnAttachStateChangeListener(listener)
        if(root.isAttachedToWindow)listener.onViewAttachedToWindow(root)
    }
    /** Only changes painting, never padding, so route transitions do not double insets. */
    @JvmStatic fun refreshNavigationBackdrop(root:View){
        (root.background as? NavigationBackdrop)?.invalidateSelf()
    }
    private class NavigationBackdrop(private val page:Int,private val navigationColor:Int,
        private val navigation:View?):Drawable(){
        private val paint=Paint()
        private var bottom=0
        private var left=0
        private var right=0
        private var top=0
        private var opacity=255
        fun insets(bottom:Int,left:Int,right:Int,top:Int){
            if(this.bottom==bottom&&this.left==left&&this.right==right&&this.top==top)return
            this.bottom=bottom;this.left=left;this.right=right;this.top=top
            invalidateSelf()
        }
        override fun draw(canvas:Canvas){
            val b=bounds
            paint.color=page;paint.alpha=opacity
            canvas.drawRect(b,paint)
            if(navigation?.visibility!=View.VISIBLE)return
            paint.color=navigationColor;paint.alpha=opacity
            if(bottom>0)canvas.drawRect(b.left.toFloat(),(b.bottom-bottom).coerceAtLeast(b.top).toFloat(),b.right.toFloat(),b.bottom.toFloat(),paint)
            val start=(b.top+top).coerceAtMost(b.bottom).toFloat()
            if(left>0)canvas.drawRect(b.left.toFloat(),start,(b.left+left).coerceAtMost(b.right).toFloat(),b.bottom.toFloat(),paint)
            if(right>0)canvas.drawRect((b.right-right).coerceAtLeast(b.left).toFloat(),start,b.right.toFloat(),b.bottom.toFloat(),paint)
        }
        override fun setAlpha(alpha:Int){opacity=alpha.coerceIn(0,255);invalidateSelf()}
        override fun setColorFilter(filter:ColorFilter?){paint.colorFilter=filter;invalidateSelf()}
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun getOpacity():Int=if(opacity==255)PixelFormat.OPAQUE else PixelFormat.TRANSLUCENT
    }
    @Suppress("DEPRECATION")
    private fun backdrop(window:Window,page:Int){
        window.setBackgroundDrawable(ColorDrawable(page))
        // On 35+ the status bar is forced transparent for target 35+. Its actual
        // color is painted by the root, not by the deprecated statusBarColor.
        if(Build.VERSION.SDK_INT<35)window.statusBarColor=Color.TRANSPARENT
        // On recent versions this affects at most three-button navigation;
        // gesture navigation is transparent and uses the root backdrop.
        window.navigationBarColor=Color.TRANSPARENT
        if(Build.VERSION.SDK_INT>=29){
            window.isNavigationBarContrastEnforced=false
            window.isStatusBarContrastEnforced=false
        }
    }
    @JvmStatic fun refresh(window:Window,root:View,page:Int,dark:Boolean){
        if(!root.isAttachedToWindow)return
        val decor=window.peekDecorView() ?: return
        if(!decor.isAttachedToWindow||root.rootView!==decor.rootView)return
        runCatching{
            backdrop(window,page)
            refreshNavigationBackdrop(root)
            val controller=WindowCompat.getInsetsController(window,decor)
            controller.isAppearanceLightStatusBars=!dark
            controller.isAppearanceLightNavigationBars=!dark
        }
    }
}
