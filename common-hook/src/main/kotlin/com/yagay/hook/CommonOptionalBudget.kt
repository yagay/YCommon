package com.yagay.hook

/** Throttle optional work only, never host input or decoder execution. Main-thread scoped. */
class CommonOptionalBudget {
    private var optionalUntil=0L
    fun delay(now:Long,hostDelay:Long):Long=maxOf(hostDelay,(optionalUntil-now).coerceAtLeast(0L))
    fun finish(now:Long,refreshPeriodNs:Long){
        optionalUntil=now+((refreshPeriodNs*3/2)/1_000_000L).coerceIn(12L,24L)
    }
}
