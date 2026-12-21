package com.yagay.xhongguo.hooks

/** Identity-based, oldest-to-newest weak native object registry.
 * Native equals/hashCode is never used. Null and collected entries disappear.
 * Re-observation preserves associated state and moves the object to the end. */
class WeakNativeRegistry<V:Any> {
    private val entries=com.yagay.hook.WeakIdentityStore<Any,V>()
    fun touch(instance:Any?,update:(V?)->V):Boolean=instance?.let { entries.touch(it,update) } ?: false
    fun stateOf(instance:Any):V?=entries[instance]
    fun snapshot():List<Pair<Any,V>> = entries.snapshot()
    fun clear()=entries.clear()
    fun instances():List<Any> = entries.keys()
}
