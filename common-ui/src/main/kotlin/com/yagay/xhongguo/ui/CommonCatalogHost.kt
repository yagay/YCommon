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
import com.yagay.common.SettingsWriter
import java.util.concurrent.Callable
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
    private var editRevision=0L
    private var validatingRevision=0L
    private var disposed=false
    private val searchIndex=CatalogSearchIndex()
    private var searchIndexDirty=true
    private val deferredSearch=Runnable{if(!disposed)renderSearch()}
    private val bulkRefresh=ArrayList<()->Unit>()
    private val typedDraft=LinkedHashMap<String,Any>()
    private val dependencies=LinkedHashMap<String,List<String>>()
    private val availability=LinkedHashMap<String,com.yagay.common.CommonSettingRules.Availability>()
    private var rememberPosition=false
    private val changedTask=Runnable{if(dirty){dirty=false;changed?.run()}}
    private var editingEnabled=true
    private var readOnlyReason=""
    private val requiresEditing=HashSet<String>()
    private var compactDashboard = false
    private var dashboard = false
    private var externalFeature: View? = null
    private var externalFeatureBack: (() -> Boolean)? = null
    private var externalFeatureRoot = true
    private var routeListener: ((Int) -> Unit)? = null
    private var searching = false
    private var dashboardTitle = ""
    private var heroSwitch: LinearLayout? = null
    private val toolbar = theme.column()
    private val featureFavorites = theme.column()
    private val categorySections = LinkedHashMap<String, String>()
    private val categoryParents = LinkedHashMap<String, String>()
    private val childCards = LinkedHashMap<String, LinearLayout>()
    private val rowBindings = LinkedHashMap<String, CommonSettingsRow>()
    private val favoriteRows = LinkedHashMap<String, CommonSettingsRow>()
    private val aliases = LinkedHashMap<String, String>()
    private val valueFormatters = LinkedHashMap<String, (String) -> String>()
    fun valueFormatter(key: String, formatter: (String) -> String) {
        valueFormatters[key] = formatter
        items[key]?.field?.let { rowBindings[key]?.value(formatter(it.text.toString())) }
    }
    private val metadata = LinkedHashMap<String, String>()
    private val actions = LinkedHashMap<String, () -> Unit>()
    private val managed = LinkedHashMap<String, (Any) -> String>()
    private var defaultFavorites: Set<String> = emptySet()
    private var saving = false
    private var saveFailure = false
    private var retrySave: Runnable? = null
    @Volatile private var writeGuard: (() -> Boolean)? = null
    fun setWriteGuard(guard: () -> Boolean) { writeGuard = guard }
    fun onRetrySave(action: Runnable) { retrySave = action; showSaveState() }
    private var saveLabel: TextView? = null
    private var saveBanner: TextView? = null
    private var resetAction: ((String) -> Unit)? = null
    private val evidenceNotes=LinkedHashMap<String,String>()
    private var statusLabel:TextView?=null
    private var statusCard:LinearLayout?=null
    private var detailedClient:DashboardClient?=null
    private var dashboardRefresh:Runnable?=null
    private var updateRow:LinearLayout?=null
    private var updateAction:Runnable?=null
    data class DashboardClient(val name:String,val packageName:String,val installed:Boolean,val version:String,val compatibility:String)
    private val directGroups=HashSet<String>()
    private val groupCounters=LinkedHashMap<String,TextView>()
    private val categoryCounters=LinkedHashMap<String,TextView>()
    private var catalogReady=false
    private val cleanupKeys=HashSet<String>()
    private var listCheckboxKeys:Set<String>?=null
    private val parentMasterKeys=HashSet<String>()
    fun parentMasterKeys(keys:Collection<String>){require(items.isEmpty());parentMasterKeys.addAll(keys)}
    private val summaries=LinkedHashMap<String,String>()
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
        CommonSearchField.observe(search){value->query=value.trim();if(query.isNotEmpty()&&page!=null)openPage(null);shell.removeCallbacks(deferredSearch);shell.postDelayed(deferredSearch,120)}
        CommonSearchField.onSubmit(search){shell.removeCallbacks(deferredSearch);rememberQuery();renderSearch()}
        shell.setOnApplyWindowInsetsListener{view,insets->
            val bars=insets.getInsets(android.view.WindowInsets.Type.systemBars())
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);insets
        }
        SharedNavigation.render(nav,theme,ids[0]);show(0)
    }
    /** Opt-in to the standalone dashboard + separate feature tree used by Xhongguo.
     * Call before registering any settings. Keeps the original catalog layout available. */
    fun useDashboardLayout(title:String){
        require(items.isEmpty()&&categories.isEmpty()&&!dashboard)
        dashboard=true;dashboardTitle=title
        shell.addView(toolbar,0,LinearLayout.LayoutParams(-1,-2))
        saveBanner=theme.pageSummary("").apply{visibility=View.GONE}
        shell.addView(saveBanner,1,LinearLayout.LayoutParams(-1,-2))
        // Shared standalone window policy; floating host panels never use this route.
        CommonSystemBars.bind(activity.window,shell,theme.page,theme.dark,nav,SharedNavigation.backgroundColor(theme))
        content(0).removeAllViews()
        content(0).addView(intro)
        content(0).addView(masterCard)
        content(1).removeView(search)
        content(1).addView(featureFavorites,0)
        featureFavorites.addView(theme.sectionTitle("常用功能"))
        (favorites.parent as? LinearLayout)?.removeView(favorites)
        featureFavorites.addView(favorites)
        search.visibility=View.GONE
        updateToolbar()
    }
    /** Optional dedicated feature renderer for consumers migrating only dashboard routes.
     * Own navigation/insets in this shell; feature view owns its toolbar, scroll and back stack.
     * Existing catalog consumers keep their original route behavior. */
    fun attachExternalFeature(view: View, back: () -> Boolean) {
        require(dashboard && externalFeature == null && categories.isEmpty())
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        externalFeature = view; externalFeatureBack = back
        body.addView(view, FrameLayout.LayoutParams(-1, -1)); view.visibility = if (selected == 1) View.VISIBLE else View.GONE
        frames[1].scroll.visibility = View.GONE
        updateToolbar()
    }
    /** Explicit refresh after Activity resume/focus, in addition to root attachment. */
    fun refreshSystemBars() { if (dashboard) CommonSystemBars.refresh(activity.window,shell,theme.page,theme.dark) }
    /** Update installed host data without replacing the dashboard or losing scroll. */
    fun updateDashboardClient(client: DashboardClient, status: String, connected: Boolean, observed: Boolean) {
        detailedClient = client
        updateDashboardStatus(client.name, status, connected, observed)
    }
    fun externalFeatureRoot(root: Boolean) { externalFeatureRoot = root; if (selected == 1) updateToolbar() }
    fun onRouteChanged(listener: (Int) -> Unit) { routeListener = listener }
    fun dashboardOffset(route: Int): Int = frames[route.coerceIn(0, 3)].scroll.scrollY
    fun restoreDashboardOffset(route: Int, offset: Int) {
        val scroll = frames[route.coerceIn(0, 3)].scroll
        scroll.post { scroll.scrollTo(0, offset.coerceAtLeast(0)) }
    }
    /** Optional single-location policy: keep process management and exports in their dedicated route. */
    fun compactDashboard(enabled: Boolean) { compactDashboard = enabled }
    fun setEditingEnabled(enabled: Boolean, reason: String) {
        editingEnabled = enabled; readOnlyReason = reason; refreshRules(); updateToolbar(); if (saveFailure) showSaveState()
    }
    fun requireEditing(key: String) { requiresEditing.add(key); refreshRules() }
    fun dashboardHome(name: String, version: String, icon: Int, status: String, connected: Boolean,
                      host: String, hostVersion: String, open: Runnable, restart: Runnable, export: Runnable, refresh: Runnable) {
        require(dashboard)
        intro.removeAllViews()
        val cards = CommonDashboardCards(theme, intro)
        val client = detailedClient
        val actions = if (compactDashboard && client == null) listOf(CommonDashboardPages.Action("打开" + host, "", "play", false, open))
            else listOf(CommonDashboardPages.Action("打开" + host, "", "play", false, open),
                CommonDashboardPages.Action("重新启动" + host, "", "refresh", false, restart), CommonDashboardPages.Action("导出日志", "", "export", false, export))
        val footer = if (client != null) null else CommonDashboardPages.Action("刷新连接", "重新读取框架连接状态", "refresh", false, refresh)
        val slots = CommonDashboardPages.home(cards,name,version,icon,status,
            if (connected && client == null) theme.accent else theme.warning,
            if (client != null) "参考适配版本" else if (compactDashboard) "适配状态" else "适配版本", hostVersion,
            Runnable { select(2) }, actions, footer)
        heroSwitch = slots.masterRow; statusLabel = slots.statusLabel; saveLabel = slots.saveLabel; statusCard = slots.client
        if (client != null) { renderDetailedClient(slots.client, client, status, connected, false); updateRow = slots.footer }
        else { cards.clientHeader(slots.client, host, if (connected) "已连接框架" else "待连接", if (connected) theme.success else theme.warning); updateRow = null }
    }
    /** Full dashboard shared with Xhongguo's layout; keeps the legacy compact API unchanged. */
    fun detailedDashboardHome(name: String, version: String, icon: Int, status: String, connected: Boolean,
        client: DashboardClient, reference: String, open: Runnable, restart: Runnable, export: Runnable,
        refresh: Runnable, checkUpdate: Runnable, updateStatus: String) {
        detailedClient = client; dashboardRefresh = refresh; updateAction = checkUpdate
        dashboardHome(name, version, icon, status, connected, client.name, reference, open, restart, export, refresh)
        updateToolbar()
        updateDashboardUpdate(updateStatus)
    }
    private fun renderDetailedClient(card: LinearLayout, client: DashboardClient, status: String, connected: Boolean, observed: Boolean) {
        card.removeAllViews()
        CommonDashboardCards(theme, card).clientSummary(card, client.name, client.packageName, client.installed, client.version, client.compatibility, status, connected, observed)
    }
    private var statusRefresh: Runnable? = null
    fun setHomeRefresh(action: Runnable) { dashboardRefresh = action; updateToolbar() }
    fun setStatusRefresh(action: Runnable) { statusRefresh = action; updateToolbar() }
    fun updateDashboardUpdate(status: String) {
        val group = updateRow ?: return
        val action = updateAction ?: return
        group.removeAllViews()
        CommonDashboardCards(theme, group).line(group, "检查更新", status, "refresh", action = { action.run() })
    }
    fun updateDashboardStatus(host: String, status: String, connected: Boolean, observed: Boolean) {
        statusLabel?.let { old ->
            val parent = old.parent as? LinearLayout
            if (parent != null) {
                val color = if(observed)theme.success else theme.warning
                if (old.text.toString() != status || old.currentTextColor != color) {
                    val index = parent.indexOfChild(old)
                    val next = theme.pill(status, color)
                    parent.removeView(old); parent.addView(next, index); statusLabel = next
                }
            }
        }
        statusCard?.let { card -> val client = detailedClient; if (client != null) renderDetailedClient(card, client, status, connected, observed) else { card.removeAllViews(); CommonDashboardCards(theme, card).clientHeader(card, host, status, if (observed) theme.success else if (connected) theme.accent else theme.warning) } }
    }
    fun defaultFavorites(keys: Collection<String>) { defaultFavorites = keys.toSet() }
    fun locateSetting(key: String) { items[key]?.let { select(1); reveal(it) } }
    fun restoreCategory(id: String?) { if (id != null && id in categories) openCategory(id) }
    fun migrateFavorites(keys: Collection<String>) {
        if (!local.contains("common_catalog_favorites")) local.edit().putStringSet("common_catalog_favorites", keys.toSet()).apply()
    }
    fun featureMeta(key: String, searchAliases: String, notice: String) {
        searchIndexDirty = true; aliases[key] = searchAliases; metadata[key] = notice; refreshRules()
    }
    fun featureEvidence(key: String, note: String) { if (note.isBlank()) evidenceNotes.remove(key) else evidenceNotes[key] = note }
    fun refreshEvidence() { refreshRules(); if (searching) renderSearch() }
    fun onCategoryReset(action: (String) -> Unit) { resetAction = action; updateToolbar() }
    fun categoryKeys(id:String):Set<String>{
        fun under(candidate:String?):Boolean=candidate!=null&&(candidate==id||under(categoryParents[candidate]))
        return items.values.filter{under(it.group?.page)&&supports(it.key)&&it.key !in actions}.map{it.key}.toSet()
    }
    fun currentPage():String?=page
    fun currentRoute():Int=selected
    fun openCategory(id:String){select(1);openPage(id)}
    fun categorySection(id:String,section:String){categorySections[id]=section;refreshIndex()}
    fun cleanupKeys(keys:Collection<String>){require(items.isEmpty());cleanupKeys.addAll(keys)}
    /** Independent of batch/count eligibility. A saved favorite always uses a standard switch. */
    fun checkboxKeys(keys:Collection<String>){require(items.isEmpty());listCheckboxKeys=keys.toSet()}
    private fun checkbox(key:String,favorite:Boolean=false)=CommonCatalogPresentation.checkbox(dashboard,key in (listCheckboxKeys?:cleanupKeys),favorite,key==masterKey)
    private fun counted(values:Collection<Item>)=values.filter{it.control!=null&&supports(it.key)&&(!dashboard||it.key in cleanupKeys)}
    private fun explanation(item:Item)=listOf(item.description,metadata[item.key].orEmpty(),evidenceNotes[item.key].orEmpty()).filter{it.isNotBlank()}.distinct().joinToString("\n\n")
    private fun explainSetting(key:String,title:String,description:String){explain(title,items[key]?.let(::explanation)?:description)}
    private fun updateToolbar(){
        if(!dashboard)return
        toolbar.removeAllViews()
        val feature=selected==1
        if(feature&&externalFeature!=null){
            toolbar.visibility=View.GONE;nav.visibility=if(externalFeatureRoot)View.VISIBLE else View.GONE
            CommonSystemBars.refreshNavigationBackdrop(shell);return
        }
        toolbar.visibility=View.VISIBLE
        nav.visibility=if(feature&&(page!=null||searching))View.GONE else View.VISIBLE
        CommonSystemBars.refreshNavigationBackdrop(shell)
        if(feature&&searching){
            val bar=theme.row().apply{setPadding(theme.dp(theme.pagePadding),theme.dp(4),theme.dp(theme.pagePadding),theme.dp(4))}
            bar.addView(components.iconButton("chevron-right","返回"){closeSearch()}.apply{rotation=180f},LinearLayout.LayoutParams(theme.dp(48),theme.dp(48)))
            (search.parent as? LinearLayout)?.removeView(search)
            bar.addView(search,LinearLayout.LayoutParams(0,theme.dp(48),1f).apply{marginStart=theme.dp(6);marginEnd=theme.dp(6)})
            search.visibility=View.VISIBLE
            bar.addView(theme.action("清除"){search.setText("")})
            toolbar.addView(bar);return
        }
        val title=when(selected){0->dashboardTitle;1->categories[page]?.title?:"功能设置";2->"运行状态";else->"模块工具"}
        val back: (()->Unit)?=if(feature&&page!=null){{back();Unit}} else null
        val action=when{
            selected==0&&dashboardRefresh!=null->theme.action("刷新"){dashboardRefresh?.run()}
            selected==2&&statusRefresh!=null->theme.action("刷新"){statusRefresh?.run()}
            feature&&page==null->theme.action("搜索"){showSearch()}
            feature&&page!=null&&editingEnabled&&resetAction!=null&&categoryKeys(page!!).isNotEmpty()->theme.action("重置"){page?.let{resetAction?.accept(it)}}
            else->null
        }
        toolbar.addView(components.toolbar(title,back,action),LinearLayout.LayoutParams(-1,-2))
    }
    private fun showSearch(){
        if(!dashboard||selected!=1)return
        positions.setOffset("index",frames[1].scroll.scrollY)
        searching=true;query="";search.setText("");updateToolbar();renderSearch()
        frames[1].scroll.scrollTo(0,0)
        UiMotion.enter(frames[1].scroll,UiMotion.Route.SEARCH)
    }
    private fun closeSearch(){
        (activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.hideSoftInputFromWindow(search.windowToken,0)
        rememberQuery();searching=false;query="";search.setText("");search.clearFocus()
        updateToolbar();renderSearch();UiMotion.enter(frames[1].scroll,UiMotion.Route.BACK)
        frames[1].scroll.post{if(!searching&&page==null)frames[1].scroll.scrollTo(0,positions.offset("index"))}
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
        if(key in actions)return editingEnabled||key !in requiresEditing
        if(!editingEnabled)return false
        if(key in seen||!supports(key)||availability[key]==com.yagay.common.CommonSettingRules.Availability.UNSUPPORTED)return false
        return dependencies[key].orEmpty().all { parent->items[parent]?.control?.isChecked==true&&ruleReady(parent,seen+key) }
    }
    private fun refreshRules(){
        items.values.forEach { item->
            val ready=ruleReady(item.key)
            // Retain checked values and permit disabling even when a parent is off.
            item.control?.let{it.isEnabled=editingEnabled&&(ready||it.isChecked);favoriteControls[item.key]?.isEnabled=it.isEnabled}
            if(item.key in actions){item.view.isEnabled=ready;item.view.isClickable=ready}
            item.field?.isEnabled=ready
            if(item.key in managed){item.view.isEnabled=ready;item.view.isClickable=ready}
            val state=availability[item.key]
            val note=when{
                !editingEnabled&&(item.key !in actions||item.key in requiresEditing)->readOnlyReason
                state==com.yagay.common.CommonSettingRules.Availability.UNSUPPORTED->"当前版本不支持 · 原配置保留"
                !ready->"需开启上级功能 · 原配置保留"
                state==com.yagay.common.CommonSettingRules.Availability.PARTIAL->"部分适配 · 实际效果待验证"
                else->if(!dashboard||metadata[item.key].orEmpty().contains("重启"))metadata[item.key].orEmpty() else ""
            }
            val summary=summaries[item.key].orEmpty()
            val evidence=evidenceNotes[item.key].orEmpty()
            rowBindings[item.key]?.detail(CommonCatalogPresentation.detail(checkbox(item.key),false,summary,item.description,note,evidence))
            favoriteRows[item.key]?.detail(CommonCatalogPresentation.detail(false,true,summary,item.description,note,evidence))
            item.view.alpha=if(ready)1f else .85f
        }
        bulkRefresh.forEach{it()}
    }
    fun getView():LinearLayout=shell
    fun content(route:Int):LinearLayout=frames[route.coerceIn(0,3)].content
    fun select(route:Int){val i=route.coerceIn(0,3);if(nav.selectedItemId!=ids[i])nav.selectedItemId=ids[i] else show(i)}
    private fun show(route:Int){
        val switching=selected!=route
        if(switching){frames.forEach{UiMotion.reset(it.scroll)};externalFeature?.let(UiMotion::reset)}
        selected=route
        frames.forEachIndexed{i,frame->frame.scroll.visibility=if(i==route&&!(route==1&&externalFeature!=null))View.VISIBLE else View.GONE}
        externalFeature?.visibility=if(route==1)View.VISIBLE else View.GONE
        // Do not change selectedItemId inside Material's selection callback.
        if(externalFeature==null&&(route==0||route==1))refreshFavorites()
        updateToolbar()
        routeListener?.accept(route)
        if(switching)UiMotion.enter(if(route==1)externalFeature?:frames[route].scroll else frames[route].scroll,UiMotion.Route.TAB)
    }
    fun back():Boolean{
        if(selected==1&&externalFeature!=null&&externalFeatureBack?.asBoolean==true)return true
        if(dashboard&&selected==1&&searching){closeSearch();return true}
        if(selected==1&&query.isNotEmpty()){rememberQuery();search.setText("");return true}
        if(selected==1&&page!=null){
            val p=page!!
            if(positions.group(p)!=null){expand(p,null);return true}
            openPage(categoryParents[p]);return true
        }
        if(selected!=0){select(0);return true};return false
    }
    fun subcategory(parent:String,id:String,title:String,summary:String,icon:String){
        require(parent in categories&&parent!=id)
        category(id,title,summary,icon);categoryParents[id]=parent
        val category=categories.getValue(parent)
        if(parent !in childCards){
            val card=components.card(category.view)
            category.view.removeView(card);category.view.addView(card,category.view.indexOfChild(category.card))
            childCards[parent]=card
        }
        refreshIndex()
    }
    fun category(id:String,title:String,summary:String,icon:String){
        require(id.isNotBlank()&&id !in categories)
        val view=theme.column()
        if(!dashboard)view.addView(components.toolbar(title,{openPage(null)},null))
        if(summary.isNotBlank())view.addView(theme.pageSummary(summary))
        val card=components.card(view)
        content(1).addView(view,LinearLayout.LayoutParams(-1,-2));view.visibility=View.GONE
        categories[id]=Category(id,title,summary,icon,view,card)
        refreshIndex()
    }
    fun pageGroup(pageId:String,title:String,summary:String,icon:String):LinearLayout{
        val c=categories.getValue(pageId)
        return addGroup(1,pageId,c.card,title,summary,icon)
    }
    /** Non-collapsible card with an external section heading. */
    fun directGroup(route:Int,title:String):LinearLayout {
        val parent=content(route)
        parent.addView(theme.sectionTitle(title))
        return components.card(parent)
    }
    fun pageSection(pageId:String,title:String):LinearLayout{
        val c=categories.getValue(pageId)
        val heading=theme.sectionTitle(title)
        c.view.addView(heading,c.view.indexOfChild(c.card))
        return pageDirectGroup(pageId)
    }
    fun pageDirectGroup(pageId:String):LinearLayout {
        val c=categories.getValue(pageId)
        val card=components.card(c.view)
        // Direct settings precede the continuous accordion card.
        c.view.removeView(card);c.view.addView(card,c.view.indexOfChild(c.card))
        val id=pageId+":direct:"+groups.size
        val g=Group(id,"","",c.icon,1,pageId,card,theme.column(),card)
        groups[id]=g;parentGroups[card]=g;directGroups.add(id)
        return card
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
        if(g.id in directGroups)return
        val open=positions.group(scope(g))==g.id
        g.body.visibility=if(open)View.VISIBLE else View.GONE
        g.header.removeAllViews()
        val eligible=counted(items.values.filter{it.group===g})
        val count=if(dashboard&&eligible.isEmpty())null else theme.counter(open).apply{text=counts(eligible)}
        groupCounters.remove(g.id);if(count!=null)groupCounters[g.id]=count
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
        if(!searching)positions.setOffset(page?:"index",scroll.scrollY)
        val prior=page
        page=id
        if(dashboard)searching=false
        featureIndex.visibility=if(id==null&&query.isEmpty())View.VISIBLE else View.GONE
        categories.values.forEach{it.view.visibility=if(it.id==id)View.VISIBLE else View.GONE}
        search.visibility=if(!dashboard&&id==null)View.VISIBLE else View.GONE
        searchResults.visibility=if(id==null&&query.isNotEmpty())View.VISIBLE else View.GONE
        if(dashboard){featureFavorites.visibility=if(id==null)View.VISIBLE else View.GONE;updateToolbar();if(prior!=id)UiMotion.enter(scroll,if(id==null)UiMotion.Route.BACK else UiMotion.Route.FORWARD)}
        scroll.post{if(page==id)scroll.scrollTo(0,positions.offset(id?:"index"))}
    }
    private fun counts(values:Collection<Item>):String{
        val toggles=values.filter{supports(it.key)}.mapNotNull{it.control}
        return "${toggles.count{it.isChecked}}/${toggles.size}"
    }
    private fun categoryItems(id:String):List<Item>{
        fun under(candidate:String?):Boolean=candidate!=null&&(candidate==id||under(categoryParents[candidate]))
        return items.values.filter{under(it.group?.page)}
    }
    private var catalogBatchDepth=0
    private var catalogBatchDirty=false
    fun beginCatalogBatch(){catalogBatchDepth++}
    fun endCatalogBatch(){
        check(catalogBatchDepth>0)
        catalogBatchDepth--
        if(catalogBatchDepth==0&&catalogBatchDirty){catalogBatchDirty=false;updateCounts();refreshIndex()}
    }
    private fun refreshIndex(){
        if(catalogBatchDepth>0){catalogBatchDirty=true;return}
        categoryCounters.clear()
        if(dashboard){
            fun available(id:String):Boolean=groups.values.any{it.page==id&&it.body.childCount>0}||categoryParents.any{(child,parent)->parent==id&&available(child)}
            childCards.forEach{(parent,card)->
                card.removeAllViews()
                categories.values.filter{categoryParents[it.id]==parent&&available(it.id)}.forEach{c->
                    val eligible=counted(categoryItems(c.id))
                    val count=if(eligible.isEmpty())null else theme.counter().apply{text=counts(eligible)}
                    if(count!=null)categoryCounters[c.id]=count
                    components.divider(card);card.addView(components.navigationRow(c.title,c.summary,c.icon,count){openPage(c.id)})
                }
                card.visibility=if(card.childCount==0)View.GONE else View.VISIBLE
            }
            featureIndex.removeAllViews()
            categories.values.filter{c->c.id !in categoryParents&&available(c.id)}.groupBy{categorySections[it.id]?:"功能"}.forEach{(section,list)->
                featureIndex.addView(theme.sectionTitle(section))
                val card=components.card(featureIndex)
                list.forEach{c->
                    components.divider(card)
                    val eligible=counted(categoryItems(c.id))
                    val count=if(eligible.isNotEmpty())theme.counter().apply{text=counts(eligible)} else null
                    if(count!=null)categoryCounters[c.id]=count
                    card.addView(components.navigationRow(c.title,c.summary,c.icon,count){openPage(c.id)})
                }
            }
            return
        }
        indexCard.removeAllViews()
        for(c in categories.values.filter{c->groups.values.any{it.page==c.id&&it.body.childCount>0}}){
            components.divider(indexCard)
            val count=theme.counter().apply{text=counts(categoryItems(c.id))}
            categoryCounters[c.id]=count
            indexCard.addView(components.navigationRow(c.title,c.summary,c.icon,count){openPage(c.id)})
        }
    }
    @JvmOverloads fun toggle(parent:LinearLayout,key:String,title:String,description:String,checked:Boolean,summary:String=description):CompoundButton{
        require(key !in items){"Duplicate setting: "+key}
        val g=parentGroups[parent]
        summaries[key]=summary
        if(dashboard&&parent===content(0)&&key==masterKey&&heroSwitch!=null&&supports(key)){
            val button=theme.toggle().apply{contentDescription=title;isChecked=checked}
            heroSwitch!!.addView(button,LinearLayout.LayoutParams(-2,-2))
            searchIndexDirty=true;items[key]=Item(key,title,description,null,button,button,null);committed[key]=checked
            button.setOnCheckedChangeListener{_,value->
                if(!binding){binding=true;try{favoriteControls[key]?.isChecked=value}finally{binding=false};updateCounts();notifyChanged()}
            }
            return button
        }
        val compactChoice=checkbox(key)
        val master=key==masterKey||key in parentMasterKeys
        val row=CommonSettingsRow(theme,title,master,!master&&(theme.compact||compactChoice),if(dashboard)parent is SettingsSectionRenderer.Body else g!=null)
        val button=row.booleanControl(compactChoice,title)
        if(!supports(key)){button.isChecked=checked;button.isEnabled=false;return button}
        row.detail(if(compactChoice)"" else summary);row.value("")
        if(!dashboard||!compactChoice)row.infoButton(title+"的说明"){explainSetting(key,title,description)}
        row.row.setOnLongClickListener{explainSetting(key,title,description);true}
        button.isChecked=checked
        row.row.setOnClickListener{if(button.isEnabled)button.isChecked=!button.isChecked}
        val target=if(parent===content(0)&&key==masterKey){
            if(masterCard.childCount==0)components.card(masterCard) else masterCard.getChildAt(0) as LinearLayout
        }else parent
        components.divider(target);target.addView(row.row)
        searchIndexDirty=true;items[key]=Item(key,title,description,g,row.row,button,null);rowBindings[key]=row;committed[key]=checked
        if(!supports(key)){row.row.visibility=View.GONE;button.isEnabled=false}
        button.setOnCheckedChangeListener{_,value->
            if(!binding){binding=true;try{favoriteControls[key]?.isChecked=value}finally{binding=false};updateCounts();notifyChanged()}
        }
        return button
    }
    @JvmOverloads fun input(parent:LinearLayout,key:String,hint:String,initial:String,
                            validate:java.util.function.Function<String,String>?=null,displayTitle:String=hint):EditText{
        require(key !in items){"Duplicate setting: "+key}
        val value=CommonSettingsEditors.input(theme,initial,hint,false)
        if(!supports(key)){value.isEnabled=false;return value}
        val name=displayTitle
        val row=CommonSettingsRow(theme,name,false,theme.compact,if(dashboard)parent is SettingsSectionRenderer.Body else true)
        fun update(){row.value(valueFormatters[key]?.apply(value.text.toString()) ?: if(value.text.isBlank())"未设置" else "已设置")}
        if(!dashboard)row.infoButton("功能说明"){explain(name,hint)}
        row.row.setOnLongClickListener{explain(name,hint);true}
        row.row.setOnClickListener{
            if(!value.isEnabled)return@setOnClickListener
            val original=value.text.toString()
            CommonSettingsEditors.edit(theme,name,original,hint,false,{raw->validate?.apply(raw)?:raw},{next->
                if(value.isEnabled&&value.text.toString()==original&&activity.isFinishing.not()&&activity.isDestroyed.not())value.setText(next)
                else Toast.makeText(activity,"设置已变化或连接失效，请重新打开",Toast.LENGTH_SHORT).show()
            })
        }
        update();components.divider(parent);parent.addView(row.row)
        val g=parentGroups[parent];searchIndexDirty=true;items[key]=Item(key,name,hint,g,row.row,null,value);rowBindings[key]=row;committed[key]=initial
        if(!supports(key)){row.row.visibility=View.GONE;value.isEnabled=false}
        value.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){update();notifyChanged()}
            override fun afterTextChanged(s:Editable?){}
        })
        return value
    }
    /** Typed settings use the same page/index/search/favorite structure as switches.
     * The consumer supplies the editor and validates the returned native value. */
    fun managedValue(parent:LinearLayout,key:String,title:String,description:String,initial:Any,
        formatter:java.util.function.Function<Any,String>,editor:java.util.function.BiConsumer<Any,Consumer<Any>>){
        require(key !in items&&supports(key)&&typed(initial))
        val row=CommonSettingsRow(theme,title,false,theme.compact,parent is SettingsSectionRenderer.Body)
        managed[key]=formatter;typedDraft[key]=initial;committed[key]=initial;summaries[key]=description
        row.value(formatter.apply(initial));row.detail(description)
        row.infoButton(title+"的说明"){explainSetting(key,title,description)}
        row.row.setOnLongClickListener{explainSetting(key,title,description);true}
        row.row.setOnClickListener{
            if(!ruleReady(key)||saving)return@setOnClickListener
            val original=typedDraft[key]?:return@setOnClickListener
            editor.accept(original,Consumer{next->
                if(shell.isAttachedToWindow&&!activity.isFinishing&&!activity.isDestroyed&&ruleReady(key)&&!saving&&typedDraft[key]==original&&typed(next)){
                    setTypedValue(key,next);row.value(formatter.apply(next));favoriteRows[key]?.value(formatter.apply(next))
                }
            })
        }
        components.divider(parent);parent.addView(row.row)
        searchIndexDirty=true;items[key]=Item(key,title,description,parentGroups[parent],row.row,null,null);rowBindings[key]=row
        refreshRules()
    }
    /** Validated consumer writer path. No direct preference write or type coercion. */
    fun draftChanges():Map<String,Any>{
        val result=LinkedHashMap<String,Any>()
        typedDraft.forEach{(key,value)->if(supports(key)&&committed[key]!=value)result[key]=value}
        items.values.forEach{item->item.control?.let{if(supports(item.key)&&committed[item.key]!=it.isChecked)result[item.key]=it.isChecked}}
        return result
    }
    fun validatedSaveStarted(){validatingRevision=editRevision;saving=true;saveFailure=false;showSaveState()}
    fun validatedSaveFinished(success:Boolean,actual:Map<String,Any>){
        saving=false
        if(disposed)return
        if(editRevision!=validatingRevision){
            if(success)committed.putAll(actual)
            saveFailure=!success
            dirty=true;showSaveState()
            shell.removeCallbacks(changedTask);shell.post(changedTask)
            return
        }
        saveFailure=false;dirty=false;shell.removeCallbacks(changedTask)
        syncExternal(actual,emptyMap());saveFailure=!success;showSaveState()
        if(!success){saveLabel?.apply{text="保存失败 · 已恢复最近读取的配置";visibility=View.VISIBLE}}
    }
    /** Host chooses eligible cleanup flags; never implicitly batch a master or policy. */
    @JvmOverloads fun bulkActions(parent:LinearLayout,keys:List<String>,afterLeadingRows:Int=0){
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
        parent.addView(controls.row,afterLeadingRows.coerceIn(0,parent.childCount),LinearLayout.LayoutParams(-1,-2))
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
        this.action(parent,title,"","settings","",false,action)
    }
    fun searchableAction(parent:LinearLayout,key:String,title:String,summary:String,icon:String,value:String,action:Runnable){
        require(key !in items)
        components.divider(parent)
        val view=components.actionRow(title,summary,icon,value,false){if(editingEnabled||key !in requiresEditing)action.run()}
        parent.addView(view)
        searchIndexDirty=true;items[key]=Item(key,title,summary,parentGroups[parent],view,null,null)
        actions[key]={action.run()}
    }
    fun action(parent:LinearLayout,title:String,summary:String,icon:String,value:String,danger:Boolean,action:Runnable?){
        components.divider(parent)
        parent.addView(components.actionRow(title,summary,icon.ifBlank{null},value,danger,action?.let{{it.run()}}))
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
            val target=data.optString("page").takeIf{it in categories&&(groups.values.any{g->g.page==it&&g.body.childCount>0}||it in childCards)}
            val route=data.optInt("route",0).coerceIn(0,3)
            val targetOffset=positions.offset(target?:"index")
            if(target!=null)openPage(target)
            positions.setOffset(target?:"index",targetOffset)
            select(route)
            if(route==1)frames[1].scroll.post{frames[1].scroll.scrollTo(0,targetOffset)}
        }
    }
    /** Consumer coverage audit: registered real settings, not synthetic action IDs. */
    fun registeredSettingKeys():Set<String> = items.values.filter{it.control!=null||it.field!=null||it.key in managed}.map{it.key}.toSet()
    /** Structural reachability, independent of current expansion and connection state. */
    fun unreachableSettingKeys():Set<String>{
        fun ancestor(view:View,root:View):Boolean {
            var node:View?=view
            while(node!=null){if(node===root)return true;node=node.parent as? View}
            return false
        }
        return items.values.filter{item->
            if(item.group==null) !ancestor(item.view,content(0))
            else {
                val g=item.group;val c=categories[g.page]
                if(c==null) !ancestor(item.view,content(g.route))
                else !ancestor(item.view,g.body)||!ancestor(g.root,c.view)||!ancestor(c.view,content(1))
            }
        }.map{it.key}.toSet()
    }
    fun finishCatalog(){
        groups.values.forEach{it.root.visibility=if(it.body.childCount>0)View.VISIBLE else View.GONE}
        if(dashboard)categories.values.forEach{it.card.visibility=if(it.card.childCount>0)View.VISIBLE else View.GONE}
        groups.values.forEach(::renderHeader);refreshIndex();catalogReady=true
        updateCounts();refreshFavorites();renderSearch();restorePosition();updateToolbar()
    }
    private fun updateCounts(){
        if(catalogBatchDepth>0){catalogBatchDirty=true;return}
        if(!catalogReady){groups.values.forEach(::renderHeader);refreshIndex()}
        else {
            groupCounters.forEach{(id,view)->val group=groups[id];val next=counts(counted(items.values.filter{it.group===group}));if(view.text.toString()!=next)view.text=next}
            categoryCounters.forEach{(id,view)->val next=counts(counted(categoryItems(id)));if(view.text.toString()!=next)view.text=next}
        }
        refreshRules()
    }
    private fun explain(title:String,description:String){CommonSettingsExplanation.show(theme,title,description+"\n\n配置开启不代表宿主已实际生效。")}
    private fun recent():List<String> = local.getString("common_catalog_recent","").orEmpty().split("\n").filter{it.isNotBlank()}
    private fun rememberQuery(){if(query.isNotBlank())local.edit().putString("common_catalog_recent",SettingsTools.recent(query,recent(),8).joinToString("\n")).apply()}
    private fun renderSearch(){
        if(page!=null)return
        val active=if(dashboard)searching else query.isNotEmpty()
        featureIndex.visibility=if(active)View.GONE else View.VISIBLE
        if(dashboard)featureFavorites.visibility=if(active)View.GONE else View.VISIBLE
        searchResults.visibility=if(active)View.VISIBLE else View.GONE
        searchResults.removeAllViews()
        if(!active)return
        val eligible=items.values.filter{(supports(it.key)||it.key in actions)&&it.group?.page!=null}
        if(searchIndexDirty){searchIndex.replace(eligible.associate{it.key to listOf(it.title,it.key,it.description,it.group!!.title,categories[it.group!!.page]?.title.orEmpty(),aliases[it.key].orEmpty()).joinToString(" ")});searchIndexDirty=false}
        val keys=searchIndex.matching(query)
        val result=eligible.filter{it.key in keys}
        val entries=result.map{CommonSearchResults.Result(it.key,it.title,categories[it.group!!.page]?.title.orEmpty(),listOf(it.group.title,metadata[it.key].orEmpty(),evidenceNotes[it.key].orEmpty()).filter{it.isNotBlank()}.joinToString(" · "))}
        CommonSearchResults.render(theme,searchResults,query,recent(),entries,{text->search.setText(text);search.setSelection(text.length)},
            {local.edit().remove("common_catalog_recent").apply();renderSearch()},{key->items[key]?.let{reveal(it)}})
    }
    private fun reveal(item:Item){
        val g=item.group?:return;val p=g.page?:return
        rememberQuery();(activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.hideSoftInputFromWindow(search.windowToken,0)
        val wasSearching=searching
        val indexOffset=positions.offset("index")
        if(dashboard)searching=false
        search.setText("");select(1);openPage(p);if(g.id !in directGroups)expand(p,g.id)
        if(wasSearching)positions.setOffset("index",indexOffset)
        val scroll=frames[1].scroll;val root=content(1)
        CommonViewNavigation.reveal(scroll,root,item.view){selected==1&&page==p}
    }
    private fun savedFavorites():Set<String> = local.getStringSet("common_catalog_favorites",defaultFavorites)?.toSet().orEmpty()
    private fun chooseFavorites(){
        val options=items.values.filter{supports(it.key)&&it.group?.page!=null&&(it.control!=null||it.key in managed)}.map{CommonSettingsPage.Option(it.key,it.title,categories[it.group!!.page]?.title.orEmpty(),it.group.icon)}
        CommonSettingsPage.favorites(theme,options,savedFavorites()){selected->
            val next=SettingsCollections.replaceFavorites(savedFavorites(),options.map{it.key},selected)
            local.edit().putStringSet("common_catalog_favorites",next).apply();refreshFavorites()
        }
    }
    private fun refreshFavorites(){
        favoriteControls.clear();favoriteRows.clear();favorites.removeAllViews()
        val card=components.card(favorites)
        val chosen=items.values.filter{supports(it.key)&&(it.control!=null||it.key in managed)&&((dashboard&&!compactDashboard&&it.key==masterKey)||(it.key in savedFavorites()&&it.group?.page!=null))}
        chosen.forEach{item->
            val row=CommonSettingsRow(theme,item.title,item.key==masterKey,theme.compact,false)
            if(item.key in managed){
                row.detail(item.description);typedDraft[item.key]?.let{v->managed[item.key]?.apply(v)?.let(row::value)}
                row.infoButton(item.title+"的说明"){explainSetting(item.key,item.title,item.description)}
                row.row.setOnClickListener{if(ruleReady(item.key)&&!saving)item.view.performClick()}
                favoriteRows[item.key]=row;components.divider(card);card.addView(row.row)
                return@forEach
            }
            val mirror=row.booleanControl(false,item.title);mirror.isChecked=item.control!!.isChecked
            row.detail(summaries[item.key].orEmpty().ifBlank{item.description});row.value("")
            row.infoButton(item.title+"的说明"){explainSetting(item.key,item.title,item.description)}
            row.row.setOnLongClickListener{explainSetting(item.key,item.title,item.description);true}
            mirror.setOnCheckedChangeListener{_,value->if(!binding)item.control.isChecked=value}
            row.row.setOnClickListener{if(mirror.isEnabled)mirror.isChecked=!mirror.isChecked};favoriteControls[item.key]=mirror;favoriteRows[item.key]=row;mirror.isEnabled=item.control.isEnabled
            components.divider(card);card.addView(row.row)
        }
        components.divider(card);card.addView(components.actionRow("管理常用功能","选择固定在常用功能的设置","tune"){chooseFavorites()})
        refreshRules()
    }
    fun setOnDraftChanged(action:Runnable?){changed=action}
    private fun notifyChanged(){if(disposed||binding||!editingEnabled||changed==null)return;editRevision++;dirty=true;shell.removeCallbacks(changedTask);shell.post(changedTask)}
    fun flushDraft(){shell.removeCallbacks(changedTask);changedTask.run();savePosition()}
    fun isSaving():Boolean=saving||dirty||transactions.saving
    fun reportSaveFailure(){saveFailure=true;showSaveState()}
    fun hasUnsavedChanges():Boolean=dirty||saveFailure
    fun syncExternal(values:Map<String,Any>,fields:Map<String,EditText>):Boolean{
        if(isSaving()||saveFailure)return false
        var changed=false
        binding=true
        try{
            for((key,value) in values){
                val item=items[key]
                if(value is Boolean&&item?.control!=null){
                    if(item.control.isChecked!=value){item.control.isChecked=value;favoriteControls[key]?.isChecked=value;changed=true}
                }else if(key in managed&&typed(value)){
                    if(typedDraft[key]!=value){typedDraft[key]=value;changed=true}
                    managed[key]?.apply(value)?.let{formatted->rowBindings[key]?.value(formatted);favoriteRows[key]?.value(formatted)}
                }else if(value is String){
                    fields[key]?.let{if(it.text.toString()!=value){it.setText(value);changed=true}}
                }
                committed[key]=value
            }
        }finally{binding=false}
        if(changed)updateCounts();return true
    }
    private fun showSaveState(){
        val message=if(saving)"正在保存设置…" else if(saveFailure)"保存失败或配置无效 · 点击重试" else "设置已保存"
        saveLabel?.apply{text=message;visibility=View.VISIBLE}
        saveBanner?.apply{
            text=message;visibility=if(saving||saveFailure)View.VISIBLE else View.GONE
            setOnClickListener(if(saveFailure&&editingEnabled&&retrySave!=null)View.OnClickListener{retrySave?.run()}else null)
        }
    }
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
        if(delta.isEmpty()){saving=false;saveFailure=false;if(!disposed)showSaveState();if(transactions.complete(batch))batch.resultCallbacks.forEach{runCatching{it.accept(true)}};drain(prefs);return}
        saving=true;if(!disposed)showSaveState()
        SettingsWriter.submit(Callable{(writeGuard?.asBoolean?:true)&&write(prefs,delta)},false,Consumer{ok->
                if(transactions.complete(batch)){
                    saving=false;saveFailure=!ok;if(!disposed)showSaveState()
                    if(ok)committed.putAll(delta)
                    batch.resultCallbacks.forEach{runCatching{it.accept(ok)}}
                    drain(prefs)
                }
        })
    }
    /** Explicit terminal UI ownership. In-flight persistence is not cancelled. */
    fun dispose(){
        if(disposed)return
        disposed=true;shell.removeCallbacks(changedTask)
        shell.removeCallbacks(deferredSearch);searchIndex.clear()
        changed=null;routeListener=null;externalFeatureBack=null;dashboardRefresh=null;statusRefresh=null
        updateAction=null;retrySave=null;resetAction=null
        CommonSystemBars.unbind(shell)
    }
    /** Retained for the published JVM ABI; settings execution now uses SettingsWriter. */
    companion object {}
}
