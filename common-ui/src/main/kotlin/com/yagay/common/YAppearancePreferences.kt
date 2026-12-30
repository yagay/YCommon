package com.yagay.common

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** One persisted appearance owner for Compose pages in the same host. */
object YAppearancePreferences {
    private val dimensionKeys = listOf(
        "ui_page_padding", "ui_card_gap", "ui_card_padding_h", "ui_card_padding_v",
        "ui_row_height", "ui_button_height", "ui_icon_size", "ui_card_radius", "ui_control_radius"
    )
    private val allKeys = listOf(
        "ui_theme", "ui_density", "ui_density_level", "ui_color", "ui_custom_rgb", "ui_font_scale"
    ) + dimensionKeys

    @JvmStatic fun preferences(context: Context): SharedPreferences =
        context.getSharedPreferences("ycommon.appearance", Context.MODE_PRIVATE)

    @JvmStatic fun appearance(context: Context): YCommonAppearance =
        YCommonAppearance.from(context, preferences(context))

    @JvmStatic fun setMode(context: Context, mode: Int) {
        require(mode in 0..3)
        preferences(context).edit().putInt("ui_theme", mode).apply()
    }

    @JvmStatic fun setCompact(context: Context, compact: Boolean) =
        setDensityLevel(context, if (compact) YCommonAppearance.DENSITY_COMPACT else YCommonAppearance.DENSITY_STANDARD)

    @JvmStatic fun setDensityLevel(context: Context, level: Int) {
        require(level in YCommonAppearance.DENSITY_COMPACT..YCommonAppearance.DENSITY_COMFORTABLE)
        preferences(context).edit()
            .putInt("ui_density_level", level)
            .putInt("ui_density", if (level == YCommonAppearance.DENSITY_COMPACT) 1 else 0)
            .apply()
    }

    @JvmStatic fun setFontScale(context: Context, percent: Int) {
        require(percent in YCommonAppearance.MIN_FONT_SCALE..YCommonAppearance.MAX_FONT_SCALE)
        preferences(context).edit().putInt("ui_font_scale", percent).apply()
    }

    @JvmStatic fun setPalette(context: Context, palette: Int) {
        require(palette in 0..7)
        preferences(context).edit().putInt("ui_color", palette).apply()
    }

    @JvmStatic fun setCustomColor(context: Context, rgb: Int) {
        require(rgb in 0..0xffffff)
        preferences(context).edit().putInt("ui_custom_rgb", rgb).putInt("ui_color", 7).apply()
    }

    @JvmStatic fun setPagePadding(context: Context, dp: Int) = setDimension(context, "ui_page_padding", dp, 8, 32)
    @JvmStatic fun setCardGap(context: Context, dp: Int) = setDimension(context, "ui_card_gap", dp, 4, 24)
    @JvmStatic fun setCardPadding(context: Context, horizontal: Int, vertical: Int) {
        require(horizontal in 8..28 && vertical in 6..24)
        preferences(context).edit()
            .putInt("ui_card_padding_h", horizontal).putInt("ui_card_padding_v", vertical).apply()
    }
    @JvmStatic fun setRowHeight(context: Context, dp: Int) = setDimension(context, "ui_row_height", dp, 44, 80)
    @JvmStatic fun setButtonHeight(context: Context, dp: Int) = setDimension(context, "ui_button_height", dp, 40, 72)
    @JvmStatic fun setIconSize(context: Context, dp: Int) = setDimension(context, "ui_icon_size", dp, 16, 36)
    @JvmStatic fun setCardRadius(context: Context, dp: Int) = setDimension(context, "ui_card_radius", dp, 0, 28)
    @JvmStatic fun setControlRadius(context: Context, dp: Int) = setDimension(context, "ui_control_radius", dp, 0, 24)

    private fun setDimension(context: Context, key: String, value: Int, min: Int, max: Int) {
        require(value in min..max)
        preferences(context).edit().putInt(key, value).apply()
    }

    @JvmStatic fun reset(context: Context) {
        val edit = preferences(context).edit()
        allKeys.forEach { edit.remove(it) }
        edit.apply()
    }

    /** Export only YCommon appearance keys; callers own file naming and transport. */
    @JvmStatic fun exportJson(context: Context): String = exportJson(preferences(context))

    @JvmStatic fun exportJson(prefs: SharedPreferences): String {
        val out = JSONObject()
        allKeys.forEach { key -> if (prefs.contains(key)) out.put(key, prefs.all[key]) }
        return out.toString()
    }

    /** Validate all keys before replacing appearance; invalid input leaves existing preferences untouched. */
    @JvmStatic fun importJson(context: Context, json: String): Boolean = importJson(preferences(context), json)

    @JvmStatic fun importJson(prefs: SharedPreferences, json: String): Boolean {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return false
        val values = linkedMapOf<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key !in allKeys) continue
            val int = exactInt(obj.opt(key)) ?: return false
            val bounds = bounds(key) ?: return false
            if (int !in bounds) return false
            values[key] = int
        }
        val edit = prefs.edit()
        allKeys.forEach { edit.remove(it) }
        values.forEach { (key, value) -> edit.putInt(key, value) }
        if (!edit.commit()) return false
        if ("ui_density_level" in values && "ui_density" !in values) {
            val level = values.getValue("ui_density_level")
            prefs.edit().putInt("ui_density", if (level == YCommonAppearance.DENSITY_COMPACT) 1 else 0).commit()
        }
        return true
    }

    private fun exactInt(value: Any?): Int? {
        if (value !is Number) return null
        val number = value.toDouble()
        if (!number.isFinite() || number != Math.rint(number)) return null
        if (number < Int.MIN_VALUE || number > Int.MAX_VALUE) return null
        return number.toInt()
    }

    private fun bounds(key: String): IntRange? = when (key) {
        "ui_theme" -> 0..3
        "ui_density" -> 0..1
        "ui_density_level" -> YCommonAppearance.DENSITY_COMPACT..YCommonAppearance.DENSITY_COMFORTABLE
        "ui_color" -> 0..7
        "ui_custom_rgb" -> 0..0xffffff
        "ui_font_scale" -> YCommonAppearance.MIN_FONT_SCALE..YCommonAppearance.MAX_FONT_SCALE
        "ui_page_padding" -> 8..32
        "ui_card_gap" -> 4..24
        "ui_card_padding_h" -> 8..28
        "ui_card_padding_v" -> 6..24
        "ui_row_height" -> 44..80
        "ui_button_height" -> 40..72
        "ui_icon_size" -> 16..36
        "ui_card_radius" -> 0..28
        "ui_control_radius" -> 0..24
        else -> null
    }
}
