package com.yagay.xhongguo.ui

import android.graphics.Color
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
 * The full-window root paints theme.page under both transparent bars. Inset
 * padding belongs only to that root; the three-button platform scrim is disabled.
 * Apply icon contrast only to an attached decor (API 37 PhoneWindow safety).
 */
object CommonSystemBars {
    @JvmStatic fun bind(window:Window,root:View,page:Int,dark:Boolean){
        root.setBackgroundColor(page)
        // No controller access at setup time. The root may not yet be attached.
        WindowCompat.setDecorFitsSystemWindows(window,false)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        backdrop(window,page)
        ViewCompat.setOnApplyWindowInsetsListener(root){view,insets->
            val bars=insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime=insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left,bars.top,bars.right,maxOf(bars.bottom,ime.bottom))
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
        root.addOnAttachStateChangeListener(listener)
        if(root.isAttachedToWindow)listener.onViewAttachedToWindow(root)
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
            val controller=WindowCompat.getInsetsController(window,decor)
            controller.isAppearanceLightStatusBars=!dark
            controller.isAppearanceLightNavigationBars=!dark
        }
    }
}
