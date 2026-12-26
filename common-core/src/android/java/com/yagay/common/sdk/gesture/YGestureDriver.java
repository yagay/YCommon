package com.yagay.common.sdk.gesture;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Main-thread timer adapter. Consumer delivers authorized events and owns their consumption. */
public final class YGestureDriver implements AutoCloseable {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final YGestureRecognizer recognizer;
    private final Consumer<YGestureRecognizer.Gesture> listener;
    private boolean closed;
    private final Runnable timeout=()->advance();
    public YGestureDriver(YGestureRecognizer.Policy policy, Consumer<YGestureRecognizer.Gesture> listener){
        recognizer=new YGestureRecognizer(policy);this.listener=Objects.requireNonNull(listener);
    }
    private void check(){if(Looper.myLooper()!=handler.getLooper())throw new IllegalStateException("main thread required");}
    private void dispatch(List<YGestureRecognizer.Gesture> events){
        handler.removeCallbacks(timeout);
        if(closed)return;
        long deadline=recognizer.nextDeadline();
        if(deadline!=Long.MAX_VALUE)handler.postAtTime(timeout,deadline);
        for(var event:events){if(closed)break;listener.accept(event);}
    }
    private void advance(){check();if(!closed)dispatch(recognizer.advance(SystemClock.uptimeMillis()));}
    public void press(String key,float x,float y){check();if(!closed)dispatch(recognizer.press(key,x,y,SystemClock.uptimeMillis()));}
    public void move(float x,float y){check();if(!closed)dispatch(recognizer.move(x,y,SystemClock.uptimeMillis()));}
    public void release(String key,float x,float y){check();if(!closed)dispatch(recognizer.release(key,x,y,SystemClock.uptimeMillis()));}
    public void cancel(){check();handler.removeCallbacks(timeout);recognizer.cancel();}
    @Override public void close(){check();closed=true;cancel();}
}
