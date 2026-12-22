package com.yagay.common.services;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Looper;
import android.provider.Settings;
import android.view.*;
import java.util.Objects;

/** App-owned system overlay window. Explicit permission, no automatic request or foreground service.
 * Main-thread API; service/activity owner must close it before destruction. */
public final class YOverlayController implements AutoCloseable {
    public enum State{HIDDEN,SHOWN,DENIED,UNAVAILABLE,RELEASE_UNCERTAIN,CLOSED}
    private final Context context;
    private final WindowManager manager;
    private final WindowManager.LayoutParams params;
    private View view;
    private State state=State.HIDDEN;
    private boolean closing;
    public YOverlayController(Context context,int width,int height){
        this.context=Objects.requireNonNull(context.getApplicationContext());
        if(width==0||height==0||width<-2||height<-2)throw new IllegalArgumentException("window dimensions");
        manager=this.context.getSystemService(WindowManager.class);
        params=new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;
    }
    private static void main(){if(Looper.myLooper()!=Looper.getMainLooper())throw new IllegalStateException("main thread required");}
    public State state(){main();return state;}
    public State show(View content,int x,int y){
        main();Objects.requireNonNull(content);
        if(closing||state==State.CLOSED||view!=null||content.getParent()!=null)throw new IllegalStateException("overlay already owned/closed");
        if(manager==null)return state=State.UNAVAILABLE;
        if(!Settings.canDrawOverlays(context))return state=State.DENIED;
        params.x=Math.max(0,x);params.y=Math.max(0,y);view=content;
        try{manager.addView(content,params);return state=State.SHOWN;}
        catch(RuntimeException failure){
            if(content.getParent()==null){view=null;return state=State.UNAVAILABLE;}
            return state=State.RELEASE_UNCERTAIN;
        }
    }
    public boolean move(int x,int y){
        main();if(state!=State.SHOWN||view==null||closing)return false;
        int oldX=params.x,oldY=params.y;
        android.graphics.Point screen=new android.graphics.Point();manager.getDefaultDisplay().getSize(screen);
        params.x=Math.max(0,Math.min(x,Math.max(0,screen.x-view.getWidth())));
        params.y=Math.max(0,Math.min(y,Math.max(0,screen.y-view.getHeight())));
        try{manager.updateViewLayout(view,params);return true;}
        catch(RuntimeException failure){params.x=oldX;params.y=oldY;return false;}
    }
    public int x(){main();return params.x;}
    public int y(){main();return params.y;}
    public State hide(){
        main();if(state==State.CLOSED)return state;
        if(view==null)return state=closing?State.CLOSED:State.HIDDEN;
        try{manager.removeViewImmediate(view);view=null;return state=closing?State.CLOSED:State.HIDDEN;}
        catch(RuntimeException failure){return state=State.RELEASE_UNCERTAIN;}
    }
    /** Handles a dedicated drag surface only. Tap invokes performClick; long press invokes performLongClick on release. */
    public View.OnTouchListener dragListener(){
        main();
        return new View.OnTouchListener(){
            int startX,startY,pointer=-1;float downX,downY;long downTime;boolean dragged;
            @Override public boolean onTouch(View surface,android.view.MotionEvent event){
                main();
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        pointer=event.getPointerId(0);startX=x();startY=y();downX=event.getRawX();downY=event.getRawY();downTime=event.getEventTime();dragged=false;return true;
                    case MotionEvent.ACTION_MOVE:
                        if(pointer<0||event.getPointerCount()!=1||event.getPointerId(0)!=pointer)return true;
                        float dx=event.getRawX()-downX,dy=event.getRawY()-downY;
                        int slop=ViewConfiguration.get(surface.getContext()).getScaledTouchSlop();
                        if(Math.abs(dx)>slop||Math.abs(dy)>slop)dragged=true;
                        if(dragged)move(startX+Math.round(dx),startY+Math.round(dy));return true;
                    case MotionEvent.ACTION_UP:
                        if(pointer>=0&&!dragged&&event.getPointerId(0)==pointer&&state==State.SHOWN){
                            if(event.getEventTime()-downTime>=ViewConfiguration.getLongPressTimeout())surface.performLongClick();
                            else surface.performClick();
                        }pointer=-1;return true;
                    case MotionEvent.ACTION_POINTER_DOWN:
                    case MotionEvent.ACTION_CANCEL:pointer=-1;return true;
                    default:return true;
                }
            }
        };
    }
    /** Retry close after an uncertain release. */
    @Override public void close(){main();closing=true;hide();}
}
