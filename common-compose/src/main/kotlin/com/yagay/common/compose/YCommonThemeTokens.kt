package com.yagay.common.compose

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yagay.common.YAppearancePreferences
import com.yagay.common.YCommonAppearance
import com.yagay.common.YCommonUiTokens

/** Resolved appearance shared by all Compose pages inside [YCommonAppTheme]. */
val LocalYCommonAppearance = compositionLocalOf<YCommonAppearance?> { null }

@Composable
fun yCommonAppearance(): YCommonAppearance {
    val provided = LocalYCommonAppearance.current
    if (provided != null) return provided
    val context = LocalContext.current
    val prefs = remember(context) { YAppearancePreferences.preferences(context) }
    var generation by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> generation++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val configuration = LocalConfiguration.current
    return remember(context, configuration, generation) { YAppearancePreferences.appearance(context) }
}

fun YCommonAppearance.toYCommonColorScheme(): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = Color(accent),
        onPrimary = Color(onAccent),
        primaryContainer = Color(accentSoft),
        onPrimaryContainer = Color(text),
        secondary = Color(secondary),
        onSecondary = Color(surface),
        secondaryContainer = Color(muted),
        onSecondaryContainer = Color(text),
        tertiary = Color(warning),
        onTertiary = Color(surface),
        tertiaryContainer = Color(muted),
        onTertiaryContainer = Color(text),
        background = Color(page),
        onBackground = Color(text),
        surface = Color(surface),
        onSurface = Color(text),
        surfaceVariant = Color(muted),
        onSurfaceVariant = Color(secondary),
        outline = Color(outline),
        outlineVariant = Color(outline),
        error = Color(danger),
        onError = Color(surface),
        surfaceTint = Color(accent),
        surfaceContainer = Color(surface),
        surfaceContainerHigh = Color(surface),
        surfaceContainerLow = Color(surface),
        surfaceContainerHighest = Color(muted),
        surfaceContainerLowest = Color(surface),
        scrim = Color(0x99000000)
    )
}

val YCommonTypography = Typography(
    displayLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
    displayMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
    displaySmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    headlineLarge = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = YCommonUiTokens.PageTitleSize.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = YCommonUiTokens.TitleSize.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = YCommonUiTokens.RowTitleSize.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = YCommonUiTokens.BodyLargeSize.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = YCommonUiTokens.BodySize.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = YCommonUiTokens.CaptionSize.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = YCommonUiTokens.ButtonTextSize.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = YCommonUiTokens.TabTextSize.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = YCommonUiTokens.CaptionSize.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
)

val YCommonShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(YCommonUiTokens.ControlRadius.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(YCommonUiTokens.CardRadius.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/** Standard page padding for compact vs regular density. */
@Composable
fun yCommonPagePadding(): Int = if (yCommonAppearance().compact) YCommonUiTokens.CompactPagePadding else YCommonUiTokens.PagePadding

/** Standard vertical gap between cards/sections. */
@Composable
fun yCommonCardGap(): Int = if (yCommonAppearance().compact) YCommonUiTokens.CompactCardGap else YCommonUiTokens.CardGap

/** Convenience access to the current Material typography without importing MaterialTheme everywhere. */
@Composable
fun yCommonTypography(): Typography = MaterialTheme.typography
