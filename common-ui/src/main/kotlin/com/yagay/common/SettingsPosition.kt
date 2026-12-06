package com.yagay.common

/** Host-independent scroll and expansion state. The host retains its route IDs and persistence. */
class SettingsPosition {
    private val scroll=linkedMapOf<String,Int>()
    private val groups=linkedMapOf<String,String?>()
    fun remember(route:String,offset:Int,group:String?){setOffset(route,offset);setGroup(route,group)}
    fun offset(route:String):Int=scroll[route]?:0
    fun group(route:String):String?=groups[route]
    fun setOffset(route:String,value:Int){scroll[route]=value.coerceAtLeast(0)}
    fun setGroup(route:String,value:String?){groups[route]=value}
    fun offsets():Map<String,Int> = scroll.toMap()
    fun groups():Map<String,String?> = groups.toMap()
}

object SettingsCollections {
    @JvmStatic fun toggleFavorite(values:Collection<String>,key:String):Set<String> =
        LinkedHashSet<String>().apply { if(key !in values)add(key);addAll(values.filter { it!=key }) }
    @JvmStatic fun replaceFavorites(values:Collection<String>,eligible:Collection<String>,selected:Collection<String>):Set<String> =
        LinkedHashSet<String>().apply { addAll(values.filter { it !in eligible });addAll(selected.filter { it in eligible }) }
    @JvmStatic fun <T> changed(incoming:Map<String,T>,current:java.util.function.Function<String,T>):List<String> =
        incoming.entries.filter { current.apply(it.key)!=it.value }.map { it.key }
}
