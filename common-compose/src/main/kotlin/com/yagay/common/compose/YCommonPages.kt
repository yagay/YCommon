package com.yagay.common.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yagay.common.YAppearancePreferences
import com.yagay.common.YCommonAppearance
import com.yagay.common.core.R
import com.yagay.common.ui.CommonIcons
import com.yagay.common.ui.UiPalette
import com.yagay.common.ui.R as UiR

/** Shared palette, density and system bars are inherited by all hosted pages. */
@Composable
fun YCommonAppTheme(appearance: YCommonAppearance? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { YAppearancePreferences.preferences(context) }
    var generation by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> generation++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val configuration = LocalConfiguration.current
    val resolved = appearance ?: remember(context, configuration, generation) { YAppearancePreferences.appearance(context) }
    YCommonThemeHost(resolved, content)
}

/** Applies status/navigation bar icon contrast on API 30+ and legacy flags on API 29. */
@Composable
internal fun YCommonSystemBarsEffect(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        if (!view.isAttachedToWindow) return@SideEffect
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            view.windowInsetsController?.setSystemBarsAppearance(if (dark) 0 else mask, mask)
        } else {
            @Suppress("DEPRECATION")
            val flags = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            @Suppress("DEPRECATION")
            view.systemUiVisibility = if (dark) view.systemUiVisibility and flags.inv() else view.systemUiVisibility or flags
        }
    }
}

@Composable
fun YIcon(name: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val pathData = remember(name) { CommonIcons.resolvedPath(name) }
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier.size(yCommonIconSize().dp).clearAndSetSemantics {}) {
        val factor = size.minDimension / 24f
        if (factor <= 0f) return@Canvas
        scale(factor, factor, pivot = Offset.Zero) {
            drawPath(
                path = path,
                color = tint,
                style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

data class YDestination(val id: String, val label: String, val icon: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YDashboardScaffold(
    title: String, destinations: List<YDestination>, selected: String,
    onSelect: (String) -> Unit, onBack: (() -> Unit)? = null,
    busy: Boolean = false, message: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (onBack != null) {
                        val backLabel = stringResource(R.string.yc_back)
                        IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = backLabel }) {
                            YIcon("chevron-right", Modifier.rotate(180f), MaterialTheme.colorScheme.onSurface)
                        }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (onBack == null && destinations.isNotEmpty()) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    destinations.forEach { item ->
                        NavigationBarItem(
                            selected = selected == item.id,
                            onClick = { onSelect(item.id) },
                            icon = { YIcon(item.icon) },
                            label = { Text(item.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            if (busy) YProgress()
            if (message != null) YNotice(message, error = true)
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
    }
}

@Composable
fun YPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val metrics = yCommonMetrics()
    val padding = metrics.pagePadding
    val gap = metrics.cardGap
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = padding.dp, vertical = gap.dp),
        verticalArrangement = Arrangement.spacedBy(gap.dp),
        content = content
    )
}

@Composable
fun YSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val metrics = yCommonMetrics()
    Column {
        if (title.isNotBlank()) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = yCommonLabelGap().dp,
                    bottom = yCommonSectionBottom().dp,
                    top = yCommonLabelGap().dp
                )
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(metrics.cardRadius.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            content = content
        )
    }
}

@Composable
fun YStatusLine(label: String, value: String, good: Boolean? = null, icon: String? = null) {
    val appearance = yCommonAppearance()
    val metrics = yCommonMetrics()
    val tint = when (good) {
        true -> Color(appearance.success)
        false -> Color(appearance.warning)
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = if (icon != null) ({ YIcon(icon, Modifier.size(metrics.iconSize.dp)) }) else null,
        trailingContent = { Text(value, color = tint, style = MaterialTheme.typography.labelMedium) },
        modifier = Modifier.heightIn(min = metrics.rowHeight.dp),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@Composable
fun YActionRow(title: String, description: String? = null, icon: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val metrics = yCommonMetrics()
    Box {
        ListItem(
            headlineContent = {
                Text(
                    title,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = .45f)
                )
            },
            supportingContent = if (description != null) ({ Text(description) }) else null,
            leadingContent = if (icon != null) ({ YIcon(icon, Modifier.size(metrics.iconSize.dp)) }) else null,
            trailingContent = { YIcon("chevron-right", Modifier.size(yCommonSmallIconSize().dp)) },
            modifier = Modifier.heightIn(min = metrics.rowHeight.dp).clickable(enabled = enabled, onClick = onClick),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
    }
}

@Composable
fun YNotice(message: String, error: Boolean = false) {
    val appearance = yCommonAppearance()
    val metrics = yCommonMetrics()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = if (error) Color(appearance.danger).copy(alpha = .14f) else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            message,
            modifier = Modifier.padding(horizontal = metrics.cardPaddingH.dp, vertical = metrics.cardPaddingV.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) Color(appearance.danger) else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun YEmptyState(message: String) {
    val metrics = yCommonMetrics()
    Column(
        Modifier.fillMaxWidth().padding(metrics.pagePadding.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        YIcon("info", Modifier.size(metrics.iconSize.dp))
        Text(
            message,
            Modifier.padding(top = metrics.cardGap.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun YSearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        placeholder = { Text(hint) },
        leadingIcon = { YIcon("search") },
        trailingIcon = if (value.isNotEmpty()) ({
            YIconButton(
                icon = "close",
                contentDescription = stringResource(UiR.string.yc_hosted_clear),
                onClick = { onChange("") }
            )
        }) else null
    )
}

@Composable
fun YPluginEntry(
    name: String, description: String, enabled: Boolean, interactive: Boolean,
    onEnable: (Boolean) -> Unit, onOpen: () -> Unit, actions: @Composable ColumnScope.() -> Unit = {}
) {
    YSection("") {
        ListItem(
            headlineContent = { Text(name, style = MaterialTheme.typography.titleMedium) },
            supportingContent = { Text(description) },
            leadingContent = { YIcon("layers") },
            trailingContent = { YCompactSwitch(checked = enabled, onCheckedChange = onEnable, enabled = interactive) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
        YActionRow(stringResource(R.string.yc_open), icon = "chevron-right", enabled = interactive && enabled, onClick = onOpen)
        actions()
    }
}

/** Common appearance settings; persisted through [YAppearancePreferences]. */
@Composable
fun YAppearanceSettings(
    title: String, themeLabel: String, densityLabel: String, paletteLabel: String, resetLabel: String,
    modeLabels: List<String>, paletteLabels: List<String>
) {
    val context = LocalContext.current
    val appearance = yCommonAppearance()
    var dialog by rememberSaveable { mutableStateOf("") }
    var custom by rememberSaveable { mutableStateOf("%06X".format(appearance.customRgb and 0xffffff)) }
    val densityLabels = listOf(
        stringResource(UiR.string.yc_appearance_density_compact),
        stringResource(UiR.string.yc_appearance_density_standard),
        stringResource(UiR.string.yc_appearance_density_comfortable)
    )
    val fontScaleLabel = stringResource(UiR.string.yc_appearance_font_scale)
    val layoutLabel = stringResource(UiR.string.yc_appearance_layout)
    val metrics = listOf(
        YAppearanceMetric("pagePadding", stringResource(UiR.string.yc_appearance_page_padding), appearance.pagePadding, 8..32) {
            YAppearancePreferences.setPagePadding(context, it)
        },
        YAppearanceMetric("cardGap", stringResource(UiR.string.yc_appearance_card_gap), appearance.cardGap, 4..24) {
            YAppearancePreferences.setCardGap(context, it)
        },
        YAppearanceMetric("cardPaddingH", stringResource(UiR.string.yc_appearance_card_padding_h), appearance.cardPaddingH, 8..28) {
            YAppearancePreferences.setCardPadding(context, it, appearance.cardPaddingV)
        },
        YAppearanceMetric("cardPaddingV", stringResource(UiR.string.yc_appearance_card_padding_v), appearance.cardPaddingV, 6..24) {
            YAppearancePreferences.setCardPadding(context, appearance.cardPaddingH, it)
        },
        YAppearanceMetric("rowHeight", stringResource(UiR.string.yc_appearance_row_height), appearance.rowHeight, 44..80) {
            YAppearancePreferences.setRowHeight(context, it)
        },
        YAppearanceMetric("buttonHeight", stringResource(UiR.string.yc_appearance_button_height), appearance.buttonHeight, 40..72) {
            YAppearancePreferences.setButtonHeight(context, it)
        },
        YAppearanceMetric("iconSize", stringResource(UiR.string.yc_appearance_icon_size), appearance.iconSize, 16..36) {
            YAppearancePreferences.setIconSize(context, it)
        },
        YAppearanceMetric("cardRadius", stringResource(UiR.string.yc_appearance_card_radius), appearance.cardRadius, 0..28) {
            YAppearancePreferences.setCardRadius(context, it)
        },
        YAppearanceMetric("controlRadius", stringResource(UiR.string.yc_appearance_control_radius), appearance.controlRadius, 0..24) {
            YAppearancePreferences.setControlRadius(context, it)
        }
    )
    YSection(title) {
        YActionRow(themeLabel, modeLabels.getOrElse(appearance.mode) { modeLabels.firstOrNull().orEmpty() }, "theme") { dialog = "theme" }
        YActionRow(densityLabel, densityLabels.getOrElse(appearance.densityLevel) { densityLabels[1] }, "tune") { dialog = "density" }
        YActionRow(paletteLabel, paletteLabels.getOrElse(appearance.paletteId) { yCommonPaletteLabel(appearance.paletteId) }, "palette") { dialog = "palette" }
        YActionRow(fontScaleLabel, "${appearance.fontScalePercent}%", "tune") { dialog = "font" }
        YActionRow(resetLabel, icon = "reset") { dialog = "reset" }
    }
    YSection(layoutLabel) {
        metrics.forEach { metric ->
            YAppearanceValueRow(metric.label, "${metric.value} dp") { dialog = metric.key }
        }
    }
    if (dialog == "reset") {
        YConfirmationDialog(resetLabel, stringResource(UiR.string.yc_appearance_reset_confirm), {
            dialog = ""
            YAppearancePreferences.reset(context)
        }, { dialog = "" })
    }
    if (dialog == "density") {
        AlertDialog(
            onDismissRequest = { dialog = "" },
            title = { Text(densityLabel) },
            text = {
                Column {
                    densityLabels.forEachIndexed { index, label ->
                        val pick = {
                            YAppearancePreferences.setDensityLevel(context, index)
                            dialog = ""
                        }
                        ListItem(
                            headlineContent = { Text(label) },
                            trailingContent = { RadioButton(selected = appearance.densityLevel == index, onClick = pick) },
                            modifier = Modifier.fillMaxWidth().clickable(onClick = pick),
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = "" }) { Text(stringResource(R.string.yc_cancel)) } }
        )
    }
    if (dialog == "theme" || dialog == "palette") {
        val isTheme = dialog == "theme"
        val labels = if (isTheme) modeLabels else paletteLabels
        AlertDialog(
            onDismissRequest = { dialog = "" },
            title = { Text(if (isTheme) themeLabel else paletteLabel) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    labels.forEachIndexed { i, label ->
                        val selected = if (isTheme) appearance.mode == i else appearance.paletteId == i
                        val pick = {
                            if (isTheme) {
                                YAppearancePreferences.setMode(context, i)
                                dialog = ""
                            } else if (i == UiPalette.CUSTOM) {
                                custom = "%06X".format(appearance.customRgb and 0xffffff)
                                dialog = "color"
                            } else {
                                YAppearancePreferences.setPalette(context, i)
                                dialog = ""
                            }
                        }
                        ListItem(
                            headlineContent = { Text(label) },
                            trailingContent = { RadioButton(selected = selected, onClick = pick) },
                            modifier = Modifier.fillMaxWidth().clickable(onClick = pick),
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = "" }) { Text(stringResource(R.string.yc_cancel)) } }
        )
    }
    if (dialog == "font") {
        YCommonSettingsPercentDialog(
            title = fontScaleLabel,
            minimum = YCommonAppearance.MIN_FONT_SCALE,
            maximum = YCommonAppearance.MAX_FONT_SCALE,
            initial = appearance.fontScalePercent,
            onSave = { YAppearancePreferences.setFontScale(context, it) },
            onDismiss = { dialog = "" }
        )
    }
    val metric = metrics.firstOrNull { it.key == dialog }
    if (metric != null) {
        YCommonSettingsPercentDialog(
            title = metric.label,
            minimum = metric.range.first,
            maximum = metric.range.last,
            initial = metric.value,
            onSave = { metric.apply(it) },
            onDismiss = { dialog = "" },
            unit = "dp"
        )
    }
    if (dialog == "color") {
        AlertDialog(
            onDismissRequest = { dialog = "" },
            title = { Text(paletteLabel) },
            text = {
                OutlinedTextField(
                    custom,
                    { custom = it },
                    singleLine = true,
                    label = { Text(stringResource(UiR.string.yc_palette_hex_hint)) },
                    isError = UiPalette.parse(custom) == null,
                    supportingText = if (UiPalette.parse(custom) == null) ({
                        Text(stringResource(UiR.string.yc_palette_invalid))
                    }) else null
                )
            },
            confirmButton = {
                TextButton(enabled = UiPalette.parse(custom) != null, onClick = {
                    UiPalette.parse(custom)?.let { YAppearancePreferences.setCustomColor(context, it) }
                    dialog = ""
                }) { Text(stringResource(R.string.yc_save)) }
            },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text(stringResource(R.string.yc_cancel)) } }
        )
    }
}

private data class YAppearanceMetric(
    val key: String,
    val label: String,
    val value: Int,
    val range: IntRange,
    val apply: (Int) -> Unit
)

@Composable
private fun YAppearanceValueRow(title: String, value: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = { Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) },
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@Composable
fun YHostLanguagePicker(title: String, choice: String, onSelect: (String) -> Unit) {
    YSection(title) {
        val choices = listOf(com.yagay.common.sdk.locale.YLocalePolicy.SYSTEM) + com.yagay.common.sdk.locale.YLocalePolicy.LANGUAGES
        choices.distinct().forEach { tag ->
            val label = if (tag == com.yagay.common.sdk.locale.YLocalePolicy.SYSTEM) {
                stringResource(R.string.yc_system)
            } else {
                com.yagay.common.sdk.locale.YLocalePolicy.displayName(tag, java.util.Locale.forLanguageTag(tag))
            }
            ListItem(
                headlineContent = { Text(label) },
                trailingContent = { RadioButton(selected = choice == tag, onClick = { onSelect(tag) }) },
                modifier = Modifier.clickable { onSelect(tag) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }
    }
}
