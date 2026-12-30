package com.yagay.common

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Build
import com.yagay.common.ui.UiPalette

/** Resolved appearance palette and runtime dimensions shared by Compose themes and host preference editing. */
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
    val customRgb: Int,
    val fontScalePercent: Int = 100,
    val densityLevel: Int = 1,
    val pagePadding: Int = YCommonUiTokens.PagePadding,
    val cardGap: Int = YCommonUiTokens.CardGap,
    val cardPaddingH: Int = YCommonUiTokens.CardPaddingH,
    val cardPaddingV: Int = YCommonUiTokens.CardPaddingV,
    val rowHeight: Int = YCommonUiTokens.RowHeight,
    val buttonHeight: Int = YCommonUiTokens.ButtonHeight,
    val iconSize: Int = YCommonUiTokens.IconSize,
    val cardRadius: Int = YCommonUiTokens.CardRadius,
    val controlRadius: Int = YCommonUiTokens.ControlRadius
) {
    companion object {
        const val DENSITY_COMPACT = 0
        const val DENSITY_STANDARD = 1
        const val DENSITY_COMFORTABLE = 2
        const val MIN_FONT_SCALE = 80
        const val MAX_FONT_SCALE = 160

        @JvmStatic
        fun from(context: Context, prefs: SharedPreferences?): YCommonAppearance = from(context, prefs, null)

        private fun safeInt(prefs: SharedPreferences?, key: String, fallback: Int): Int =
            prefs?.let { runCatching { it.getInt(key, fallback) }.getOrDefault(fallback) } ?: fallback

        @JvmStatic
        fun from(context: Context, prefs: SharedPreferences?, darkOverride: Boolean?): YCommonAppearance {
            val mode = safeInt(prefs, "ui_theme", 0).coerceIn(0, 3)
            val legacyCompact = safeInt(prefs, "ui_density", 0) == 1
            val densityDefault = if (legacyCompact) DENSITY_COMPACT else DENSITY_STANDARD
            val densityLevel = safeInt(prefs, "ui_density_level", densityDefault)
                .coerceIn(DENSITY_COMPACT, DENSITY_COMFORTABLE)
            val compact = densityLevel == DENSITY_COMPACT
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
            val paletteId = UiPalette.choice(safeInt(prefs, "ui_color", UiPalette.DEFAULT)).id
            val customRgb = safeInt(prefs, "ui_custom_rgb", UiPalette.DEFAULT_RGB) and 0xFFFFFF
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
            val defaultPadding = if (compact) YCommonUiTokens.CompactPagePadding else YCommonUiTokens.PagePadding
            val defaultGap = if (compact) YCommonUiTokens.CompactCardGap else YCommonUiTokens.CardGap
            val defaultCardPaddingV = if (compact) YCommonUiTokens.CompactCardPaddingV else YCommonUiTokens.CardPaddingV
            val defaultRowHeight = if (compact) YCommonUiTokens.CompactRowHeight else YCommonUiTokens.RowHeight
            val fontScale = safeInt(prefs, "ui_font_scale", 100).coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
            fun dimension(key: String, fallback: Int, min: Int, max: Int): Int =
                safeInt(prefs, key, fallback).coerceIn(min, max)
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
                customRgb = customRgb,
                fontScalePercent = fontScale,
                densityLevel = densityLevel,
                pagePadding = dimension("ui_page_padding", defaultPadding, 8, 32),
                cardGap = dimension("ui_card_gap", defaultGap, 4, 24),
                cardPaddingH = dimension("ui_card_padding_h", YCommonUiTokens.CardPaddingH, 8, 28),
                cardPaddingV = dimension("ui_card_padding_v", defaultCardPaddingV, 6, 24),
                rowHeight = dimension("ui_row_height", defaultRowHeight, 44, 80),
                buttonHeight = dimension("ui_button_height", YCommonUiTokens.ButtonHeight, 40, 72),
                iconSize = dimension("ui_icon_size", YCommonUiTokens.IconSize, 16, 36),
                cardRadius = dimension("ui_card_radius", YCommonUiTokens.CardRadius, 0, 28),
                controlRadius = dimension("ui_control_radius", YCommonUiTokens.ControlRadius, 0, 24)
            )
        }

        private fun blend(a: Int, b: Int, f: Float): Int = Color.rgb(
            (Color.red(a) * (1 - f) + Color.red(b) * f).toInt(),
            (Color.green(a) * (1 - f) + Color.green(b) * f).toInt(),
            (Color.blue(a) * (1 - f) + Color.blue(b) * f).toInt()
        )
    }
}
