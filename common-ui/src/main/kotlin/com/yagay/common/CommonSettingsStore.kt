package com.yagay.common

import android.content.SharedPreferences

/** Typed configuration port. Unknown app state is untouched. */
object CommonSettingsStore {
    @JvmStatic fun snapshot(prefs:SharedPreferences,schema:CommonSettingSchema):Map<String,Any> {
        val result=LinkedHashMap(schema.defaults())
        val all=prefs.all
        for(key in result.keys.toList()){
            val raw=all[key]?:continue
            runCatching{schema.validate(mapOf(key to raw))[key]}.getOrNull()?.let{result[key]=it}
        }
        return result
    }
    @JvmStatic fun apply(prefs:SharedPreferences,schema:CommonSettingSchema,values:Map<String,*>):Boolean {
        val validated=schema.validate(values)
        val edit=prefs.edit()
        for((key,value) in validated)when(value){
            is Boolean->edit.putBoolean(key,value)
            is Int->edit.putInt(key,value)
            is Long->edit.putLong(key,value)
            is Float->edit.putFloat(key,value)
            is String->edit.putString(key,value)
            else->error("Unsupported setting type")
        }
        return edit.commit()
    }
    @JvmStatic fun reset(prefs:SharedPreferences,schema:CommonSettingSchema)=apply(prefs,schema,schema.defaults())
}
