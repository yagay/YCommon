package com.yagay.common

/** Main-thread transaction coordination. Host owns validation, writing and lifecycle policy.
 * A queued batch is detached before dispatch. Completion is accepted once per batch. */
class CommonSettingsTransactions {
    @kotlin.ConsistentCopyVisibility
    data class Batch internal constructor(val id:Long,val values:Map<String,Any>,val callbacks:List<Runnable>,val resultCallbacks:List<java.util.function.Consumer<Boolean>> = emptyList())
    private val pending=LinkedHashMap<String,Any>()
    private val callbacks=ArrayList<Runnable>()
    private val results=ArrayList<java.util.function.Consumer<Boolean>>()
    private var sequence=0L
    private var active:Batch?=null
    val saving get()=active!=null
    fun enqueue(values:Map<String,Any>,onSaved:Runnable){
        if(values.isEmpty()){onSaved.run();return}
        pending.putAll(values);callbacks.add(onSaved)
    }
    /** Result callbacks belong to the detached batch, not the latest submission. */
    fun enqueueResult(values:Map<String,Any>,onResult:java.util.function.Consumer<Boolean>){
        if(values.isEmpty()){onResult.accept(true);return}
        pending.putAll(values);results.add(onResult)
    }
    fun begin():Batch? {
        if(active!=null||pending.isEmpty())return null
        val batch=Batch(++sequence,pending.toMap(),callbacks.toList(),results.toList())
        pending.clear();callbacks.clear();results.clear();active=batch
        return batch
    }
    fun complete(batch:Batch):Boolean{
        if(active!==batch)return false
        active=null
        return true
    }
}
