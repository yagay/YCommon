package com.yagay.common

/** Generic selection policy. Hosts decide eligible keys and translate values to their own settings. */
object CommonBulkSelection {
    enum class Action(val label:String) { ALL("全选"), NONE("全不选"), INVERT("反选") }
    @JvmStatic fun target(action:Action,mode:Int):Int=when(action){
        Action.ALL->2; Action.NONE->0; Action.INVERT->if(mode==0)2 else 0
    }
    @JvmStatic fun plan(action:Action,eligible:Map<String,Int>,saving:Boolean):Map<String,Int> =
        if(saving)emptyMap() else eligible.mapNotNull { (key,mode)->
            val next=target(action,mode);if(next==mode)null else key to next
        }.toMap(LinkedHashMap())
    @JvmStatic fun enabled(action:Action,eligible:Map<String,Int>,saving:Boolean)=
        !saving && eligible.values.any { target(action,it)!=it }
    @JvmStatic fun count(selected:Int,total:Int)="$selected/$total"
}

/** Back navigation does not mutate host routes or setting values. */
object CommonSettingsNavigation {
    enum class Back { SEARCH, GROUP, PAGE, EXIT }
    @JvmStatic fun back(searching:Boolean,expanded:Boolean,root:Boolean)=when {
        searching->Back.SEARCH; expanded->Back.GROUP; !root->Back.PAGE; else->Back.EXIT
    }
}
