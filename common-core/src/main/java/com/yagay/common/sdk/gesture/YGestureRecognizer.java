package com.yagay.common.sdk.gesture;

import java.util.*;

/**
 * Owner-thread gesture state machine. Input timestamps use one monotonic clock, in milliseconds.
 * Schedule advance(nextDeadline()) even while the button remains held. No input injection or
 * global listeners. One stream per surface/orientation; cancel on focus/lifecycle changes.
 */
public final class YGestureRecognizer {
    public enum Kind { TAP, LONG_PRESS, SWIPE }
    public enum Direction { NONE, LEFT, RIGHT, UP, DOWN }
    public record Policy(long longPressMillis,long multiTapMillis,float slop,float swipeDistance,int maxTaps) {
        public Policy {
            if(longPressMillis<100||longPressMillis>10000||multiTapMillis<50||multiTapMillis>2000
                ||!Float.isFinite(slop)||!Float.isFinite(swipeDistance)||slop<0||swipeDistance<=slop
                ||maxTaps<1||maxTaps>3)throw new IllegalArgumentException("gesture policy");
        }
    }
    public record Gesture(Kind kind,String key,int taps,Direction direction,long durationMillis) {}
    private final Policy policy;
    private long clock=-1,downAt,tapDeadline;
    private String pressed,pending;
    private float startX,startY,x,y;
    private int taps;
    private boolean moved,handled;
    public YGestureRecognizer(Policy policy){this.policy=Objects.requireNonNull(policy);}
    public long nextDeadline(){
        if(pressed!=null&&!moved&&!handled)return add(downAt,policy.longPressMillis());
        return pressed==null&&taps>0?tapDeadline:Long.MAX_VALUE;
    }
    private static long add(long a,long b){return a>Long.MAX_VALUE-b?Long.MAX_VALUE:a+b;}
    private void time(long now){if(now<0||now<clock)throw new IllegalArgumentException("non-monotonic input");clock=now;}
    private static void position(float x,float y){if(!Float.isFinite(x)||!Float.isFinite(y))throw new IllegalArgumentException("position");}
    private void clearPending(){pending=null;taps=0;tapDeadline=0;}
    private void flush(List<Gesture> out){
        if(taps>0){out.add(new Gesture(Kind.TAP,pending,taps,Direction.NONE,0));clearPending();}
    }
    private void tick(long now,List<Gesture> out){
        if(pressed!=null&&!moved&&!handled&&now>=add(downAt,policy.longPressMillis())){
            flush(out);
            handled=true;out.add(new Gesture(Kind.LONG_PRESS,pressed,0,Direction.NONE,now-downAt));
        }else if(pressed==null&&taps>0&&now>=tapDeadline)flush(out);
    }
    public List<Gesture> advance(long now){time(now);List<Gesture> out=new ArrayList<>();tick(now,out);return Collections.unmodifiableList(out);}
    public List<Gesture> press(String key,float px,float py,long now){
        if(key==null||key.isEmpty()||key.length()>100)throw new IllegalArgumentException("key");position(px,py);time(now);
        List<Gesture> out=new ArrayList<>();tick(now,out);
        if(pressed!=null){
            // Repeated key-down does not restart the long-press timer.
            if(pressed.equals(key))return Collections.unmodifiableList(out);
            cancel(); // Different simultaneous inputs are handled by a separate chord recognizer.
        }
        if(taps>0&&!key.equals(pending))flush(out);
        pressed=key;downAt=now;startX=x=px;startY=y=py;moved=handled=false;
        return Collections.unmodifiableList(out);
    }
    private void update(float px,float py){x=px;y=py;if(Math.hypot((double)x-startX,(double)y-startY)>policy.slop())moved=true;}
    public List<Gesture> move(float px,float py,long now){
        position(px,py);time(now);List<Gesture> out=new ArrayList<>();
        if(pressed!=null)update(px,py);tick(now,out);return Collections.unmodifiableList(out);
    }
    public List<Gesture> release(String key,float px,float py,long now){
        position(px,py);time(now);List<Gesture> out=new ArrayList<>();
        if(pressed==null||!pressed.equals(key)){tick(now,out);return Collections.unmodifiableList(out);}
        update(px,py);tick(now,out);
        if(!handled){
            if(moved){
                flush(out);
                double dx=(double)x-startX,dy=(double)y-startY;
                if(Math.hypot(dx,dy)>=policy.swipeDistance()){
                    Direction d=Math.abs(dx)>=Math.abs(dy)?(dx>=0?Direction.RIGHT:Direction.LEFT):(dy>=0?Direction.DOWN:Direction.UP);
                    out.add(new Gesture(Kind.SWIPE,key,0,d,now-downAt));
                }
            }else{
                pending=key;taps++;tapDeadline=add(now,policy.multiTapMillis());
                if(taps>=policy.maxTaps())flush(out);
            }
        }
        pressed=null;handled=moved=false;
        return Collections.unmodifiableList(out);
    }
    public void cancel(){pressed=null;handled=moved=false;clearPending();}
}
