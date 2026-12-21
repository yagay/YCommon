package com.yagay.hook

import java.util.IdentityHashMap

/** Atomic bounded contract publication. The caller owns key types and equality rules.
 * Reflection objects retain their loaders: deliberately bounded strong scopes. */
class ScopedContractStore<S:Any,K:Any>(private val scopeLimit:Int=4,private val roleLimit:Int=64) {
    class Claim<K:Any>(val key:K,val value:Any,val accepts:(Any)->Boolean,val agrees:(Any)->Boolean)
    private val scopes=IdentityHashMap<S,MutableMap<K,Any>>()
    @Synchronized fun get(scope:S,key:K):Any?=scopes[scope]?.get(key)
    @Synchronized fun accept(scope:S,claims:List<Claim<K>>):Boolean {
        if(claims.isEmpty() || claims.map { it.key }.distinct().size!=claims.size)return false
        val existing=scopes[scope]
        if(existing==null && scopes.size>=scopeLimit)return false
        if((existing?.size ?: 0)+claims.count { existing?.containsKey(it.key)!=true }>roleLimit)return false
        if(claims.any { !it.accepts(it.value) || existing?.get(it.key)?.let(it.agrees)==false })return false
        val bucket=existing ?: linkedMapOf<K,Any>().also { scopes[scope]=it }
        for(claim in claims)if(!bucket.containsKey(claim.key))bucket[claim.key]=claim.value
        return true
    }
    @Synchronized fun cache(scope:S,claim:Claim<K>):Any {
        get(scope,claim.key)?.let { return it }
        check(accept(scope,listOf(claim))) { "Native contract capacity exhausted or invalid" }
        return claim.value
    }
    @Synchronized fun invalidateScope(scope:S):Boolean=scopes.remove(scope)!=null
    @Synchronized fun clear(){scopes.clear()}
    @Synchronized fun scopeCount()=scopes.size
}
