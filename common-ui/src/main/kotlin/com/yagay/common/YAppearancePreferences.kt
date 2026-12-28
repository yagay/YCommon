package com.yagay.common

import android.content.Context
import android.content.SharedPreferences
import com.yagay.xhongguo.ui.UiTheme

/** One persisted appearance owner for native and Compose pages in the same host. */
object YAppearancePreferences {
    @JvmStatic fun preferences(context: Context): SharedPreferences =
        context.getSharedPreferences("ycommon.appearance", Context.MODE_PRIVATE)
    @JvmStatic fun theme(context: Context): UiTheme = UiTheme(context, preferences(context))
    @JvmStatic fun setMode(context: Context, mode: Int) {
        require(mode in 0..3)
        preferences(context).edit().putInt("ui_theme", mode).apply()
    }
    @JvmStatic fun setCompact(context: Context, compact: Boolean) {
        preferences(context).edit().putInt("ui_density", if (compact) 1 else 0).apply()
    }
    @JvmStatic fun setPalette(context: Context, palette: Int) {
        require(palette in 0..7)
        preferences(context).edit().putInt("ui_color", palette).apply()
    }
    @JvmStatic fun setCustomColor(context: Context, rgb: Int) {
        require(rgb in 0..0xffffff)
        preferences(context).edit().putInt("ui_custom_rgb", rgb).putInt("ui_color", 7).apply()
    }
    @JvmStatic fun reset(context: Context) {
        preferences(context).edit().remove("ui_theme").remove("ui_density")
            .remove("ui_color").remove("ui_custom_rgb").apply()
    }
}
