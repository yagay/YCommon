package com.yagay.xhongguo.ui

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import com.yagay.common.CommonSettingsTransactions
import com.yagay.common.SettingsPosition
import com.yagay.common.SettingsTools
import com.yagay.common.SettingsCollections
import java.util.concurrent.Executors
import java.util.function.Consumer

/**
 * Resource-independent native settings shell, using the same category rows,
 * continuous accordion cards, subsection, search and explanation components
 * as Xhongguo. Host owns feature catalog, validation and storage policy.
 * Views and drafts remain alive when navigating between categories.
 */
class CommonCatalogHost @JvmOverloads constructor(
    private val activity:Activity,private val theme:UiTheme,private val local:SharedPreferences,
    icons:IntArray=intArrayOf(android.R.drawable.ic_menu_view,android.R.drawable.ic_menu_manage,android.R.drawable.ic_menu_info_details,android.R.drawable.ic_menu_preferences),
    private val masterKey:String="enabled",
    private val capabilities:com.yagay.common.ModuleCapabilities=com.yagay.common.ModuleCapabilities.all(),
    titles:Array<String> = arrayOf("首页","功能","状态","工具")
) {
    private val shell=theme.column()
    private val body=FrameLayout(activity)
    private val frames=Array(4){CommonSettingsPage.list(theme,4,20,false,true)}
    private val ids=intArrayOf(101,102,103,104)
    private val components=CommonUiComponents(theme)
    private val categories=LinkedHashMap<String,Category>()
    private val groups=LinkedHashMap<String,Group>()
    private val parentGroups=LinkedHashMap<LinearLayout,Group>()
    private val items=LinkedHashMap<String,Item>()
    private val favoriteControls=LinkedHashMap<String,CompoundButton>()
    private val positions=SettingsPosition()
    private val transactions=CommonSettingsTransactions()
    private val committed=LinkedHashMap<String,Any>()
    private var selected=0
    private var page:String?=null
    private var query=""
    private var binding=false
    private var changed:Runnable?=null
    private var dirty=false
    private val bulkRefresh=ArrayList<()->Unit>()
    private val typedDraft=LinkedHashMap<String,Any>()
    private val dependencies=LinkedHashMap<String,List<String>>()
    private val availability=LinkedHashMap<String,com.yagay.common.CommonSettingRules.Availability>()
    private var rememberPosition=false
    private val changedTask=Runnable{if(dirty){dirty=false;changed?.run()}}
    private val intro=theme.column()
    private val masterCard=theme.column()
    private val favorites=theme.column()
    private val featureIndex=theme.column()
    private val indexCard=components.card(featureIndex)
    private val searchResults=theme.column()
    private val search=CommonSearchField.create(theme,"搜索设置","")
    private data class Category(val id:String,val title:String,val summary:String,val icon:String,val view:LinearLayout,val card:LinearLayout)
    private data class Group(val id:String,val title:String,val summary:String,val icon:String,val route:Int,val page:String?,val root:LinearLayout,val header:LinearLayout,val body:LinearLayout)
    private data class Item(val key:String,val title:String,val description:String,val group:Group?,val view:View,val control:CompoundButton?,val field:EditText?)
    private val nav=SharedNavigation.create(activity,theme,ids,icons,titles){show(it)}
    init {
        shell.setBackgroundColor(theme.page)
        shell.addView(body,LinearLayout.LayoutParams(-1,0,1f))
        shell.addView(nav,LinearLayout.LayoutParams(-1,-2))
        frames.forEach{body.addView(it.scroll,FrameLayout.LayoutParams(-1,-1));it.scroll.visibility=View.GONE}
        content(0).addView(intro)
        content(0).addView(masterCard)
        content(0).addView(theme.sectionTitle("常用功能"))
        content(0).addView(favorites)
        content(1).addView(search,LinearLayout.LayoutParams(-1,theme.dp(48)).apply{bottomMargin=theme.dp(8)})
        content(1).addView(featureIndex);content(1).addView(searchResults);searchResults.visibility=View.GONE
        CommonSearchField.observe(search){value->query=value.trim();if(query.isNotEmpty()&&page!=null)openPage(null);renderSearch()}
        CommonSearchField.onSubmit(search){rememberQuery();renderSearch()}
        shell.setOnApplyWindowInsetsListener{view,insets->
            val bars=insets.getInsets(android.view.WindowInsets.Type.systemBars())
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);insets
        }
        SharedNavigation.render(nav,theme,ids[0]);show(0)
    }
    fun homeHeader(title:String,subtitle:String){
        intro.removeAllViews()
        intro.addView(theme.label(title,24,theme.text,true))
        intro.addView(theme.pageSummary(subtitle))
    }
    fun supports(key:String)=capabilities.supports(key)
    fun setDependencies(key:String,parents:List<String>){
        require(key !in parents);dependencies[key]=parents.distinct();refreshRules()
    }
    fun setAvailability(key:String,state:com.yagay.common.CommonSettingRules.Availability){
        availability[key]=state;refreshRules()
    }
    private fun ruleReady(key:String,seen:Set<String> = emptySet()):Boolean {
        if(key in seen||!supports(key)||availability[key]==com.yagay.common.CommonSettingRules.Availability.UNSUPPORTED)return false
        return dependencies[key].orEmpty().all { parent->items[parent]?.control?.isChecked==true&&ruleReady(parent,seen+key) }
    }
    private fun refreshRules(){
        items.values.forEach { item->
            val ready=ruleReady(item.key)
            // Retain checked values and permit disabling even when a parent is off.
            item.control?.let{it.isEnabled=ready||it.isChecked;favoriteControls[item.key]?.isEnabled=it.isEnabled}
            item.field?.isEnabled=ready
            item.view.alpha=if(ready)1f else .65f
        }
        bulkRefresh.forEach{it()}
    }
    fun getView():LinearLayout=shell
    fun content(route:Int):LinearLayout=frames[route.coerceIn(0,3)].content
    fun select(route:Int){val i=route.coerceIn(0,3);if(nav.selectedItemId!=ids[i])nav.selectedItemId=ids[i] else show(i)}
    private fun show(route:Int){
        selected=route
        frames.forEachIndexed{i,frame->frame.scroll.visibility=if(i==route)View.VISIBLE else View.GONE}
        // Do not change selectedItemId inside Material's selection callback.
        if(route==0)refreshFavorites()
    }
    fun back():Boolean{
        if(selected==1&&query.isNotEmpty()){rememberQuery();search.setText("");return true}
        if(selected==1&&page!=null){
            val p=page!!
            if(positions.group(p)!=null){expand(p,null);return true}
            openPage(null);return true
        }
        if(selected!=0){select(0);return true};return false
    }
    fun category(id:String,title:String,summary:String,icon:String){
        require(id.isNotBlank()&&id !in categories)
        val view=theme.column()
        view.addView(components.toolbar(title,{openPage(null)},null))
        view.addView(theme.pageSummary(summary+" · 数字为已选择/可选项"))
        val card=components.card(view)
        content(1).addView(view,LinearLayout.LayoutParams(-1,-2));view.visibility=View.GONE
        categories[id]=Category(id,title,summary,icon,view,card)
        refreshIndex()
    }
    fun pageGroup(pageId:String,title:String,summary:String,icon:String):LinearLayout{
        val c=categories.getValue(pageId)
        return addGroup(1,pageId,c.card,title,summary,icon)
    }
    fun group(route:Int,title:String):LinearLayout{
        // Standalone status/tools groups retain their own page and card.
        val card=components.card(content(route))
        return addGroup(route,null,card,title,"","settings")
    }
    private fun addGroup(route:Int,category:String?,card:LinearLayout,title:String,summary:String,icon:String):LinearLayout{
        val id=(category?:"route:"+route)+":"+title
        require(id !in groups)
        val slot=CommonSettingsSurface.groupSlot(card,theme)
        val header=theme.column();slot.container.addView(header,0)
        val g=Group(id,title,summary,icon,route,category,slot.container,header,slot.body)
        groups[id]=g;parentGroups[slot.body]=g
        slot.body.visibility=View.GONE;renderHeader(g)
        return slot.body
    }
    fun subsection(parent:LinearLayout,title:String,icon:String):LinearLayout{
        val child=SettingsSectionRenderer(theme).create(parent,title,icon,true).body
        parentGroups[parent]?.let{parentGroups[child]=it};return child
    }
    private fun scope(g:Group)=g.page?:"route:"+g.route
    private fun renderHeader(g:Group){
        val open=positions.group(scope(g))==g.id
        g.body.visibility=if(open)View.VISIBLE else View.GONE
        g.header.removeAllViews()
        val count=theme.counter(open).apply{text=counts(items.values.filter{it.group===g})}
        g.header.addView(CommonGroupRenderer.header(theme,CommonGroupDescriptor(g.id,g.title,g.summary,g.icon),open,count){
            val target=frames[g.route].scroll;val root=content(g.route)
            val offset=CommonScrollAnchor.capture(target,root,g.header)
            expand(scope(g),if(open)null else g.id)
            target.post{if(g.header.isAttachedToWindow&&selected==g.route)CommonScrollAnchor.restore(target,root,g.header,offset)}
        })
    }
    private fun expand(scope:String,id:String?){
        positions.setGroup(scope,id)
        groups.values.filter{scope(it)==scope}.forEach(::renderHeader)
    }
    private fun openPage(id:String?){
        if(id!=null&&id !in categories)return
        val scroll=frames[1].scroll
        positions.setOffset(page?:"index",scroll.scrollY)
        page=id
        featureIndex.visibility=if(id==null&&query.isEmpty())View.VISIBLE else View.GONE
        categories.values.forEach{it.view.visibility=if(it.id==id)View.VISIBLE else View.GONE}
        search.visibility=if(id==null)View.VISIBLE else View.GONE
        searchResults.visibility=if(id==null&&query.isNotEmpty())View.VISIBLE else View.GONE
        scroll.post{if(page==id)scroll.scrollTo(0,positions.offset(id?:"index"))}
    }
    private fun counts(values:Collection<Item>):String{
        val toggles=values.filter{supports(it.key)}.mapNotNull{it.control}
        return "${toggles.count{it.isChecked}}/${toggles.size}"
    }
    private fun refreshIndex(){
        indexCard.removeAllViews()
        for(c in categories.values.filter{c->groups.values.any{it.page==c.id&&it.body.childCount>0}}){
            components.divider(indexCard)
            val count=theme.counter().apply{text=counts(items.values.filter{it.group?.page==c.id})}
            indexCard.addView(components.navigationRow(c.title,c.summary,c.icon,count){openPage(c.id)})
        }
    }
    fun toggle(parent:LinearLayout,key:String,title:String,description:String,checked:Boolean):CompoundButton{
        val g=parentGroups[parent]
        val row=CommonSettingsRow(theme,title,key==masterKey,theme.compact,g!=null)
        val button=row.booleanControl(false,title)
        if(!supports(key)){button.isChecked=checked;button.isEnabled=false;return button}
        row.detail(description);row.value("")
        row.infoButton("功能说明"){explain(title,description)}
        button.isChecked=checked
        row.row.setOnClickListener{if(button.isEnabled)button.isChecked=!button.isChecked}
        val target=if(parent===content(0)&&key==masterKey){
            if(masterCard.childCount==0)components.card(masterCard) else masterCard.getChildAt(0) as LinearLayout
        }else parent
        components.divider(target);target.addView(row.row)
        items[key]=Item(key,title,description,g,row.row,button,null);committed[key]=checked
        if(!supports(key)){row.row.visibility=View.GONE;button.isEnabled=false}
        button.setOnCheckedChangeListener{_,value->
            if(!binding){binding=true;try{favoriteControls[key]?.isChecked=value}finally{binding=false};updateCounts();notifyChanged()}
        }
        return button
    }
    @JvmOverloads fun input(parent:LinearLayout,key:String,hint:String,initial:String,
                            validate:java.util.function.Function<String,String>?=null,displayTitle:String=hint):EditText{
        val value=CommonSettingsEditors.input(theme,initial,hint,false)
        if(!supports(key)){value.isEnabled=false;return value}
        val name=displayTitle
        val row=CommonSettingsRow(theme,name,false,theme.compact,true)
        fun update(){row.value(if(value.text.isBlank())"未设置" else "已设置")}
        row.infoButton("功能说明"){explain(name,hint)}
        row.row.setOnClickListener{
            if(!value.isEnabled)return@setOnClickListener
            CommonSettingsEditors.edit(theme,name,value.text.toString(),hint,false,{raw->validate?.apply(raw)?:raw},{next->value.setText(next)})
        }
        update();components.divider(parent);parent.addView(row.row)
        val g=parentGroups[parent];items[key]=Item(key,name,hint,g,row.row,null,value);committed[key]=initial
        if(!supports(key)){row.row.visibility=View.GONE;value.isEnabled=false}
        value.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){update();notifyChanged()}
            override fun afterTextChanged(s:Editable?){}
        })
        return value
    }
    /** Host chooses eligible cleanup flags; never implicitly batch a master or policy. */
    fun bulkActions(parent:LinearLayout,keys:List<String>){
        val eligible=keys.distinct().mapNotNull{key->items[key]?.control?.let{key to it}}.toMap()
        if(eligible.size<3)return
        fun modes()=eligible.filterValues{it.isEnabled}.mapValues{if(it.value.isChecked)2 else 0}
        val controls=CommonBulkActions(theme){action->
            val plan=com.yagay.common.CommonBulkSelection.plan(action,modes(),false)
            if(plan.isEmpty())return@CommonBulkActions
            binding=true
            try{plan.forEach{(key,mode)->eligible[key]?.isChecked=mode!=0;favoriteControls[key]?.isChecked=mode!=0}}finally{binding=false}
            updateCounts();notifyChanged()
        }
        parent.addView(controls.row,0,LinearLayout.LayoutParams(-1,-2))
        bulkRefresh.add{
            val current=modes()
            controls.buttons.forEach{(action,button)->
                button.isEnabled=com.yagay.common.CommonBulkSelection.enabled(action,current,false)
                button.alpha=if(button.isEnabled)1f else .45f
            }
        }
    }
    fun markUnsaved(key:String){committed.remove(key)}
    private fun typed(value:Any)=value is Boolean||value is String||value is Int||value is Long||value is Float&&value.isFinite()
    fun setTypedValue(key:String,value:Any){
        if(!supports(key))return
        require(typed(value))
        if(typedDraft[key]!=value){typedDraft[key]=value;notifyChanged()}
    }
    fun seedTypedValue(key:String,value:Any){if(supports(key)){require(typed(value));typedDraft[key]=value;committed[key]=value}}
    fun action(parent:LinearLayout,title:String,action:Runnable){
        components.divider(parent);parent.addView(components.actionRow(title,"",icon="settings"){action.run()})
    }
    fun footer(title:String,action:Runnable){shell.addView(theme.button(title,true){action.run()},shell.indexOfChild(nav),LinearLayout.LayoutParams(-1,-2))}
    fun rememberPosition(enabled:Boolean){rememberPosition=enabled;if(!enabled)local.edit().remove("catalog_position").apply()}
    private fun savePosition(){
        if(!rememberPosition)return
        if(selected==1)positions.setOffset(page?:"index",frames[1].scroll.scrollY)
        val obj=org.json.JSONObject().put("route",selected).put("page",page?:org.json.JSONObject.NULL)
        val offsets=org.json.JSONObject();positions.offsets().forEach{(k,v)->offsets.put(k,v)}
        val expanded=org.json.JSONObject();positions.groups().forEach{(k,v)->if(v!=null)expanded.put(k,v)}
        obj.put("offsets",offsets).put("groups",expanded)
        local.edit().putString("catalog_position",obj.toString()).apply()
    }
    private fun restorePosition(){
        if(!rememberPosition)return
        runCatching {
            val data=org.json.JSONObject(local.getString("catalog_position","{}")?:"{}")
            val offsets=data.optJSONObject("offsets")
            if(offsets!=null)for(key in listOf("index")+categories.keys)positions.setOffset(key,offsets.optInt(key,0).coerceIn(0,1000000))
            val expanded=data.optJSONObject("groups")
            if(expanded!=null)for(group in groups.values){
                if(group.body.childCount>0&&expanded.optString(scope(group))==group.id)positions.setGroup(scope(group),group.id)
            }
            groups.values.forEach(::renderHeader)
            val target=data.optString("page").takeIf{it in categories&&groups.values.any{g->g.page==it&&g.body.childCount>0}}
            val route=data.optInt("route",0).coerceIn(0,3)
            val targetOffset=positions.offset(target?:"index")
            if(target!=null)openPage(target)
            select(route)
            if(route==1)frames[1].scroll.post{frames[1].scroll.scrollTo(0,targetOffset)}
        }
    }
    fun finishCatalog(){groups.values.forEach{it.root.visibility=if(it.body.childCount>0)View.VISIBLE else View.GONE};updateCounts();refreshFavorites();renderSearch();restorePosition()}
    private fun updateCounts(){groups.values.forEach(::renderHeader);refreshIndex();refreshRules()}
    private fun explain(title:String,description:String){CommonSettingsExplanation.show(theme,title,description+"\n\n配置开启不代表宿主已实际生效。")}
    private fun recent():List<String> = local.getString("common_catalog_recent","").orEmpty().split("\n").filter{it.isNotBlank()}
    private fun rememberQuery(){if(query.isNotBlank())local.edit().putString("common_catalog_recent",SettingsTools.recent(query,recent(),8).joinToString("\n")).apply()}
    private fun renderSearch(){
        if(page!=null)return
        featureIndex.visibility=if(query.isEmpty())View.VISIBLE else View.GONE
        searchResults.visibility=if(query.isEmpty())View.GONE else View.VISIBLE
        searchResults.removeAllViews()
        if(query.isEmpty())return
        val result=items.values.filter{supports(it.key)&&it.group?.page!=null&&SettingsTools.matches(query,listOf(it.title,it.key,it.description,it.group.title,categories[it.group.page]?.title.orEmpty()).joinToString(" "))}
        val entries=result.map{CommonSearchResults.Result(it.key,it.title,categories[it.group!!.page]?.title.orEmpty(),it.group.title)}
        CommonSearchResults.render(theme,searchResults,query,recent(),entries,{text->search.setText(text);search.setSelection(text.length)},
            {local.edit().remove("common_catalog_recent").apply();renderSearch()},{key->items[key]?.let{reveal(it)}})
    }
    private fun reveal(item:Item){
        val g=item.group?:return;val p=g.page?:return
        rememberQuery();(activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.hideSoftInputFromWindow(search.windowToken,0)
        search.setText("");select(1);openPage(p);expand(p,g.id)
        val scroll=frames[1].scroll;val root=content(1)
        CommonViewNavigation.reveal(scroll,root,item.view){selected==1&&page==p}
    }
    private fun savedFavorites():Set<String> = local.getStringSet("common_catalog_favorites",emptySet())?.toSet().orEmpty()
    private fun chooseFavorites(){
        val options=items.values.filter{supports(it.key)&&it.group?.page!=null&&it.control!=null}.map{CommonSettingsPage.Option(it.key,it.title,categories[it.group!!.page]?.title.orEmpty(),it.group.icon)}
        CommonSettingsPage.favorites(theme,options,savedFavorites()){selected->
            val next=SettingsCollections.replaceFavorites(savedFavorites(),options.map{it.key},selected)
            local.edit().putStringSet("common_catalog_favorites",next).apply();refreshFavorites()
        }
    }
    private fun refreshFavorites(){
        favoriteControls.clear();favorites.removeAllViews()
        val card=components.card(favorites)
        val chosen=items.values.filter{supports(it.key)&&it.key in savedFavorites()&&it.control!=null&&it.group?.page!=null}
        chosen.forEach{item->
            val row=CommonSettingsRow(theme,item.title,false,theme.compact,false)
            val mirror=row.booleanControl(false,item.title);mirror.isChecked=item.control!!.isChecked
            row.detail(item.description);row.value("")
            row.infoButton("功能说明"){explain(item.title,item.description)}
            mirror.setOnCheckedChangeListener{_,value->if(!binding)item.control.isChecked=value}
            row.row.setOnClickListener{reveal(item)};favoriteControls[item.key]=mirror;mirror.isEnabled=item.control.isEnabled
            components.divider(card);card.addView(row.row)
        }
        components.divider(card);card.addView(components.actionRow("管理常用功能","选择固定在首页的功能","settings"){chooseFavorites()})
    }
    fun setOnDraftChanged(action:Runnable?){changed=action}
    private fun notifyChanged(){if(changed==null)return;dirty=true;shell.removeCallbacks(changedTask);shell.post(changedTask)}
    fun flushDraft(){shell.removeCallbacks(changedTask);changedTask.run();savePosition()}
    private fun values(booleans:Map<String,CompoundButton>,texts:Map<String,EditText>):Map<String,Any>{
        val result=LinkedHashMap<String,Any>();result.putAll(typedDraft);booleans.forEach{(k,v)->if(supports(k))result[k]=v.isChecked};texts.forEach{(k,v)->if(supports(k))result[k]=v.text.toString()};return result
    }
    private fun write(prefs:SharedPreferences,values:Map<String,Any>):Boolean=com.yagay.common.CommonSettingsStore.writeTyped(prefs,values)
    fun saveDraft(prefs:SharedPreferences,booleans:Map<String,CompoundButton>,texts:Map<String,EditText>):Boolean=write(prefs,values(booleans,texts))
    fun saveDraftAsync(prefs:SharedPreferences,booleans:Map<String,CompoundButton>,texts:Map<String,EditText>,callback:Consumer<Boolean>){
        // Snapshot widgets only on UI thread. Coalesce edits, write only changed keys off the UI thread.
        val next=values(booleans,texts)
        transactions.enqueueResult(next,callback)
        drain(prefs)
    }
    private fun drain(prefs:SharedPreferences){
        val batch=transactions.begin()?:return
        val delta=batch.values.filter{committed[it.key]!=it.value}
        if(delta.isEmpty()){if(transactions.complete(batch))batch.resultCallbacks.forEach{runCatching{it.accept(true)}};drain(prefs);return}
        WRITER.execute{
            val ok=runCatching{write(prefs,delta)}.getOrDefault(false)
            activity.runOnUiThread{
                if(transactions.complete(batch)){
                    if(ok)committed.putAll(delta)
                    batch.resultCallbacks.forEach{runCatching{it.accept(ok)}}
                    drain(prefs)
                }
            }
        }
    }
    companion object {private val WRITER=Executors.newSingleThreadExecutor{r->Thread(r,"Common-settings-write").apply{isDaemon=true}}}
}
