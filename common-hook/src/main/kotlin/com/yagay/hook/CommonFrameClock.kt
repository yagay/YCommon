package com.yagay.hook

import android.os.Looper
import android.view.Choreographer

/** Main-thread frame subscriptions for optional diagnostics, never native rendering. */
class CommonFrameClock(private val report:(Throwable)->Unit) {
    private val listeners=ListenerFanout<(Long)->Unit>()
    private var scheduled=false
    private val frame=Choreographer.FrameCallback { time->
        scheduled=false
        try{
            for(listener in listeners.snapshot())if(listener in listeners.snapshot()){
                try{listener(time)}
                catch(error:Exception){unsubscribe(listener);report(error)}
                catch(error:LinkageError){unsubscribe(listener);report(error)}
            }
        } finally {arm()}
    }
    fun subscribe(listener:(Long)->Unit){
        check(Looper.myLooper()==Looper.getMainLooper())
        listeners.add(listener);arm()
    }
    fun unsubscribe(listener:(Long)->Unit){
        check(Looper.myLooper()==Looper.getMainLooper())
        listeners.remove(listener)
        if(listeners.isEmpty()&&scheduled){Choreographer.getInstance().removeFrameCallback(frame);scheduled=false}
    }
    private fun arm(){
        if(!listeners.isEmpty()&&!scheduled){
            scheduled=true;Choreographer.getInstance().postFrameCallback(frame)
        }
    }
}
