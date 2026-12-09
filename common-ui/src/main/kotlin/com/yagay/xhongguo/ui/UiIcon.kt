package com.yagay.xhongguo.ui

import android.content.Context
import android.graphics.Canvas
import android.view.View

class UiIcon(context: Context, kind: String, tint: Int, private val visualDp:Int?=null) : View(context) {
    private val glyph=CommonIcons.drawable(kind,tint)
    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
        val natural=((visualDp?:24)*resources.displayMetrics.density+.5f).toInt()
        setMeasuredDimension(resolveSizeAndState(maxOf(suggestedMinimumWidth,natural+paddingLeft+paddingRight),widthMeasureSpec,0),
            resolveSizeAndState(maxOf(suggestedMinimumHeight,natural+paddingTop+paddingBottom),heightMeasureSpec,0))
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        val available=minOf(width-paddingLeft-paddingRight,height-paddingTop-paddingBottom).coerceAtLeast(0)
        val size=minOf(available,(visualDp?.let{it*resources.displayMetrics.density}?:available*.75f).toInt())
        val left=paddingLeft+(width-paddingLeft-paddingRight-size)/2
        val top=paddingTop+(height-paddingTop-paddingBottom-size)/2
        glyph.setBounds(left,top,left+size,top+size);glyph.draw(canvas)
    }
}
