package com.yagay.common

/** Authoritative configuration publication; consumers supply authenticated transport and persistence. */
class CommonConfigCoordinator(initial:CommonConfigPlan.Snapshot) {
    interface Transport {
        fun publish(snapshot:CommonConfigPlan.Snapshot):Boolean
    }
    data class State(val persisted:CommonConfigPlan.Snapshot,val deliveredRevision:Long?,val appliedRevision:Long?)
    private var persisted=initial
    private var delivered:Long?=null
    private var applied:Long?=null
    @Synchronized fun state()=State(persisted,delivered,applied)
    @Synchronized fun accept(snapshot:CommonConfigPlan.Snapshot):Boolean{
        if(!CommonConfigPlan.usable(snapshot,persisted))return false
        if(snapshot.revision>persisted.revision){persisted=snapshot;delivered=null;applied=null}
        return true
    }
    fun deliver(transport:Transport):Boolean{
        val snapshot=synchronized(this){persisted}
        val result=transport.publish(snapshot)
        return synchronized(this){if(result&&persisted.revision==snapshot.revision){delivered=snapshot.revision;true}else false}
    }
    @Synchronized fun confirmApplied(revision:Long):Boolean{
        if(delivered!=revision||persisted.revision!=revision)return false
        applied=revision;return true
    }
}
