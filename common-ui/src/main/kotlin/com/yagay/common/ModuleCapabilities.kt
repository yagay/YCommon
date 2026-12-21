package com.yagay.common

/** Host-declared capabilities; never infer support from a package name or the existence of a UI row. */
class ModuleCapabilities private constructor(private val allowed:Set<String>?) {
    fun supports(key:String):Boolean=key.isNotBlank()&&(allowed==null||key in allowed)
    fun supported(keys:Collection<String>):List<String> = keys.filter(::supports)
    companion object {
        @JvmStatic fun all()=ModuleCapabilities(null)
        @JvmStatic fun only(keys:Collection<String>):ModuleCapabilities {
            require(keys.all{it.isNotBlank()});return ModuleCapabilities(keys.toSet())
        }
    }
}
