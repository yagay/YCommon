package com.yagay.common.sdk.window;

/** Platform-independent, non-accumulating content inset calculation. */
public final class YInsetPolicy {
    private YInsetPolicy() {}
    public record Edges(int left,int top,int right,int bottom) {
        public Edges {
            if(left<0||top<0||right<0||bottom<0)throw new IllegalArgumentException("negative inset");
        }
        public Edges max(Edges other) {
            return new Edges(Math.max(left,other.left),Math.max(top,other.top),Math.max(right,other.right),Math.max(bottom,other.bottom));
        }
        public Edges plus(Edges other) {
            return new Edges(add(left,other.left),add(top,other.top),add(right,other.right),add(bottom,other.bottom));
        }
        private static int add(int a,int b){return (int)Math.min(Integer.MAX_VALUE,(long)a+b);}
    }
    /** Explicit selective ownership for mixed layout containers. */
    public record Sides(boolean left,boolean top,boolean right,boolean bottom){}
    public static Edges padding(Edges original,Edges bars,Edges cutout,Edges ime,Sides owned){
        Edges safe=bars.max(cutout).max(ime);
        return original.plus(new Edges(owned.left()?safe.left():0,owned.top()?safe.top():0,
            owned.right()?safe.right():0,owned.bottom()?safe.bottom():0));
    }
    /** System bars and cutout can overlap, as can navigation and IME. Do not sum them. */
    public static Edges padding(Edges original,Edges bars,Edges cutout,Edges ime) {
        return original.plus(bars.max(cutout).max(ime));
    }
}
