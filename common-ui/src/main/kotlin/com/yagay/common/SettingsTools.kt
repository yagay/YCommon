package com.yagay.common

import java.util.Locale
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.function.Function
import java.util.function.Consumer

/** Pure, application-neutral settings helpers. No preferences or feature IDs owned here. */
object SettingsTools {
    @JvmStatic fun matches(query:String,text:String):Boolean =
        query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.all { text.contains(it,ignoreCase=true) }
    @JvmStatic fun recent(value:String,previous:Collection<String>,limit:Int=8):List<String> {
        val clean=value.trim()
        return (listOf(clean)+previous).filter { it.isNotBlank() && it.length<=100 }.distinct().take(limit.coerceAtLeast(0))
    }
    @JvmStatic fun <T> groups(items:Collection<T>,key:Function<T,String>):Map<String,List<T>> =
        items.groupBy { key.apply(it) }
    @JvmStatic fun <T> validateBatch(values:Map<String,T>,validate:java.util.function.BiFunction<String,T,T>):Map<String,T> {
        val result=LinkedHashMap<String,T>()
        for((key,value) in values)result[key]=validate.apply(key,value)
        return result
    }
    @JvmStatic fun expansionChanges(current:Set<String>,next:String?):Set<String> =
        current.filter { it!=next }.toSet()+listOfNotNull(next).filter { it !in current }
    @JvmStatic fun <T> snapshot(keys:Collection<String>,read:Function<String,T>):Map<String,T> =
        keys.associateWith { read.apply(it) }
}
class CommonExpansion {
    private data class Slot(var expanded:Boolean,val update:Consumer<Boolean>)
    private val slots=LinkedHashMap<String,Slot>()
    fun clear(){slots.clear()}
    fun register(id:String,expanded:Boolean,update:Consumer<Boolean>){slots[id]=Slot(expanded,update)}
    fun show(id:String?){
        val next=id?.takeIf { slots.containsKey(it) }
        for(key in SettingsTools.expansionChanges(slots.filterValues { it.expanded }.keys,next)){
            val slot=slots[key]?:continue
            slot.expanded=key==next
            slot.update.accept(slot.expanded)
        }
    }
}
