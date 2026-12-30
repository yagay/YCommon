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
import com.yagay.common.YCommonUiTokens
import com.yagay.common.core.R
import com.yagay.common.ui.CommonIcons
import com.yagay.common.ui.UiPalette

/** Shared palette, density and system bars are inherited by all hosted pages. */
@Composable
fun YCommonAppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { YAppearancePreferences.preferences(context) }
    var generation by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> generation++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val configuration = LocalConfiguration.current
    val appearance = remember(context, configuration, generation) { YAppearancePreferences.appearance(context) }
    val colors = remember(appearance) { appearance.toYCommonColorScheme() }
    val view = LocalView.current
    SideEffect {
        if (android.os.Build.VERSION.SDK_INT >= 30 && view.isAttachedToWindow) {
            val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            view.windowInsetsController?.setSystemBarsAppearance(if (appearance.dark) 0 else mask, mask)
        }
    }
    CompositionLocalProvider(LocalYCommonAppearance provides appearance) {
        MaterialTheme(colorScheme = colors, typography = YCommonTypography, shapes = YCommonShapes, content = content)
    }
}

@Composable
fun YIcon(name: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val pathData = remember(name) { CommonIcons.resolvedPath(name) }
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier.size(YCommonUiTokens.IconSize.dp).clearAndSetSemantics {}) {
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
fun YPage(content: @Composable ColumnScope.() -> Unit) {
    val appearance = yCommonAppearance()
    val padding = if (appearance.compact) YCommonUiTokens.CompactPagePadding else YCommonUiTokens.PagePadding
    val gap = if (appearance.compact) YCommonUiTokens.CompactCardGap else YCommonUiTokens.CardGap
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = padding.dp, vertical = YCommonUiTokens.CardGap.dp),
        verticalArrangement = Arrangement.spacedBy(gap.dp),
        content = content
    )
}

@Composable
fun YSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        if (title.isNotBlank()) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = YCommonUiTokens.LabelGap.dp,
                    bottom = YCommonUiTokens.SectionBottom.dp,
                    top = YCommonUiTokens.LabelGap.dp
                )
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(YCommonUiTokens.CardRadius.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            content = content
        )
    }
}

@Composable
fun YStatusLine(label: String, value: String, good: Boolean? = null, icon: String? = null) {
    val appearance = yCommonAppearance()
    val tint = when (good) {
        true -> Color(appearance.success)
        false -> Color(appearance.warning)
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = if (icon != null) ({ YIcon(icon) }) else null,
        trailingContent = { Text(value, color = tint, style = MaterialTheme.typography.labelMedium) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@Composable
fun YActionRow(title: String, description: String? = null, icon: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Box {
        ListItem(
            headlineContent = {
                Text(
                    title,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = .45f)
                )
            },
            supportingContent = if (description != null) ({ Text(description) }) else null,
            leadingContent = if (icon != null) ({ YIcon(icon) }) else null,
            trailingContent = { YIcon("chevron-right", Modifier.size(YCommonUiTokens.SmallIconSize.dp)) },
            modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
    }
}

@Composable
fun YNotice(message: String, error: Boolean = false) {
    val appearance = yCommonAppearance()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = if (error) Color(appearance.danger).copy(alpha = .14f) else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            message,
            modifier = Modifier.padding(horizontal = YCommonUiTokens.CardPaddingH.dp, vertical = YCommonUiTokens.CardPaddingV.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) Color(appearance.danger) else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun YEmptyState(message: String) {
    Column(
        Modifier.fillMaxWidth().padding(YCommonUiTokens.TouchTarget.dp / 2),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        YIcon("info", Modifier.size(YCommonUiTokens.IconSize.dp))
        Text(
            message,
            Modifier.padding(top = YCommonUiTokens.CardGap.dp),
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
        trailingIcon = if (value.isNotEmpty()) ({ IconButton(onClick = { onChange("") }) { YIcon("close") } }) else null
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
            trailingContent = { Switch(checked = enabled, onCheckedChange = onEnable, enabled = interactive) },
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
    YSection(title) {
        YActionRow(themeLabel, modeLabels.getOrElse(appearance.mode) { modeLabels.firstOrNull().orEmpty() }, "theme") { dialog = "theme" }
        YSettingSwitch(densityLabel, appearance.compact, { YAppearancePreferences.setCompact(context, it) })
        YActionRow(paletteLabel, paletteLabels.getOrElse(appearance.paletteId) { UiPalette.choice(appearance.paletteId).name }, "palette") { dialog = "palette" }
        YActionRow(resetLabel, icon = "reset") { dialog = "reset" }
    }
    if (dialog == "reset") {
        YConfirmationDialog(resetLabel, resetLabel, {
            dialog = ""
            YAppearancePreferences.reset(context)
        }, { dialog = "" })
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
                                dialog = "color"
                            } else {
                                YAppearancePreferences.setPalette(context, i)
                                dialog = ""
                            }
                        }
                        ListItem(
                            headlineContent = { Text(label) },
                            trailingContent = { RadioButton(selected = selected, onClick = pick) },
                            modifier = Modifier.clickable(onClick = pick)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = "" }) { Text(stringResource(R.string.yc_cancel)) } }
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
                    label = { Text("RGB (RRGGBB)") },
                    isError = UiPalette.parse(custom) == null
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
