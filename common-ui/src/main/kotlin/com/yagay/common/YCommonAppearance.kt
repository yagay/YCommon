package com.yagay.common

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Build
import com.yagay.common.ui.UiPalette

/** Resolved appearance palette shared by Compose themes and host preference editing. */
data class YCommonAppearance(
    val mode: Int,
    val compact: Boolean,
    val dark: Boolean,
    val page: Int,
    val surface: Int,
    val muted: Int,
    val outline: Int,
    val text: Int,
    val secondary: Int,
    val success: Int,
    val warning: Int,
    val danger: Int,
    val accent: Int,
    val onAccent: Int,
    val accentSoft: Int,
    val controlOutline: Int,
    val paletteId: Int,
    val customRgb: Int
) {
    companion object {
        @JvmStatic
        fun from(context: Context, prefs: SharedPreferences?): YCommonAppearance = from(context, prefs, null)

        @JvmStatic
        fun from(context: Context, prefs: SharedPreferences?, darkOverride: Boolean?): YCommonAppearance {
            val mode = prefs?.getInt("ui_theme", 0) ?: 0
            val compact = prefs?.getInt("ui_density", 0) == 1
            val dark = darkOverride ?: (mode == 2 || mode == 3 || mode == 0 &&
                (context.resources.configuration.uiMode and 0x30) == 0x20)
            val page = if (mode == 3) Color.BLACK else if (dark) 0xff0d1014.toInt() else 0xfff5f6f8.toInt()
            val surface = if (mode == 3) 0xff111317.toInt() else if (dark) 0xff15191f.toInt() else Color.WHITE
            val muted = if (dark) 0xff222730.toInt() else 0xffedf0f4.toInt()
            val outline = if (dark) 0xff2b323d.toInt() else 0xffe0e4ea.toInt()
            val text = if (dark) 0xfff4f6fa.toInt() else 0xff19212b.toInt()
            val secondary = if (dark) 0xffa9b2bf.toInt() else 0xff596574.toInt()
            val success = if (dark) 0xff9ad7b4.toInt() else 0xff23734b.toInt()
            val warning = if (dark) 0xffebc17e.toInt() else 0xff885813.toInt()
            val danger = if (dark) 0xfff3aaa5.toInt() else 0xffa62f29.toInt()
            val paletteId = UiPalette.choice(prefs?.getInt("ui_color", UiPalette.DEFAULT) ?: UiPalette.DEFAULT).id
            val customRgb = prefs?.getInt("ui_custom_rgb", UiPalette.DEFAULT_RGB) ?: UiPalette.DEFAULT_RGB
            val chosen = UiPalette.choice(paletteId)
            val rawAccent = when {
                paletteId == UiPalette.CUSTOM -> customRgb
                paletteId == 1 && Build.VERSION.SDK_INT >= 31 -> runCatching {
                    context.getColor(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_700)
                }.getOrDefault(if (dark) chosen.dark else chosen.light)
                else -> if (dark) chosen.dark else chosen.light
            }
            val accent = 0xFF000000.toInt() or UiPalette.readable(rawAccent, dark)
            val onAccent = 0xFF000000.toInt() or UiPalette.foreground(accent)
            return YCommonAppearance(
                mode = mode,
                compact = compact,
                dark = dark,
                page = page,
                surface = surface,
                muted = muted,
                outline = outline,
                text = text,
                secondary = secondary,
                success = success,
                warning = warning,
                danger = danger,
                accent = accent,
                onAccent = onAccent,
                accentSoft = blend(surface, accent, if (dark) .16f else .10f),
                controlOutline = blend(surface, secondary, if (dark) .35f else .26f),
                paletteId = paletteId,
                customRgb = customRgb
            )
        }

        private fun blend(a: Int, b: Int, f: Float): Int = Color.rgb(
            (Color.red(a) * (1 - f) + Color.red(b) * f).toInt(),
            (Color.green(a) * (1 - f) + Color.green(b) * f).toInt(),
            (Color.blue(a) * (1 - f) + Color.blue(b) * f).toInt()
        )
    }
}
