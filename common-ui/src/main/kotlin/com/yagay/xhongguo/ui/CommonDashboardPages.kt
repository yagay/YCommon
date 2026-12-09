package com.yagay.xhongguo.ui

import android.widget.LinearLayout

/** Full reusable status and tools templates based on the Xhongguo/YToutiao dashboard.
 * Consumers supply factual state, available operations and callbacks. No Hook or host policy. */
object CommonDashboardPages {
    data class Action(val title:String,val summary:String,val icon:String,val danger:Boolean,val run:Runnable?)
    data class Section(val title:String,val rows:List<Action>)
    data class StatusSlots(val cards:CommonDashboardCards,val client:LinearLayout,val counts:LinearLayout,val evidence:LinearLayout,
        val root:CommonSettingsRow)
    /** Consumer-owned actions in a stable cross-module order. Optional actions stay absent. */
    @JvmStatic fun standardTools(theme:UiTheme,content:LinearLayout,versionTitle:String,version:List<Action>,
        config:List<Action>,diagnostic:List<Action>,support:List<Action>,process:List<Action>,appearance:List<Action>){
        tools(theme,content,listOf(Section(versionTitle,version),Section("配置管理",config),
            Section("诊断工具",diagnostic),Section("关于与支持",support),Section("进程管理",process),
            Section("模块外观",appearance)))
    }
    @JvmStatic fun status(theme:UiTheme,content:LinearLayout,rootStatus:String,checkRoot:Runnable,
        moduleVersion:String,reference:String,note:String,details:List<Action>,diagnostics:List<Action>):StatusSlots{
        content.removeAllViews()
        val cards=CommonDashboardCards(theme,content)
        cards.note("展示最近运行证据，不代表进程此刻仍在线。")
        val device=cards.section("设备与模块")
        val root=CommonSettingsRow(theme,"Root 权限",false,theme.compact,false)
        root.value(rootStatus);root.row.setOnClickListener{checkRoot.run()};device.addView(root.row)
        cards.action(device,"模块版本",moduleVersion,"file",false,null)
        cards.action(device,"参考适配版本",reference,"status",false,null)
        cards.action(device,"验证说明",note,"file",false,null)
        val group=cards.section("客户端运行状态")
        val client=theme.column();group.addView(client)
        val counts=theme.column();group.addView(counts)
        details.forEach{cards.action(group,it.title,it.summary,it.icon,it.danger,it.run)}
        val evidence=cards.section("最近运行证据")
        if(diagnostics.isNotEmpty()){
            val diagnostic=cards.section("诊断")
            diagnostics.forEach{cards.action(diagnostic,it.title,it.summary,it.icon,it.danger,it.run)}
        }
        return StatusSlots(cards,client,counts,evidence,root)
    }
    @JvmStatic fun tools(theme:UiTheme,content:LinearLayout,sections:List<Section>){
        content.removeAllViews()
        val cards=CommonDashboardCards(theme,content)
        sections.filter{it.rows.isNotEmpty()}.forEach{section->
            val group=cards.section(section.title)
            section.rows.forEach{cards.action(group,it.title,it.summary,it.icon,it.danger,it.run)}
        }
    }
}
