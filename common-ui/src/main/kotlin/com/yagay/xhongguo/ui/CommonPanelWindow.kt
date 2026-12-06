package com.yagay.xhongguo.ui

import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.Window
import android.view.WindowManager

/** Window policy only. Dialog and Activity ownership remain with each host. */
object CommonPanelWindow {
    @Suppress("DEPRECATION")
    @JvmStatic fun prepareOverlay(window:Window?,hostWindow:Window) {
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setFormat(PixelFormat.TRANSLUCENT)
            setWindowAnimations(0)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_BLUR_BEHIND or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            setDimAmount(0f)
            if(Build.VERSION.SDK_INT>=31)setBackgroundBlurRadius(0)
            setGravity(Gravity.CENTER)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            if(Build.VERSION.SDK_INT>=29) {
                isNavigationBarContrastEnforced=false
                isStatusBarContrastEnforced=false
            }
            if(Build.VERSION.SDK_INT>=30)setDecorFitsSystemWindows(false)
            statusBarColor=Color.TRANSPARENT
            navigationBarColor=Color.TRANSPARENT
            // Preserve immersive/light-system-bar state of the underlying player.
            decorView.systemUiVisibility=hostWindow.decorView.systemUiVisibility
            setLayout(-1,-1)
        }
    }

    @JvmStatic fun prepareCompact(window:Window,height:Int,dim:Float){
        window.setGravity(Gravity.BOTTOM)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,height.coerceAtLeast(1))
        window.setDimAmount(dim.coerceIn(0f,1f))
    }
}
