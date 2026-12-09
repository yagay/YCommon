package com.yagay.xhongguo.ui

import android.view.View
import android.widget.LinearLayout

/** Shared dashboard primitives; intentionally no host-specific resource lookups. */
open class CommonDashboardCards(val theme: UiTheme, private val hostContainer: LinearLayout) {
    private val t get() = theme
    private val ctx get() = t.context
    fun heading(text: String) { hostContainer.addView(t.sectionTitle(text)) }
    fun card():LinearLayout=CommonUiComponents(t).card(hostContainer)
    fun hero(): LinearLayout = t.column().apply {
        t.applyCardSurface(this)
        setPadding(t.dp(12), t.dp(12), t.dp(12), t.dp(12))
        hostContainer.addView(this, LinearLayout.LayoutParams(-1, -2))
    }
    fun clientHeader(group: LinearLayout, name: String, status: String, tint: Int) {
        val row = t.row().apply {
            setPadding(t.dp(14), t.dp(14), t.dp(14), t.dp(8))
            val icon = UiIcon(ctx, "play", t.accent).apply { background = t.shape(t.accentSoft, 12) }
            addView(icon, LinearLayout.LayoutParams(t.dp(38), t.dp(38)).apply { marginEnd = t.dp(10) })
            addView(t.label(name, 17, t.text, true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(t.pill(status, tint))
        }
        group.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
    /** Shared full client summary, reused by Home and Status. */
    fun clientSummary(group:LinearLayout,name:String,packageName:String,installed:Boolean,version:String,compatibility:String,status:String,connected:Boolean,observed:Boolean){
        clientSummary(group,name,packageName,installed,version,compatibility,status,connected,observed,true)
    }
    fun clientSummary(group:LinearLayout,name:String,packageName:String,installed:Boolean,version:String,compatibility:String,status:String,connected:Boolean,observed:Boolean,showConnection:Boolean){
        val block=t.column().apply {
            setPadding(t.dp(t.metrics.horizontalInset),t.dp(t.metrics.rowVertical),t.dp(t.metrics.horizontalInset),t.dp(t.metrics.rowVertical))
        }
        group.addView(block,LinearLayout.LayoutParams(-1,-2).apply{setMargins(0,t.dp(4),0,t.dp(4))})
        val row=t.row()
        row.addView(t.label(name,15,t.text,true),LinearLayout.LayoutParams(0,-2,1f))
        row.addView(t.pill(if(!installed)"未安装／无法读取" else if(observed)"已观察" else "待验证",if(observed&&installed)t.success else if(installed)t.warning else t.secondary))
        block.addView(row)
        if(installed){
            block.addView(t.label("当前版本 "+version,13,t.text).apply{setPadding(0,t.dp(7),0,0)})
            block.addView(t.label(compatibility,12,t.secondary))
        }
        block.addView(t.label(packageName,12,t.secondary).apply{setPadding(0,t.dp(3),0,0)})
        if(showConnection)block.addView(t.label(if(connected)status else "LSPosed 未连接",12,t.secondary))
    }
    /** Same action row and separators for the module tools and status pages. */
    fun action(group:LinearLayout,title:String,summary:String,icon:String,danger:Boolean,action:Runnable?){
        line(group,title,summary,icon,danger,action?.let { task->{task.run()} })
    }
    fun section(title:String):LinearLayout { heading(title);return card() }
    enum class Tone { SUCCESS, WARNING, DANGER, NEUTRAL }
    data class Metric(val title:String,val count:Int,val tone:Tone)
    private fun toneColor(tone:Tone):Int=when(tone){
        Tone.SUCCESS->t.success;Tone.WARNING->t.warning;Tone.DANGER->t.danger;Tone.NEUTRAL->t.secondary
    }
    /** Xhongguo's compact two-column metrics; stack at narrow width or large font. */
    fun metrics(group:LinearLayout,values:List<Metric>,note:String){
        if(note.isNotBlank())group.addView(t.pageSummary(note))
        for(pair in values.chunked(if(t.metricsStacked)1 else 2)){
            val row=t.row()
            for(metric in pair){
                val tile=t.row().apply{
                    setPadding(t.dp(12),t.dp(6),t.dp(12),t.dp(6))
                    addView(t.label(metric.title,12,t.secondary),LinearLayout.LayoutParams(0,-2,1f))
                    addView(t.label(metric.count.coerceAtLeast(0).toString(),16,toneColor(metric.tone),true))
                }
                row.addView(tile,LinearLayout.LayoutParams(0,-2,1f))
            }
            if(pair.size==1&&!t.metricsStacked)row.addView(View(ctx),LinearLayout.LayoutParams(0,0,1f))
            group.addView(row,LinearLayout.LayoutParams(-1,-2))
        }
    }
    /** Explicit labels retain their meaning; unknown/config-only counts are never reported as registered. */
    fun statusCounts(group:LinearLayout,counts:Map<String,Int>,note:String){
        metrics(group,counts.map{(label,count)->Metric(label,count,when(label){
            "已注册","已观察","有操作证据","已观察模块操作","已注册，尚未触发"->Tone.SUCCESS
            "部分支持","异常","已隔离","已触发，未记录改变","异常，未记录改变"->Tone.WARNING
            "不支持","注册失败","未匹配或注册失败"->Tone.DANGER
            else->Tone.NEUTRAL
        })},note)
    }
    data class EvidenceGroup(val title:String,val entries:List<CommonDetailDialogs.Detail>)
    class EvidenceExpansion {
        var expanded:String?=null
        internal var last:List<EvidenceGroup>?=null
        internal var target:java.lang.ref.WeakReference<LinearLayout>?=null
    }
    private val expansion=EvidenceExpansion()
    /** Preserve selected group and avoid rebuilding an unchanged evidence snapshot. */
    fun evidenceGroups(group:LinearLayout,groups:List<EvidenceGroup>){
        evidenceGroups(group,groups,expansion)
    }
    fun evidenceGroups(group:LinearLayout,groups:List<EvidenceGroup>,state:EvidenceExpansion){
        if(state.target?.get()===group&&state.last==groups)return
        state.target=java.lang.ref.WeakReference(group);state.last=groups.map{it.copy(entries=it.entries.toList())}
        if(groups.none{it.title==state.expanded})state.expanded=null
        val ui=CommonUiComponents(t)
        fun render(){
            group.removeAllViews()
            groups.forEach{g->
                val open=state.expanded==g.title
                ui.divider(group)
                group.addView(ui.groupRow(g.title,"status",open,t.label(g.entries.size.toString(),12,t.secondary),""){
                    state.expanded=if(open)null else g.title;render()
                })
                if(open){
                    val body=ui.expandedBody(group)
                    if(g.entries.isEmpty())body.addView(t.pageSummary("暂无运行证据"))
                    else g.entries.forEach{evidence(body,it.title,it.group+" · "+it.description)}
                }
            }
        }
        render()
    }
    private fun divider(group: LinearLayout) {
        CommonUiComponents(t).divider(group)
    }
    fun line(group: LinearLayout, name: String, desc: String, icon: String, danger:Boolean=false, action: (() -> Unit)? = null) {
        divider(group)
        val row=CommonUiComponents(t).actionRow(name,desc,icon,danger=danger,click=action)
        group.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
    fun buttons(left: String, leftAction: () -> Unit, right: String, rightAction: () -> Unit, primary: Boolean = true) {
        val row = t.row()
        row.addView(t.button(left, primary, leftAction), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = t.dp(5) })
        row.addView(t.button(right, false, rightAction), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = t.dp(5) })
        hostContainer.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = t.dp(10) })
    }
    fun note(value:String) { hostContainer.addView(t.pageSummary(value)) }
    fun quiet(value:String,icon:String,action:()->Unit) { hostContainer.addView(t.quietAction(value,icon,action)) }
    fun quickActions(actions:List<Triple<String,String,()->Unit>>) {
        val main=actions.firstOrNull() ?: return
        hostContainer.addView(t.button(main.first,true,main.third),LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=t.dp(t.cardGap) })
        val secondary=actions.drop(1)
        if(secondary.isNotEmpty()) {
            val group=card()
            secondary.forEach { (title,icon,action)->line(group,title,"",icon,action=action) }
        }
    }
    fun evidence(group: LinearLayout, name: String, desc: String) {
        divider(group)
        val observed = desc.startsWith("已观察")
        val row = CommonUiComponents(t).listRow(interactive=false).apply {
            addView(View(ctx).apply { background = t.shape(if (observed) t.success else t.secondary, 50) },
                LinearLayout.LayoutParams(t.dp(8), t.dp(8)).apply { marginEnd = t.dp(10) })
            val labels = CommonUiComponents(t).labels(name,desc,true)
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        }
        group.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
}
