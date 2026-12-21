package com.yagay.xhongguo.hooks

import android.os.Handler
import android.os.SystemClock

/** Independent cancellable timer family. Native authorization and identity
 * checks remain in the caller, not in this scheduling primitive. */
class EpochTaskGroup(private val handler:Handler) {
    private val token=Any()
    private val generation=com.yagay.hook.CallbackEpoch()
    private val scheduleRevision=com.yagay.hook.CallbackEpoch()
    @Synchronized fun cancel() {
        generation.advance()
        handler.removeCallbacksAndMessages(token)
    }
    fun epoch():Long=generation.current()
    fun valid(epoch:Long):Boolean=generation.current()==epoch
    @Synchronized fun next():Long { cancel();return epoch() }
    @Synchronized fun replace(ticket:Long,block:()->Unit,delay:Long) {
        if(!valid(ticket))return
        scheduleRevision.advance()
        handler.removeCallbacksAndMessages(token)
        postDelayed(block,delay)
    }
    @Synchronized fun postDelayed(block:()->Unit,delay:Long) {
        val ticket=generation.current()
        val revision=scheduleRevision.current()
        handler.postAtTime(Runnable { if(valid(ticket) && scheduleRevision.current()==revision)block() },token,
            SystemClock.uptimeMillis()+delay.coerceAtLeast(0L))
    }
}
