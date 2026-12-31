package com.yagay.common.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yagay.common.hosted.YHostedAccordionSection
import com.yagay.common.hosted.YHostedAction
import com.yagay.common.hosted.YHostedListItem
import com.yagay.common.hosted.YHostedTone
import com.yagay.common.ui.R as UiR

/** Localized palette name; keeps legacy UiPalette names only as an unknown-id fallback. */
@Composable
fun yCommonPaletteLabel(id: Int): String = when (id) {
    0 -> stringResource(UiR.string.yc_palette_gold)
    1 -> stringResource(UiR.string.yc_palette_system)
    2 -> stringResource(UiR.string.yc_palette_green)
    3 -> stringResource(UiR.string.yc_palette_blue)
    4 -> stringResource(UiR.string.yc_palette_purple)
    5 -> stringResource(UiR.string.yc_palette_coral)
    6 -> stringResource(UiR.string.yc_palette_graphite)
    7 -> stringResource(UiR.string.yc_palette_custom)
    else -> yCommonPaletteLabel(com.yagay.common.ui.UiPalette.choice(id).id)
}

@Composable
fun YLabel(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified
) {
    Text(text, modifier, style = style, color = color)
}

@Composable
fun YSummary(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Text(
        text,
        modifier.padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp),
        style = MaterialTheme.typography.bodySmall,
        color = color
    )
}

@Composable
fun YPill(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(50)
    val body: @Composable () -> Unit = {
        Surface(shape = shape, color = tint.copy(alpha = 0.14f)) {
            Text(
                text,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = tint
            )
        }
    }
    if (onClick != null) {
        Box(
            modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) { body() }
    } else {
        Box(modifier, contentAlignment = Alignment.Center) { body() }
    }
}

@Composable
fun YStatusPill(
    text: String,
    tone: YHostedTone = YHostedTone.NEUTRAL,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    YPill(text, modifier, tint = hostedToneColor(tone), onClick = onClick)
}

@Composable
fun YButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null
) {
    val metrics = yCommonMetrics()
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = metrics.buttonHeight.dp),
        enabled = enabled
    ) {
        if (icon != null) {
            YIcon(icon, Modifier.size(metrics.iconSize.dp), MaterialTheme.colorScheme.onPrimary)
            Text(text, Modifier.padding(start = metrics.cardGap.dp))
        } else Text(text)
    }
}

@Composable
fun YSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null
) {
    val metrics = yCommonMetrics()
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = metrics.buttonHeight.dp),
        enabled = enabled
    ) {
        if (icon != null) {
            YIcon(icon, Modifier.size(metrics.iconSize.dp), MaterialTheme.colorScheme.onSecondaryContainer)
            Text(text, Modifier.padding(start = metrics.cardGap.dp))
        } else Text(text)
    }
}

@Composable
fun YIconButton(
    icon: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val metrics = yCommonMetrics()
    IconButton(
        onClick = onClick,
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        enabled = enabled
    ) {
        YIcon(icon, Modifier.size(metrics.iconSize.dp), tint)
    }
}

@Composable
fun YDivider(modifier: Modifier = Modifier, subtle: Boolean = false) {
    HorizontalDivider(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        color = if (subtle) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
fun YSwitchControl(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String? = null
) {
    val metrics = yCommonMetrics()
    Row(
        modifier.fillMaxWidth().heightIn(min = metrics.rowHeight.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = metrics.cardPaddingH.dp, vertical = metrics.rowVertical.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (!description.isNullOrBlank()) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        YCompactSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun YChoiceField(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled && options.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    if (label.isNotBlank()) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(value.ifBlank { options.firstOrNull().orEmpty() }, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                }
                YIcon("chevron-down", Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        expanded = false
                        onSelect(index)
                    }
                )
            }
        }
    }
}

/** Anchored popup action menu matching the removed native YHostedAnchorMenu. */
@Composable
fun YAnchorMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<YHostedAction>,
    modifier: Modifier = Modifier,
    title: String = "",
    anchor: @Composable () -> Unit
) {
    Box(modifier) {
        anchor()
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            if (title.isNotBlank()) {
                DropdownMenuItem(text = { Text(title, style = MaterialTheme.typography.labelLarge) }, onClick = {}, enabled = false)
            }
            items.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label, color = if (action.enabled) hostedToneColor(action.tone) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)) },
                    enabled = action.enabled,
                    leadingIcon = action.icon?.let { icon -> { YIcon(icon, Modifier.size(20.dp), hostedToneColor(action.tone)) } },
                    onClick = {
                        onExpandedChange(false)
                        action.onClick.run()
                    }
                )
            }
        }
    }
}

/** Non-collapsible grouped list matching the removed native YHostedSectionedList. */
@Composable
fun YHostedSectionedList(
    sections: List<YHostedAccordionSection>,
    modifier: Modifier = Modifier,
    onItemClick: (Int, Int) -> Unit = { _, _ -> }
) {
    val metrics = yCommonMetrics()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(metrics.cardGap.dp)) {
        sections.forEachIndexed { sectionIndex, section ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        section.title,
                        modifier = Modifier.padding(
                            start = metrics.cardPaddingH.dp,
                            top = metrics.cardPaddingV.dp,
                            end = metrics.cardPaddingH.dp,
                            bottom = yCommonLabelGap().dp
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (section.summary.isNotBlank()) {
                        YSummary(section.summary)
                    }
                    section.items.forEachIndexed { itemIndex, item ->
                        YHostedActionRow(
                            title = item.title,
                            summary = item.summary,
                            value = item.value,
                            icon = item.icon,
                            tone = item.badgeTone,
                            enabled = item.enabled,
                            onClick = { onItemClick(sectionIndex, itemIndex) }
                        )
                    }
                }
            }
        }
    }
}

/** Single-expanded (or multi-expanded) accordion for grouped hosted rows. */
@Composable
fun YHostedAccordion(
    sections: List<YHostedAccordionSection>,
    modifier: Modifier = Modifier,
    multiple: Boolean = false,
    onToggle: (String, Boolean) -> Unit = { _, _ -> },
    onItemClick: (String, YHostedListItem) -> Unit = { _, _ -> }
) {
    val metrics = yCommonMetrics()
    val sectionIds = sections.map { it.id }
    val initial = remember(sectionIds) {
        sections.filter { it.expanded }.map { it.id }.toSet()
    }
    var expanded by remember(sectionIds) { mutableStateOf(initial) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(metrics.cardGap.dp)) {
        sections.forEach { section ->
            val open = section.id in expanded
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = metrics.rowHeight.dp)
                            .clickable {
                                val next = !open
                                expanded = if (multiple) {
                                    if (next) expanded + section.id else expanded - section.id
                                } else if (next) setOf(section.id) else emptySet()
                                onToggle(section.id, next)
                            }
                            .padding(horizontal = metrics.cardPaddingH.dp, vertical = metrics.cardPaddingV.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(section.title, style = MaterialTheme.typography.titleSmall)
                            if (section.summary.isNotBlank()) {
                                Text(section.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        YIcon("chevron-right", Modifier.size(metrics.iconSize.dp).rotate(if (open) 90f else 0f))
                    }
                    if (open) {
                        YDivider(subtle = true)
                        section.items.forEach { item ->
                            YHostedActionRow(
                                title = item.title,
                                summary = item.summary,
                                value = item.value,
                                icon = item.icon,
                                tone = item.badgeTone,
                                enabled = item.enabled,
                                onClick = { onItemClick(section.id, item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Collapsible subsection container used inside a continuous settings card. */
@Composable
fun YCollapsibleSection(
    title: String,
    expanded: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String = "",
    icon: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val metrics = yCommonMetrics()
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = metrics.rowHeight.dp)
                .clickable { onToggle(!expanded) }
                .padding(horizontal = metrics.cardPaddingH.dp, vertical = metrics.cardPaddingV.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                YIcon(icon, Modifier.padding(end = metrics.cardGap.dp).size(metrics.iconSize.dp), MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                if (summary.isNotBlank()) {
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            YIcon("chevron-down", Modifier.size(yCommonSmallIconSize().dp).rotate(if (expanded) 180f else 0f))
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}
@Composable
fun YCommonFloatingPanel(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    fullScreen: Boolean = false,
    actions: List<YHostedAction> = emptyList(),
    content: @Composable ColumnScope.() -> Unit
) {
    val metrics = yCommonMetrics()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = !fullScreen
        )
    ) {
        Surface(
            modifier = if (fullScreen) modifier.fillMaxSize()
            else modifier.fillMaxWidth(0.92f).heightIn(min = 240.dp, max = 720.dp),
            shape = if (fullScreen) RoundedCornerShape(0.dp) else MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            val columnModifier = if (fullScreen) {
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .padding(metrics.cardPaddingH.dp)
            } else {
                Modifier.fillMaxWidth().padding(metrics.cardPaddingH.dp)
            }
            Column(columnModifier) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().padding(vertical = metrics.cardGap.dp),
                    content = content
                )
                if (actions.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        actions.forEach { action ->
                            TextButton(
                                onClick = { action.onClick.run(); onDismiss() },
                                enabled = action.enabled
                            ) { Text(action.label, color = hostedToneColor(action.tone)) }
                        }
                    }
                }
            }
        }
    }
}
