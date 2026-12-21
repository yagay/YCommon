package com.yagay.hook;

/** Pure render sizing, including callers which do not load Kotlin or Android. */
public final class RenderFitMath {
    private RenderFitMath(){}
    public record Size(int width,int height){}
    public static Size fit(int width,int height,int videoWidth,int videoHeight){
        if(width<=0||height<=0||videoWidth<=0||videoHeight<=0)throw new IllegalArgumentException();
        double scale=Math.min((double)width/videoWidth,(double)height/videoHeight);
        return new Size(Math.max(1,Math.min(width,(int)Math.round(videoWidth*scale))),
            Math.max(1,Math.min(height,(int)Math.round(videoHeight*scale))));
    }
    public static float scale(int sourceWidth,int sourceHeight,int width,int height,boolean fill){
        if(sourceWidth<=0||sourceHeight<=0||width<=0||height<=0)throw new IllegalArgumentException();
        float sx=(float)width/sourceWidth,sy=(float)height/sourceHeight;
        return fill?Math.max(sx,sy):Math.min(sx,sy);
    }
}
