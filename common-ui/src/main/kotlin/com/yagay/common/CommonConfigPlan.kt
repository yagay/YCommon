package com.yagay.common

/** Typed snapshots and atomic write plans. Keys, coercion and cross-key policy belong to hosts. */
object CommonConfigPlan {
    data class Plan(val writes:Map<String,Any>,val removals:Set<String>)
    @JvmStatic fun nextRevision(local:Long,remote:Long,now:Long):Long =
        maxOf(now,local.coerceIn(0L,Long.MAX_VALUE-1)+1,remote.coerceIn(0L,Long.MAX_VALUE-1)+1)
    @JvmStatic fun mirror(current:Map<String,*>,remote:Map<String,*>,known:(String)->Boolean,valid:(String,Any?)->Boolean):Plan?{
        val writes=linkedMapOf<String,Any>()
        for((key,value) in remote){
            if(!known(key))continue
            if(value==null||!valid(key,value))return null
            if(current[key]!=value)writes[key]=value
        }
        return Plan(writes,current.keys.filterTo(linkedSetOf()){known(it)&&it !in remote})
    }

    /** Compare only known keys. Merge imports ignore missing keys; replacement imports include removals. */
    @JvmStatic fun changedKeys(current:Map<String,*>,incoming:Map<String,*>,replaceMissing:Boolean,known:(String)->Boolean):List<String> {
        val keys=linkedSetOf<String>()
        if(replaceMissing)keys.addAll(current.keys)
        keys.addAll(incoming.keys)
        return keys.filter { key->known(key) && (current.containsKey(key)!=incoming.containsKey(key)||current[key]!=incoming[key]) }
    }
}
