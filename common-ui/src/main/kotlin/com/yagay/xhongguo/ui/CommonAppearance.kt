package com.yagay.xhongguo.ui

import android.content.SharedPreferences
import java.util.function.Consumer

/** One appearance policy/editor; consumers decide where the rows are placed and when to rebuild. */
object CommonAppearance {
    data class Row(val key:String,val title:String,val icon:String,val value:String,val run:Runnable)
    @JvmStatic fun rows(theme:UiTheme,prefs:SharedPreferences,changed:Runnable,failed:Runnable):List<Row>{
        val themes=arrayOf("跟随系统","浅色","深色","纯黑")
        val density=arrayOf("标准","紧凑")
        fun set(key:String,value:Int){if(prefs.edit().putInt(key,value).commit())changed.run() else failed.run()}
        return listOf(
            Row("action_theme","主题","display",themes[theme.mode.coerceIn(0,3)],Runnable{
                CommonSettingsEditors.choices(theme,"主题",themes,theme.mode.coerceIn(0,3)){set("ui_theme",it)}
            }),
            Row("action_density","界面密度","tune",density[if(theme.compact)1 else 0],Runnable{
                CommonSettingsEditors.choices(theme,"界面密度",density,if(theme.compact)1 else 0){set("ui_density",it)}
            }),
            Row("action_color","主题颜色","display",UiPalette.choice(theme.paletteId).name,Runnable{
                CommonPaletteEditor.choose(theme,"主题颜色",theme.paletteId){id->
                    if(id==UiPalette.CUSTOM)CommonPaletteEditor.custom(theme,theme.customRgb){rgb,done->
                        if(prefs.edit().putInt("ui_color",id).putInt("ui_custom_rgb",rgb).commit()){done();changed.run()}else failed.run()
                    }else set("ui_color",id)
                }
            }),
            Row("action_reset_appearance","恢复默认外观","refresh","",Runnable{
                CommonSettingsPage.confirm(theme,"恢复默认外观","恢复主题、密度及颜色，不改变功能配置。","恢复"){
                    if(prefs.edit().remove("ui_theme").remove("ui_density").remove("ui_color").remove("ui_custom_rgb").commit())changed.run()else failed.run()
                }
            })
        )
    }
}
