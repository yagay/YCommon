package com.yagay.xhongguo.ui

import android.graphics.Rect
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.yagay.common.BindingRefresh
import com.yagay.common.SettingsTools

/** Shared main-thread binding lifecycle. Eager hosts add unowned bindings;
 * lazy hosts bind to views and discard detached rows before refresh. */
class CommonSettingsBindings {
    private val guard=BindingRefresh()
    private data class Entry(val owner:View?,val action:Runnable)
    private val entries=ArrayList<Entry>()
    val updating get()=guard.updating
    fun clear(){entries.clear()}
    fun add(action:Runnable){entries.add(Entry(null,action))}
    fun put(owner:View,action:Runnable){
        entries.removeAll { it.owner===owner };entries.add(Entry(owner,action))
    }
    fun run(action:Runnable)=guard.run(action)
    fun refresh(root:View?){
        if(root!=null)entries.removeAll { it.owner!=null && !CommonViewNavigation.contains(root,it.owner) }
        val snapshot=entries.toList()
        guard.run { snapshot.forEach { it.action.run() } }
    }
}

/** One search result layout, including recent searches and empty state.
 * The caller supplies matching entries and owns navigation and persistence. */
object CommonSearchResults {
    data class Result(val key:String,val title:String,val category:String,val trail:String)
    @JvmStatic fun render(theme:UiTheme,parent:LinearLayout,query:String,recent:Collection<String>,
                          results:List<Result>,chooseRecent:(String)->Unit,
                          clearRecent:()->Unit,open:(String)->Unit) {
        val components=CommonUiComponents(theme)
        val history=SettingsTools.recent("",recent,8)
        if(query.isBlank()&&history.isNotEmpty()){
            parent.addView(theme.sectionTitle("最近搜索"))
            val card=components.card(parent)
            for(value in history){
                components.divider(card)
                card.addView(components.actionRow(value,click={chooseRecent(value)}))
            }
            components.divider(card)
            card.addView(components.actionRow("清除搜索历史",click=clearRecent))
        }
        parent.addView(theme.sectionTitle(if(results.isEmpty())"没有匹配的设置" else "搜索结果 · "+results.size))
        if(results.isEmpty()){parent.addView(theme.pageSummary("试试功能名称或关键词"));return}
        for((category,items) in results.groupBy { it.category }){
            parent.addView(theme.sectionTitle(category))
            val card=components.card(parent)
            for(item in items){
                components.divider(card)
                card.addView(components.actionRow(item.title,item.trail,click={open(item.key)}))
            }
        }
    }
}

/** Deferred scroll work belongs to the captured scroll tree, never a replacement page. */
object CommonViewNavigation {
    @JvmStatic fun contains(root:View,row:View):Boolean {
        var current:View?=row
        while(current!=null){if(current===root)return true;current=current.parent as? View}
        return false
    }
    @JvmStatic fun offset(scroll:ScrollView,content:LinearLayout,y:Int,valid:()->Boolean,done:()->Unit){
        scroll.post {
            if(!valid()||content.parent!==scroll)return@post
            scroll.scrollTo(0,y.coerceAtLeast(0));done()
        }
    }
    @JvmStatic fun reveal(scroll:ScrollView,content:LinearLayout,row:View?,valid:()->Boolean){
        if(row==null)return
        scroll.post {
            if(!valid()||content.parent!==scroll||!row.isAttachedToWindow||!contains(content,row))return@post
            val rect=Rect();row.getDrawingRect(rect);content.offsetDescendantRectToMyCoords(row,rect)
            if(rect.top<scroll.scrollY)scroll.scrollTo(0,rect.top.coerceAtLeast(0))
            else if(rect.bottom>scroll.scrollY+scroll.height)scroll.scrollTo(0,(rect.bottom-scroll.height).coerceAtLeast(0))
        }
    }
    @JvmStatic fun focus(scroll:ScrollView,content:LinearLayout,row:View?,theme:UiTheme,highlight:Boolean,valid:()->Boolean){
        if(row==null)return
        scroll.post {
            if(!valid()||content.parent!==scroll||!row.isAttachedToWindow||!contains(content,row))return@post
            val rect=Rect();row.getDrawingRect(rect);content.offsetDescendantRectToMyCoords(row,rect)
            scroll.smoothScrollTo(0,(rect.top-theme.dp(8)).coerceAtLeast(0))
            if(highlight){
                val previous=row.background
                val active=theme.clickBackground(theme.accentSoft)
                row.background=active
                row.postDelayed({if(row.background===active)row.background=previous},1700L)
            }
        }
    }
}

/** Standard subsection layout; native item types and visibility stay with hosts. */
object CommonSubsections {
    @JvmStatic fun <T> render(theme:UiTheme,parent:LinearLayout,title:String,icon:String?,expanded:Boolean,
                              items:List<T>,add:(LinearLayout,T)->Unit):View? {
        val block=if(title.isBlank())null else SettingsSectionRenderer(theme).create(parent,title,icon,expanded)
        val target=block?.body?:parent
        items.forEach { add(target,it) }
        return block?.container
    }
}
