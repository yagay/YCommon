package com.yagay.common.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.core.graphics.PathParser

/** Shared 24-unit, 1.8-stroke glyph source for navigation, rows and buttons. */
object CommonIcons {
    private val data=mapOf(
        "home" to "M3,11 L12,3 L21,11 M5,10 V21 H10 V15 H14 V21 H19 V10",
        "tune" to "M4,7 H20 M4,12 H20 M4,17 H20 M9,4 V10 M15,9 V15 M10,14 V20",
        "status" to "M3,12 H7 L10,5 L14,19 L17,12 H21",
        "tools" to "M4,8 H20 V20 H4 Z M8,8 V4 H16 V8 M4,13 H20 M10,13 V15 H14 V13",
        "shield" to "M12,3 L20,6 V12 Q19,18 12,21 Q5,18 4,12 V6 Z M8,12 L11,15 L16,9",
        "shield-off" to "M12,3 L20,6 V12 Q19,18 12,21 Q5,18 4,12 V6 Z M3,3 L21,21",
        "filter" to "M3,4 H21 L14,12 V20 L10,18 V12 Z",
        "text" to "M4,5 H20 M12,5 V20 M8,20 H16 M4,5 V8 M20,5 V8",
        "book" to "M12,6 Q7,3 3,5 V19 Q7,17 12,20 Q17,17 21,19 V5 Q17,3 12,6 V20",
        "message-circle" to "M21,11 A9,8 0 0,1 12,19 H9 L4,21 L5,16 A9,8 0 1,1 21,11 Z",
        "messages" to "M16,15 H8 L4,18 V6 H16 Z M18,9 H21 V21 L18,18 H10",
        "video" to "M3,6 H15 V18 H3 Z M15,10 L21,6.5 V17.5 L15,14",
        "user" to "M16,7 A4,4 0 1,1 8,7 A4,4 0 1,1 16,7 M4,21 V19 Q4,14 12,14 Q20,14 20,19 V21",
        "search" to "M17,10.5 A6.5,6.5 0 1,1 4,10.5 A6.5,6.5 0 1,1 17,10.5 M15.2,15.2 L21,21",
        "close" to "M5,5 L19,19 M19,5 L5,19",
        "chevron-down" to "M5,9 L12,16 L19,9",
        "chevron-up" to "M5,15 L12,8 L19,15",
        "chevron-right" to "M9,5 L16,12 L9,19",
        "panel-top" to "M5,3 H19 Q21,3 21,5 V19 Q21,21 19,21 H5 Q3,21 3,19 V5 Q3,3 5,3 Z M3,9 H21",
        "panel-right" to "M5,3 H19 Q21,3 21,5 V19 Q21,21 19,21 H5 Q3,21 3,19 V5 Q3,3 5,3 Z M15,3 V21",
        "panel-bottom" to "M5,3 H19 Q21,3 21,5 V19 Q21,21 19,21 H5 Q3,21 3,19 V5 Q3,3 5,3 Z M3,15 H21",
        "panel-left" to "M5,3 H19 Q21,3 21,5 V19 Q21,21 19,21 H5 Q3,21 3,19 V5 Q3,3 5,3 Z M9,3 V21",
        "info" to "M21,12 A9,9 0 1,1 3,12 A9,9 0 1,1 21,12 M12,11 V17 M12,7.5 V8",
        "scan" to "M9,3 H3 V9 M15,3 H21 V9 M21,15 V21 H15 M9,21 H3 V15 M8,12 H16",
        "eye-off" to "M3,12 Q12,1 21,12 Q12,23 3,12 Z M4,4 L20,20",
        "copy" to "M7,7 H21 V21 H7 Z M4,16 H3 V3 H16 V4",
        "refresh" to "M20,10 A8,8 0 1,0 19,17 M20,4 V10 H14",
        "file" to "M5,3 H19 V21 H5 Z M8,9 H16 M8,13 H16 M8,17 H16",
        "link" to "M8,16 L16,8 M10,8 H16 V14 M5,3 H19 Q21,3 21,5 V19 Q21,21 19,21 H5 Q3,21 3,19 V5 Q3,3 5,3 Z",
        "layers" to "M3,8 L12,3 L21,8 L12,13 Z M3,12 L12,17 L21,12 M3,16 L12,21 L21,16",
        "audio" to "M4,8 V16 M8,4 V20 M12,11 V13 M16,5 V19 M20,8 V16",
        "play" to "M21,12 A9,9 0 1,1 3,12 A9,9 0 1,1 21,12 M10,7 L17,12 L10,17 Z",
        "display" to "M3,4 H21 V17 H3 Z M12,17 V21 M7,21 H17",
        "grid" to "M3,3 H11 V11 H3 Z M13,3 H21 V11 H13 Z M3,13 H11 V21 H3 Z M13,13 H21 V21 H13 Z",
        "headphones" to "M4,13 V11 A8,8 0 0,1 20,11 V13 M4,12 H8 V20 H4 Z M16,12 H20 V20 H16 Z",
        "hand" to "M8,12 V5 Q8,3 10,3 Q12,3 12,5 V11 M12,8 Q14,5 16,8 V11 Q18,8 20,11 V15 Q20,21 14,21 H12 Q8,21 5,16 L3,13 Q3,10 6,12 L8,14",
        "clock" to "M21,12 A9,9 0 1,1 3,12 A9,9 0 1,1 21,12 M12,6 V12 L16,14",
        "anchor" to "M15,5 A3,3 0 1,1 9,5 A3,3 0 1,1 15,5 M12,8 V21 M8,10 H16 M3,14 Q3,21 12,21 Q21,21 21,14 M3,14 L6,17 M21,14 L18,17",
        "megaphone" to "M3,9 H8 L20,4 V18 L8,13 H3 Z M7,13 L9,21 H13 L11,14",
        "menu" to "M4,6 H20 M4,12 H20 M4,18 H20",
        "share" to "M8,12 A2.5,2.5 0 1,1 3,12 A2.5,2.5 0 1,1 8,12 M21,5 A2.5,2.5 0 1,1 16,5 A2.5,2.5 0 1,1 21,5 M21,19 A2.5,2.5 0 1,1 16,19 A2.5,2.5 0 1,1 21,19 M8,11 L16,6 M8,13 L16,18",
        "radio" to "M12,12 L12,12.1 M9,9 Q6,12 9,15 M15,9 Q18,12 15,15 M6,6 Q0,12 6,18 M18,6 Q24,12 18,18",
        "window" to "M3,4 H21 V20 H3 Z M3,9 H21 M6,6.5 H6.2 M9,6.5 H9.2",
        "download" to "M12,3 V15 M7,10 L12,15 L17,10 M4,16 V21 H20 V16",
        "archive" to "M3,4 H21 V9 H3 Z M5,9 V21 H19 V9 M9,13 H15",
        "restore" to "M3,4 H21 V9 H3 Z M5,9 V21 H19 V9 M8,15 H16 M8,15 L11,12 M8,15 L11,18",
        "reset" to "M4,10 A8,8 0 1,1 5,17 M4,4 V10 H10",
        "export" to "M5,3 H14 L19,8 V11 M14,3 V8 H19 M5,3 V21 H13 M12,15 H21 M17,11 L21,15 L17,19",
        "code" to "M8,6 L3,12 L8,18 M16,6 L21,12 L16,18 M14,4 L10,20",
        "update" to "M6,17 A4,4 0 0,1 5,9 A7,7 0 0,1 18,8 A4.5,4.5 0 0,1 19,17 M12,10 V21 M8,17 L12,21 L16,17",
        "power" to "M12,3 V12 M6,6 A9,9 0 1,0 18,6",
        "bell" to "M5,17 H19 L17,14 V9 A5,5 0 0,0 7,9 V14 Z M10,20 Q12,23 14,20",
        "palette" to "M12,3 A9,9 0 1,0 12,21 H14 Q17,21 15,18 Q13,15 17,15 H19 Q22,15 21,10 Q19,3 12,3 Z M7,9 H7.2 M11,6 H11.2 M16,7 H16.2 M6,14 H6.2",
        "theme" to "M12,3 A9,9 0 1,0 21,12 A8,8 0 0,1 12,3 Z M19,3 V7 M17,5 H21",
        "key" to "M13,8 A5,5 0 1,1 3,8 A5,5 0 1,1 13,8 M12,11 L21,20 M16,15 L19,12 M18,17 L21,14",
        "history" to "M4,10 A8,8 0 1,1 5,17 M4,4 V10 H10 M12,7 V12 L16,14",
        "folder" to "M3,6 H10 L12,9 H21 V20 H3 Z",
        "density" to "M4,5 H20 M4,9 H20 M4,15 H20 M4,19 H20 M12,10 V14",
        "external-link" to "M13,4 H20 V11 M20,4 L10,14 M10,4 H4 V20 H20 V14",
        "help" to "M21,12 A9,9 0 1,1 3,12 A9,9 0 1,1 21,12 M9,9 Q9,6 12,6 Q16,6 15,10 Q12,12 12,14 M12,17 V17.2"
    )
    private val paths by lazy { data.mapValues { (_,value)->requireNotNull(PathParser.createPathFromPathData(value)) } }
    @JvmStatic fun ids():Set<String> = data.keys
    @JvmStatic fun supports(name:String):Boolean = data.containsKey(CommonCatalogPresentation.icon(name))
    private fun path(name:String):Path=paths[CommonCatalogPresentation.icon(name)]?:paths.getValue("help")
    @JvmStatic fun drawable(name:String,tint:Int=Color.BLACK):Drawable {
        if(!supports(name))android.util.Log.w("YCommonIcons","Unknown icon: "+name.take(64))
        return Glyph(path(name),tint)
    }
    /** Resources are needed only for system notifications; source/AAR consumers use merged resource names. */
    @JvmStatic fun notificationIcon(context:Context,name:String,fallback:Int):Int {
        val id=context.resources.getIdentifier(name,"drawable",context.packageName)
        return if(id!=0)id else fallback
    }
    private class Glyph(private val path:Path,tint:Int):Drawable(){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
            color=tint;style=Paint.Style.STROKE;strokeWidth=1.8f
            strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND
        }
        override fun draw(canvas:Canvas){
            val size=minOf(bounds.width(),bounds.height()).toFloat()
            if(size<=0f)return
            val save=canvas.save()
            canvas.translate(bounds.exactCenterX()-size/2,bounds.exactCenterY()-size/2)
            canvas.scale(size/24f,size/24f);canvas.drawPath(path,paint);canvas.restoreToCount(save)
        }
        private var tintList:ColorStateList?=null
        private var tintMode:PorterDuff.Mode?=PorterDuff.Mode.SRC_IN
        private var explicitFilter:ColorFilter?=null
        private fun applyTint(){
            val list=tintList
            val mode=tintMode
            paint.colorFilter=explicitFilter ?: if(mode!=null)list?.let{PorterDuffColorFilter(it.getColorForState(state,it.defaultColor),mode)} else null
            invalidateSelf()
        }
        override fun setTintList(tint:ColorStateList?){tintList=tint;applyTint()}
        override fun setTintMode(tintMode:PorterDuff.Mode?){this.tintMode=tintMode;applyTint()}
        override fun isStateful():Boolean=tintList?.isStateful==true||super.isStateful()
        override fun onStateChange(state:IntArray):Boolean{applyTint();return true}
        override fun setAlpha(alpha:Int){paint.alpha=alpha;invalidateSelf()}
        override fun setColorFilter(filter:ColorFilter?){explicitFilter=filter;applyTint()}
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun getOpacity():Int=PixelFormat.TRANSLUCENT
        override fun getIntrinsicWidth():Int=24
        override fun getIntrinsicHeight():Int=24
    }
}
