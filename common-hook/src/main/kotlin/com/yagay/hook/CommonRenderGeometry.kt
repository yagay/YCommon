package com.yagay.hook

/** Kotlin-facing render geometry delegates to the same pure Java calculation. */
object CommonRenderGeometry {
    data class Size(val width:Int,val height:Int)
    @JvmStatic fun fit(containerWidth:Int,containerHeight:Int,videoWidth:Int,videoHeight:Int):Size =
        RenderFitMath.fit(containerWidth,containerHeight,videoWidth,videoHeight).let { Size(it.width(),it.height()) }
    @JvmStatic fun scale(sourceWidth:Int,sourceHeight:Int,width:Int,height:Int,fill:Boolean):Float =
        RenderFitMath.scale(sourceWidth,sourceHeight,width,height,fill)
}
