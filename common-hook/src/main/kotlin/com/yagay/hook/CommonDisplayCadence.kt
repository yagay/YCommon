package com.yagay.hook

/** Align periodic presentation work; never apply to transport or native input. */
object CommonDisplayCadence {
    @JvmStatic fun delay(now:Long,requested:Long):Long {
        if(requested<400L)return requested.coerceAtLeast(0L)
        val due=now+requested
        val remainder=due%125L
        return requested+if(remainder==0L)0L else 125L-remainder
    }
}
