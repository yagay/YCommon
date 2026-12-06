package com.yagay.xhongguo.hooks

/** A shared execution loop with per-port preflight and reentrant validation.
 * A skipped lifecycle port does not prevent scoped cleanup later in the list. */
object OrderedPortExecution {
    fun <P> dispatch(ports:List<P>,id:(P)->String,allowed:(P)->Boolean,
                     stopOnInvalid:Boolean,isolate:(String,()->Unit)->Unit,apply:(P)->Unit) {
        for(port in ports) {
            if(!allowed(port)) { if(stopOnInvalid)return else continue }
            isolate(id(port)) { if(allowed(port))apply(port) }
        }
    }
}
