package com.yagay.xhongguo.ui

/** Presentation-only taxonomy. Consumer keys, defaults, dependencies and writes remain local. */
object CommonCategories {
    data class Category(val id:String,val title:String,val icon:String,val section:String)
    private val categories=listOf(
        Category("playback","播放与阅读增强","play","播放体验"),
        Category("audio","后台与音频","headphones","播放体验"),
        Category("display","播放器显示","display","播放体验"),
        Category("cleanup","界面清理","eye-off","界面与内容"),
        Category("ads","广告与推广","shield-off","界面与内容"),
        Category("filter","内容过滤","filter","界面与内容"),
        Category("media","媒体与下载","download","模块管理"),
        Category("module","模块设置","tune","模块管理")
    )
    @JvmStatic fun ordered():List<Category> = categories.toList()
    @JvmStatic fun get(id:String):Category = categories.firstOrNull{it.id==id} ?: error("Unknown common category: "+id)
    @JvmStatic fun register(host:CommonCatalogHost,localId:String,id:String,summary:String){
        val c=get(id);host.category(localId,c.title,summary,c.icon);host.categorySection(localId,c.section)
    }
    /** Check canonical routes before rendering. The same setting is never rendered twice. */
    @JvmStatic fun validate(routes:Map<String,List<String>>,expected:Collection<String>){
        val seen=HashSet<String>()
        routes.forEach{(route,keys)->require(route.isNotBlank()&&keys.isNotEmpty());keys.forEach{require(seen.add(it)){"Duplicate setting route: "+it}}}
        require(seen==expected.toSet()){"Missing or unexpected settings: "+((expected.toSet()-seen)+(seen-expected.toSet()))}
    }
}
