package com.yagay.common

import java.util.function.Predicate

/** Settings presentation only. The host supplies actual supported/enabled values. */
object CommonSettingRules {
    @JvmStatic fun missingParents(parents:Collection<String>,ready:Predicate<String>):List<String> =
        parents.distinct().filterNot { ready.test(it) }
    @JvmStatic fun parentsReady(parents:Collection<String>,ready:Predicate<String>):Boolean =
        missingParents(parents,ready).isEmpty()
    @JvmStatic fun detail(parts:Collection<String>):String =
        parts.filter { it.isNotBlank() }.distinct().joinToString("\n")
    @JvmStatic fun interactive(ready:Boolean,saving:Boolean,checkedCanDisable:Boolean):Boolean =
        !saving && (ready || checkedCanDisable)

    enum class Availability { UNKNOWN, PARTIAL, SUPPORTED, UNSUPPORTED }
    data class Evaluation(val available:Boolean,val missing:List<String>,val availability:Availability){
        fun ready()=available&&missing.isEmpty()
    }
    @JvmStatic fun evaluate(parents:Collection<String>,availability:Availability,ready:Predicate<String>)=
        Evaluation(availability!=Availability.UNSUPPORTED,missingParents(parents,ready),availability)

    /** Unknown alone is not unsupported. A mixture of known and unknown or divergent targets is partial. */
    @JvmStatic fun aggregate(states:List<Availability>):Availability {
        if(states.isEmpty())return Availability.UNKNOWN
        if(states.all{it==Availability.UNSUPPORTED})return Availability.UNSUPPORTED
        if(states.all{it==Availability.SUPPORTED})return Availability.SUPPORTED
        if(states.any{it!=Availability.UNKNOWN})return Availability.PARTIAL
        return Availability.UNKNOWN
    }
}
