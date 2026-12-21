package com.yagay.common

/** Bounded structured counts. Details must be supplied as code-defined labels, not user payloads. */
class EvidenceLedger<S:Enum<S>>(private val limit:Int) {
    data class Entry<S:Enum<S>>(val route:String,val feature:String,val stage:S,val detail:String,var count:Long,var last:Long)
    private data class Key<S:Enum<S>>(val route:String,val feature:String,val stage:S,val detail:String)
    private val events=LinkedHashMap<Key<S>,Entry<S>>()
    private var dropped=0L
    @Synchronized fun record(route:String,feature:String,stage:S,detail:String,amount:Long) {
        if(amount<=0)return
        val key=Key(clean(route,120),clean(feature,120),stage,clean(detail,320))
        val existing=events[key]
        if(existing!=null){existing.count+=amount;existing.last=System.currentTimeMillis()}
        else if(events.size<limit)events[key]=Entry(key.route,key.feature,key.stage,key.detail,amount,System.currentTimeMillis())
        else dropped+=amount
    }
    @Synchronized fun snapshot():List<Entry<S>> = events.values.map { it.copy() }
    @Synchronized fun droppedCount():Long=dropped
    companion object {
        @JvmStatic fun clean(value:String,max:Int):String=value.take(max.coerceAtLeast(0)).replace('\r',' ').replace('\n',' ').replace('\t',' ')
    }
}
enum class EvidenceStage { CONFIG, DISCOVERY, REGISTERED, MISSING, TRIGGERED, MATCHED, APPLIED, BLOCKED, ERROR, RESTORED, ISOLATED, RECOVERED, OBSERVED }
class EventJournal(private val limit:Int) {
    private val entries=ArrayDeque<String>()
    @Synchronized fun append(value:String):String{
        val safe=EvidenceLedger.clean(value,480)
        if(limit>0){if(entries.size>=limit)entries.removeFirst();entries.addLast(java.time.Instant.now().toString()+" "+safe)}
        return safe
    }
    @Synchronized fun snapshot():String=entries.joinToString("\n")
}
