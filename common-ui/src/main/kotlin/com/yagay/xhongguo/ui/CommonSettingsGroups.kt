package com.yagay.xhongguo.ui

import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.yagay.common.CommonBulkSelection
import com.yagay.common.CommonExpansion

/** Group metadata is supplied by each host, never inferred from preference names. */
data class CommonGroupDescriptor(val id:String,val title:String,val summary:String,val icon:String)

/** Shared header/body presentation. Eager hosts keep their body views;
 * lazy hosts may populate and clear their own body on visibility changes. */
class CommonGroupRenderer {
    private val core=CommonExpansion()
    fun clear()=core.clear()
    fun register(id:String,parent:LinearLayout,body:LinearLayout,expanded:Boolean,header:(Boolean)->View,
                 bodyChanged:((Boolean)->Unit)?=null) {
        var view=header(expanded)
        parent.addView(view,0,LinearLayout.LayoutParams(-1,-2))
        body.visibility=if(expanded)View.VISIBLE else View.GONE
        bodyChanged?.invoke(expanded)
        core.register(id,expanded){next->
            parent.removeView(view)
            view=header(next)
            parent.addView(view,0,LinearLayout.LayoutParams(-1,-2))
            bodyChanged?.invoke(next)
            body.visibility=if(next)View.VISIBLE else View.GONE
        }
    }
    fun show(id:String?)=core.show(id)
    companion object {
        @JvmStatic fun header(theme:UiTheme,group:CommonGroupDescriptor,expanded:Boolean,count:TextView?,click:()->Unit)=
            CommonUiComponents(theme).groupRow(group.title,group.icon,expanded,count,group.summary,click)
    }
}

/** Shared controls; eligibility and transactions are host-owned. */
class CommonBulkActions(theme:UiTheme,click:(CommonBulkSelection.Action)->Unit) {
    val row=theme.row().apply {
        gravity=Gravity.END or Gravity.CENTER_VERTICAL
        setPaddingRelative(theme.dp(theme.metrics.bulkPadding),0,theme.dp(theme.metrics.bulkPadding),0)
    }
    val buttons=linkedMapOf<CommonBulkSelection.Action,TextView>()
    init {
        for(action in CommonBulkSelection.Action.entries){
            val button=theme.textAction(action.label,theme.expandedTitleColor){click(action)}
            buttons[action]=button
            row.addView(button,LinearLayout.LayoutParams(if(theme.metricsStacked)0 else -2,-2,if(theme.metricsStacked)1f else 0f).apply {
                if(action!=CommonBulkSelection.Action.ALL)marginStart=theme.dp(theme.metrics.bulkGap)
            })
        }
    }
    fun update(eligible:Map<String,Int>,saving:Boolean){
        row.visibility=if(eligible.isEmpty())View.GONE else View.VISIBLE
        buttons.forEach { (action,button)->
            button.isEnabled=CommonBulkSelection.enabled(action,eligible,saving)
            button.alpha=if(button.isEnabled)1f else .45f
        }
    }
}

/** Route-safe anchoring for single-expanded groups and search navigation. */
object CommonScrollAnchor {
    @JvmStatic fun capture(scroll:ScrollView,content:LinearLayout,row:View?):Int? {
        if(row==null||!descendant(content,row))return null
        val rect=Rect();row.getDrawingRect(rect);content.offsetDescendantRectToMyCoords(row,rect)
        return rect.top-scroll.scrollY
    }
    @JvmStatic fun restore(scroll:ScrollView,content:LinearLayout,row:View?,offset:Int?) {
        if(offset==null||row==null||!row.isAttachedToWindow||!descendant(content,row))return
        val rect=Rect();row.getDrawingRect(rect);content.offsetDescendantRectToMyCoords(row,rect)
        scroll.scrollTo(0,(rect.top-offset).coerceAtLeast(0))
    }
    private fun descendant(root:View,row:View):Boolean {
        var current:View?=row
        while(current!=null){if(current===root)return true;current=current.parent as? View}
        return false
    }
}
