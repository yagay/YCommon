package com.yagay.xhongguo.ui

import android.content.Context
import android.content.res.ColorStateList
import android.view.View
import androidx.core.view.ViewCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.navigation.NavigationBarView

/** Shared Material 3 navigation factory; applications supply only route IDs and icons. */
object SharedNavigation {
    @JvmStatic fun backgroundColor(theme:UiTheme):Int=theme.surface
    @JvmStatic fun create(context:Context,theme:UiTheme,ids:IntArray,icons:IntArray,select:(Int)->Unit):BottomNavigationView {
        return create(context,theme,ids,icons,arrayOf("首页","功能","状态","工具"),select)
    }
    @JvmStatic fun create(context:Context,theme:UiTheme,ids:IntArray,icons:IntArray,titles:Array<String>,select:(Int)->Unit):BottomNavigationView {
        require(ids.size in 2..5 && icons.size==ids.size && titles.size==ids.size && ids.toSet().size==ids.size && titles.none{it.isBlank()})
        return BottomNavigationView(context).apply {
            labelVisibilityMode=NavigationBarView.LABEL_VISIBILITY_LABELED
            isItemHorizontalTranslationEnabled=false
            itemIconSize=theme.dp(24)
            isItemActiveIndicatorEnabled=true
            elevation=0f
            val common=titles.contentEquals(arrayOf("首页","功能","状态","工具"))
            val glyphs=arrayOf("home","tune","status","tools")
            ids.indices.forEach { i->
                val item=menu.add(0,ids[i],i,titles[i])
                if(common)item.setIcon(CommonIcons.drawable(glyphs[i])) else item.setIcon(icons[i])
            }
            setOnItemSelectedListener { item->
                val index=ids.indexOf(item.itemId)
                if(index<0)false else {select(index);true}
            }
            ViewCompat.setOnApplyWindowInsetsListener(this){_,insets->insets}
            setPadding(0,0,0,0)
        }
    }
    @JvmStatic fun render(navigation:BottomNavigationView,theme:UiTheme,selectedId:Int){
        val colors=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(theme.accent,theme.secondary))
        navigation.backgroundTintList=ColorStateList.valueOf(backgroundColor(theme))
        navigation.itemIconTintList=colors
        navigation.itemTextColor=colors
        navigation.itemActiveIndicatorColor=ColorStateList.valueOf(theme.accentSoft)
        navigation.itemRippleColor=ColorStateList.valueOf(theme.accentSoft)
        if(navigation.selectedItemId!=selectedId)navigation.selectedItemId=selectedId
    }
}
