package com.yagay.common.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yagay.common.hosted.YHostedKeyValue
import com.yagay.common.hosted.YHostedListItem
import com.yagay.common.hosted.YHostedMetric
import com.yagay.common.hosted.YHostedTone

@Composable
internal fun hostedToneColor(tone: YHostedTone): Color {
    val appearance = LocalYCommonAppearance.current
    return when (tone) {
        YHostedTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
        YHostedTone.ACCENT, YHostedTone.INFO -> MaterialTheme.colorScheme.primary
        YHostedTone.SUCCESS -> appearance?.let { Color(it.success) } ?: MaterialTheme.colorScheme.primary
        YHostedTone.WARNING -> appearance?.let { Color(it.warning) } ?: MaterialTheme.colorScheme.tertiary
        YHostedTone.DANGER -> MaterialTheme.colorScheme.error
    }
}

/** Compose parity for hosted metric tiles. */
@Composable
fun YHostedMetricGrid(metrics: List<YHostedMetric>, modifier: Modifier = Modifier, columns: Int = 2) {
    val cols = columns.coerceIn(1, 4)
    Column(
        modifier.padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonCardPaddingV().dp),
        verticalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)
    ) {
        metrics.chunked(cols).forEach { chunk ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
                chunk.forEach { metric ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(yCommonControlRadius().dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        tonalElevation = 0.dp
                    ) {
                        Column(Modifier.padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp)) {
                            Text(
                                metric.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                metric.value,
                                style = MaterialTheme.typography.titleMedium,
                                color = hostedToneColor(metric.tone)
                            )
                            if (metric.caption.isNotBlank()) {
                                Text(
                                    metric.caption,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                repeat(cols - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun YHostedKeyValueRow(item: YHostedKeyValue, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            item.label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(item.value, style = MaterialTheme.typography.labelLarge, color = hostedToneColor(item.tone))
    }
}

@Composable
fun YHostedBanner(
    text: String,
    tone: YHostedTone = YHostedTone.NEUTRAL,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            Modifier.padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonCardPaddingV().dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = hostedToneColor(tone)
            )
            if (actionLabel != null && onAction != null) TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun YHostedEmptyState(
    title: String,
    summary: String = "",
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier.fillMaxWidth().padding(yCommonTouchTarget().dp / 2),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        YIcon("info")
        Text(title, Modifier.padding(top = yCommonCardGap().dp), style = MaterialTheme.typography.titleMedium)
        if (summary.isNotBlank()) {
            Text(
                summary,
                Modifier.padding(top = yCommonLabelGap().dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction, modifier = Modifier.padding(top = yCommonCardGap().dp)) { Text(actionLabel) }
        }
    }
}

@Composable
fun YHostedSegmented(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)
    ) {
        labels.forEachIndexed { index, label ->
            FilterChip(selected = index == selected, onClick = { onSelect(index) }, label = { Text(label, maxLines = 1) })
        }
    }
}

@Composable
fun YHostedLogView(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier.padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        SelectionContainer {
            Text(
                text,
                modifier = Modifier.padding(yCommonCardPaddingV().dp).horizontalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun YHostedRichList(items: List<YHostedListItem>, modifier: Modifier = Modifier, onItemClick: ((Int) -> Unit)? = null) {
    Column(modifier.fillMaxWidth()) {
        items.forEachIndexed { index, item ->
            ListItem(
                headlineContent = {
                    Text(
                        item.title,
                        color = if (item.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                supportingContent = if (item.summary.isNotBlank()) ({ Text(item.summary) }) else null,
                leadingContent = item.icon?.takeIf { it.isNotBlank() }?.let { icon -> { YIcon(icon) } },
                trailingContent = {
                    if (item.badge.isNotBlank() || item.value.isNotBlank()) {
                        Text(
                            item.badge.ifBlank { item.value },
                            color = hostedToneColor(item.badgeTone),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                },
                modifier = if (onItemClick != null) Modifier.clickable(enabled = item.enabled) { onItemClick(index) } else Modifier,
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }
    }
}
