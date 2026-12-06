package com.yagay.xhongguo.ui

import android.app.Activity
import android.content.SharedPreferences
import android.view.View
import android.widget.*

/** Catalog-style settings host. Keeps draft controls alive across all four routes.
 * Applications supply only settings keys, descriptions, groups, callbacks and preference storage. */
class CommonCatalogHost(private val activity:Activity,private val theme:UiTheme,private val local:SharedPreferences) {
    private val shell=theme.column()
    private val body=FrameLayout(activity)
    private val frames=Array(4){CommonSettingsPage.list(theme,12,16,true,false)}
    private val ids=intArrayOf(101,102,103,104)
    private val groups=LinkedHashMap<LinearLayout,Group>()
    private val items=LinkedHashMap<String,Item>()
    private var selected=0
    private var query=""
    private var opened:Group?=null
    private val favorites=theme.column()
    private val search=CommonSearchField.create(theme,"搜索功能、说明","")
    private data class Group(val name:String,val route:Int,val root:LinearLayout,val header:TextView,val body:LinearLayout)
    private data class Item(val key:String,val title:String,val description:String,val group:Group?,val view:View)
    private val nav=SharedNavigation.create(activity,theme,ids,intArrayOf(android.R.drawable.ic_menu_view,android.R.drawable.ic_menu_manage,android.R.drawable.ic_menu_info_details,android.R.drawable.ic_menu_preferences)){show(it)}
    init {
        shell.setBackgroundColor(theme.page)
        shell.addView(body,LinearLayout.LayoutParams(-1,0,1f))
        shell.addView(nav,LinearLayout.LayoutParams(-1,-2))
        frames.forEach { body.addView(it.scroll,FrameLayout.LayoutParams(-1,-1));it.scroll.visibility=View.GONE }
        content(0).addView(theme.button("搜索功能",false){select(1);search.requestFocus()})
        content(0).addView(theme.button("管理常用功能",false){chooseFavorites()})
        content(0).addView(favorites)
        content(1).addView(search,LinearLayout.LayoutParams(-1,theme.dp(48)))
        CommonSearchField.observe(search){query=it.trim();filter()}
        CommonSearchField.onSubmit(search){filter()}
        shell.setOnApplyWindowInsetsListener { view,insets ->
            val bars=insets.getInsets(android.view.WindowInsets.Type.systemBars())
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);insets
        }
        SharedNavigation.render(nav,theme,ids[0])
        show(0)
    }
    fun getView():LinearLayout=shell
    fun content(route:Int):LinearLayout=frames[route.coerceIn(0,3)].content
    fun select(route:Int){val index=route.coerceIn(0,3);if(nav.selectedItemId!=ids[index])nav.selectedItemId=ids[index] else show(index)}
    private fun show(route:Int){
        selected=route
        frames.forEachIndexed { i,frame->frame.scroll.visibility=if(i==route)View.VISIBLE else View.GONE }
        // The Material selection callback runs before checked state settles. Do not select again here.
        if(route==0)refreshFavorites()
    }
    fun back():Boolean{
        if(selected==1&&query.isNotEmpty()){search.setText("");return true}
        if(selected==1&&opened!=null){expand(null);return true}
        if(selected!=0){select(0);return true}
        return false
    }
    fun group(route:Int,title:String):LinearLayout{
        val parent=content(route)
        val slot=CommonSettingsSurface.groupSlot(parent,theme)
        val header=theme.button(title,false){groups[slot.body]?.let { expand(if(opened===it)null else it) }}
        slot.container.addView(header,0)
        val g=Group(title,route,slot.container,header,slot.body)
        groups[slot.body]=g;slot.body.visibility=View.GONE
        return slot.body
    }
    private fun expand(group:Group?){
        opened=group
        for(g in groups.values)g.body.visibility=if(g===group||(query.isNotEmpty()&&g.route==1))View.VISIBLE else View.GONE
    }
    fun toggle(parent:LinearLayout,key:String,title:String,description:String,checked:Boolean):CompoundButton{
        val row=CommonSettingsRow(theme,title,key=="enabled",theme.compact,false)
        val button=row.booleanControl(false,title)
        button.isChecked=checked
        row.detail(description);row.value("")
        row.infoButton("功能说明"){explain(title,description)}
        parent.addView(row.row)
        items[key]=Item(key,title,description,groups[parent],row.row)
        return button
    }
    fun input(parent:LinearLayout,key:String,hint:String,initial:String):EditText{
        val field=CommonSettingsEditors.input(theme,initial,hint,false)
        field.background=theme.outlinedClick(theme.surface,theme.controlOutline,theme.controlRadius)
        field.setPadding(theme.dp(12),theme.dp(8),theme.dp(12),theme.dp(8))
        parent.addView(field,LinearLayout.LayoutParams(-1,-2))
        items[key]=Item(key,hint,hint,groups[parent],field)
        return field
    }
    fun action(parent:LinearLayout,title:String,action:Runnable){parent.addView(theme.button(title,false){action.run()})}
    fun footer(title:String,action:Runnable){
        shell.addView(theme.button(title,true){action.run()},shell.indexOfChild(nav),LinearLayout.LayoutParams(-1,-2))
    }
    fun finishCatalog(){refreshFavorites();filter()}
    fun saveDraft(prefs:SharedPreferences,booleans:Map<String,CompoundButton>,texts:Map<String,EditText>):Boolean{
        val edit=prefs.edit()
        booleans.forEach{(key,view)->edit.putBoolean(key,view.isChecked)}
        texts.forEach{(key,view)->edit.putString(key,view.text.toString())}
        return edit.commit()
    }
    private fun explain(title:String,description:String){
        UiDialogs.show(android.app.AlertDialog.Builder(theme.dialogContext()).setTitle(title).setMessage(description+"\n\n配置开启不代表宿主已实际生效。").setPositiveButton("关闭",null),theme)
    }
    private fun filter(){
        val q=query.lowercase(java.util.Locale.ROOT)
        for(item in items.values)if(item.group?.route==1)item.view.visibility=
            if(q.isEmpty()||listOf(item.key,item.title,item.description,item.group.name).any{it.lowercase(java.util.Locale.ROOT).contains(q)})View.VISIBLE else View.GONE
        for(g in groups.values)if(g.route==1){
            g.root.visibility=if(q.isEmpty()||items.values.any{it.group===g&&it.view.visibility==View.VISIBLE})View.VISIBLE else View.GONE
        }
        expand(opened)
    }
    private fun savedFavorites():Set<String> = local.getStringSet("common_catalog_favorites",emptySet())?.toSet().orEmpty()
    private fun chooseFavorites(){
        val options=items.values.filter{it.group?.route==1}.map{CommonSettingsPage.Option(it.key,it.title,it.group!!.name,"settings")}
        CommonSettingsPage.favorites(theme,options,savedFavorites()){local.edit().putStringSet("common_catalog_favorites",it.toSet()).apply();refreshFavorites()}
    }
    private fun refreshFavorites(){
        favorites.removeAllViews()
        val chosen=items.values.filter{it.key in savedFavorites()&&it.group?.route==1}
        if(chosen.isEmpty())favorites.addView(theme.pageSummary("暂无常用功能，可在管理常用功能中添加"))
        else chosen.forEach{item->favorites.addView(theme.button(item.title,false){
            search.setText("");select(1);expand(item.group);item.view.post{frames[1].scroll.smoothScrollTo(0,item.group!!.root.top+item.view.top)}
        })}
    }
}
