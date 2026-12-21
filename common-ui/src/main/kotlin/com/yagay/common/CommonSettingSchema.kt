package com.yagay.common

/** A portable typed, allowlisted settings model. All keys/defaults/validators are provided by the consumer. */
class CommonSettingSchema(specifications:Collection<Spec>) {
    enum class Type { BOOLEAN,INTEGER,LONG,FLOAT,STRING }
    data class Spec(val key:String,val type:Type,val defaultValue:Any,val valid:(Any)->Boolean={true})
    private val specs=specifications.associateBy{it.key}
    init { require(specs.size==specifications.size);require(specs.values.all{it.key.isNotBlank()&&matches(it,it.defaultValue)}) }
    private fun matches(spec:Spec,value:Any):Boolean {
        val typeOk=when(spec.type){Type.BOOLEAN->value is Boolean;Type.INTEGER->value is Int;Type.LONG->value is Long;Type.FLOAT->value is Float&&value.isFinite();Type.STRING->value is String}
        return typeOk&&spec.valid(value)
    }
    fun defaults():Map<String,Any> = specs.mapValues{it.value.defaultValue}
    fun validate(input:Map<String,*>):Map<String,Any> {
        val result=linkedMapOf<String,Any>()
        for((key,value) in input){val spec=specs[key]?:continue;require(value!=null&&matches(spec,value)){"Invalid setting: "+key};result[key]=value}
        return result
    }
    fun known(key:String)=key in specs
}
