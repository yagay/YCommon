package com.yagay.xhongguo.ui

import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.TextView
import android.view.View

/** Full reusable status and tools templates based on the Xhongguo/YToutiao dashboard.
 * Consumers supply factual state, available operations and callbacks. No Hook or host policy. */
object CommonDashboardPages {
    data class Action(val title:String,val summary:String,val icon:String,val danger:Boolean,val run:Runnable?)
    data class Section(val title:String,val rows:List<Action>)
    data class HomeSlots(val masterRow:LinearLayout,val statusLabel:TextView,val client:LinearLayout,val saveLabel:TextView,val footer:LinearLayout)
    /** Exact shared home structure. Client status, master setting and updater are supplied by the consumer. */
    fun home(cards:CommonDashboardCards,name:String,version:String,icon:Int,status:String,tone:Int,
        referenceTitle:String,reference:String,viewStatus:Runnable,shortcuts:List<Action>,footerAction:Action?):HomeSlots{
        val theme=cards.theme
        val hero=cards.hero()
        val row=theme.row()
        if(icon!=0)row.addView(ImageView(theme.context).apply{setImageResource(icon);scaleType=ImageView.ScaleType.FIT_CENTER;contentDescription=name},
            LinearLayout.LayoutParams(theme.dp(48),theme.dp(48)).apply{marginEnd=theme.dp(14)})
        val identity=theme.column()
        identity.addView(theme.label(name,20,theme.text,true))
        identity.addView(theme.label(version,12,theme.secondary))
        row.addView(identity,LinearLayout.LayoutParams(0,-2,1f));hero.addView(row,LinearLayout.LayoutParams(-1,-2))
        val statusLabel=theme.pill(status,tone)
        hero.addView(theme.row().apply{setPadding(0,theme.dp(13),0,0);addView(statusLabel)})
        val saveLabel=theme.label("",12,theme.secondary).apply{visibility=View.GONE};hero.addView(saveLabel)
        cards.heading("运行概况")
        val overview=cards.card();val client=theme.column();overview.addView(client)
        cards.line(overview,referenceTitle,reference,"status")
        cards.line(overview,"查看运行状态","Hook 与功能可用性检测","status",action={viewStatus.run()})
        cards.heading("快捷操作")
        cards.quickActions(shortcuts.mapNotNull{a->a.run?.let{Triple(a.title,a.icon,{it.run()})}})
        val footer=cards.card()
        footerAction?.let{cards.action(footer,it.title,it.summary,it.icon,it.danger,it.run)}
        return HomeSlots(row,statusLabel,client,saveLabel,footer)
    }
    data class DeviceSlots(val root:CommonSettingsRow)
    data class ClientSlots(val client:LinearLayout,val counts:LinearLayout,val group:LinearLayout)
    /** Separate per-client section creation also supports modules with several host packages. */
    fun statusDevice(cards:CommonDashboardCards,rootStatus:String,checkRoot:Runnable,moduleVersion:String,referenceTitle:String,
        reference:String,note:String):DeviceSlots{
        cards.note("展示最近运行证据，不代表进程此刻仍在线。")
        val device=cards.section("设备与模块")
        val root=CommonSettingsRow(cards.theme,"Root 权限",false,cards.theme.compact,false)
        root.value(rootStatus);root.row.setOnClickListener{checkRoot.run()};device.addView(root.row)
        cards.action(device,"模块版本",moduleVersion,"file",false,null)
        cards.action(device,referenceTitle,reference,"status",false,null)
        cards.action(device,"验证说明",note,"file",false,null)
        return DeviceSlots(root)
    }
    fun statusClient(cards:CommonDashboardCards,details:List<Action>):ClientSlots{
        val group=cards.section("客户端运行状态")
        val client=cards.theme.column();group.addView(client)
        val counts=cards.theme.column();group.addView(counts)
        details.forEach{cards.action(group,it.title,it.summary,it.icon,it.danger,it.run)}
        return ClientSlots(client,counts,group)
    }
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
        val root=statusDevice(cards,rootStatus,checkRoot,moduleVersion,"参考适配版本",reference,note).root
        val (client,counts)=statusClient(cards,details)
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
