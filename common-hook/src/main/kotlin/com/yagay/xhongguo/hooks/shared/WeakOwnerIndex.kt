package com.yagay.xhongguo.hooks

class WeakOwnerIndex<T:Any> {
    private val owners=HashMap<String,com.yagay.hook.WeakIdentityStore<T,Unit>>()
    fun add(owner:String,value:T) { owners.getOrPut(owner) { com.yagay.hook.WeakIdentityStore() }[value]=Unit }
    fun remove(owner:String,value:T) {
        val values=owners[owner] ?: return
        values.remove(value)
        if(values.isEmpty())owners.remove(owner)
    }
    fun active(owner:String)=owners[owner]?.isNotEmpty()==true
    fun snapshot(owner:String):List<T> = owners[owner]?.keys().orEmpty()
}
