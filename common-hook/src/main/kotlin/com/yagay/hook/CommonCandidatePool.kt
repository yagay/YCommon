package com.yagay.hook

/** Bounded unique candidate aggregation. Incomplete split results never publish. */
class CommonCandidatePool<I,T:Any>(val id:String,private val limit:Int,private val extract:(I)->Iterable<T>){
    init{require(id.isNotBlank()&&limit>0)}
    private val candidates=linkedSetOf<T>()
    fun values():Set<T> = candidates.toSet()
    fun collect(inventory:I,failed:MutableSet<String>){
        if(id in failed){candidates.clear();return}
        for(value in extract(inventory)){
            candidates.add(value)
            if(candidates.size>limit){failed.add(id);candidates.clear();return}
        }
    }
    fun size()=candidates.size
    fun unique(failed:Set<String>,validate:(T)->Boolean):T?=
        if(id in failed)null else candidates.singleOrNull()?.takeIf(validate)
}
