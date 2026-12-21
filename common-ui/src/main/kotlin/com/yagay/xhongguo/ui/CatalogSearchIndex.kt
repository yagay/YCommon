package com.yagay.xhongguo.ui

import com.yagay.common.SettingsTools

/** UI-thread search index, stores text/keys only; never retains Views or Activities. */
internal class CatalogSearchIndex {
    private val values=LinkedHashMap<String,String>()
    fun replace(entries:Map<String,String>){values.clear();values.putAll(entries)}
    fun matching(query:String):Set<String> = values.entries.filter{SettingsTools.matches(query,it.value)}.mapTo(linkedSetOf()){it.key}
    fun clear(){values.clear()}
}
