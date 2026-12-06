package com.yagay.hook

/** Render sizing without Android or host dependencies. */
object CommonRenderGeometry {
    data class Size(val width:Int,val height:Int)
    @JvmStatic fun fit(containerWidth:Int,containerHeight:Int,videoWidth:Int,videoHeight:Int):Size {
        require(minOf(containerWidth,containerHeight,videoWidth,videoHeight)>0)
        val scale=minOf(containerWidth.toDouble()/videoWidth,containerHeight.toDouble()/videoHeight)
        return Size(Math.round(videoWidth*scale).toInt().coerceIn(1,containerWidth),
            Math.round(videoHeight*scale).toInt().coerceIn(1,containerHeight))
    }
    @JvmStatic fun scale(sourceWidth:Int,sourceHeight:Int,width:Int,height:Int,fill:Boolean):Float {
        require(minOf(sourceWidth,sourceHeight,width,height)>0)
        val sx=width.toFloat()/sourceWidth
        val sy=height.toFloat()/sourceHeight
        return if(fill)maxOf(sx,sy) else minOf(sx,sy)
    }
}
