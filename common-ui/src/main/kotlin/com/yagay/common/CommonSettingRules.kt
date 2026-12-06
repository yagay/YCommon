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
}
