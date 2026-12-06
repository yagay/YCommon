package com.yagay.xhongguo.ui

import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** Shared page structure. Hosts own routes, catalog and specialized widgets. */
object CommonSettingsSurface {
    data class GroupSlot(val container:LinearLayout,val body:LinearLayout)
    @JvmStatic fun addToolbar(parent:LinearLayout,toolbar:View){
        parent.addView(toolbar,LinearLayout.LayoutParams(-1,-2))
    }
    @JvmStatic fun attachList(parent:LinearLayout,theme:UiTheme,top:Int,bottom:Int,scrollbar:Boolean,clip:Boolean):CommonSettingsPage.ListFrame {
        val frame=CommonSettingsPage.list(theme,top,bottom,scrollbar,clip)
        parent.addView(frame.scroll,LinearLayout.LayoutParams(-1,0,1f))
        return frame
    }
    @JvmStatic fun replaceContent(scroll:ScrollView,old:LinearLayout,next:LinearLayout){
        if(old.parent===scroll)scroll.removeView(old)
        scroll.addView(next,FrameLayout.LayoutParams(-1,-2))
    }
    @JvmStatic fun groupSlot(parent:LinearLayout,theme:UiTheme):GroupSlot{
        val components=CommonUiComponents(theme)
        components.divider(parent)
        val slot=theme.column()
        parent.addView(slot,LinearLayout.LayoutParams(-1,-2))
        return GroupSlot(slot,components.expandedBody(slot))
    }
}
