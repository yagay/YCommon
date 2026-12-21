package com.yagay.common

/** Typed snapshots and atomic write plans. Keys, coercion and cross-key policy belong to hosts. */
object CommonConfigPlan {
    data class Plan(val writes:Map<String,Any>,val removals:Set<String>)
    @JvmStatic fun nextRevision(local:Long,remote:Long,now:Long):Long =
        maxOf(now.coerceIn(1L,Long.MAX_VALUE-1),local.coerceIn(0L,Long.MAX_VALUE-2)+1,remote.coerceIn(0L,Long.MAX_VALUE-2)+1)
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

    data class Snapshot(val revision:Long,val values:Map<String,Any>)
    /** Strict per-key validation and whole-snapshot validation; unknown future keys ignored. */
    @JvmStatic fun decode(raw:Map<String,*>,schemaKey:String,revisionKey:String,schema:Int,
                          known:(String)->Boolean,valid:(String,Any?)->Boolean):Snapshot? {
        if(raw[schemaKey]!=schema)return null
        val revision=raw[revisionKey] as? Long ?: return null
        if(revision<=0||revision==Long.MAX_VALUE)return null
        val values=linkedMapOf<String,Any>()
        for((key,value) in raw){
            if(key==schemaKey||key==revisionKey||!known(key))continue
            if(value==null||!valid(key,value))return null
            values[key]=value
        }
        return Snapshot(revision,values.toMap())
    }
    /** Equal revisions are idempotent only when their values agree. */
    @JvmStatic fun usable(incoming:Snapshot,current:Snapshot):Boolean =
        usable(incoming.revision,current.revision)&&(incoming.revision!=current.revision||incoming.values==current.values)
    @JvmStatic fun usable(snapshotRevision:Long,localRevision:Long)=snapshotRevision>0&&snapshotRevision<Long.MAX_VALUE&&snapshotRevision>=localRevision
}
