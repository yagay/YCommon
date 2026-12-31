package com.yagay.common.compose

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yagay.common.hosted.YHostedAction
import com.yagay.common.hosted.YHostedAppEntry
import com.yagay.common.hosted.YHostedBackupStep
import com.yagay.common.hosted.YHostedChartSeries
import com.yagay.common.hosted.YHostedDiffItem
import com.yagay.common.hosted.YHostedDownloadItem
import com.yagay.common.hosted.YHostedEvidenceItem
import com.yagay.common.hosted.YHostedFieldType
import com.yagay.common.hosted.YHostedFileEntry
import com.yagay.common.hosted.YHostedFilterChip
import com.yagay.common.hosted.YHostedSchemaField
import com.yagay.common.hosted.YHostedFormSchema
import com.yagay.common.hosted.YHostedLogEntry
import com.yagay.common.hosted.YHostedLogLevel
import com.yagay.common.hosted.YHostedMediaItem
import com.yagay.common.hosted.YHostedMetric
import com.yagay.common.hosted.YHostedNavItem
import com.yagay.common.hosted.YHostedPermissionGroup
import com.yagay.common.hosted.YHostedPickerOption
import com.yagay.common.hosted.YHostedTone
import com.yagay.common.hosted.YHostedUpdateInfo
import com.yagay.common.hosted.YImageLoader
import com.yagay.common.ui.R as UiR
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Plugin identity shown by the shared plugin navigation shell. Host-level navigation never uses this. */
data class YHostedPluginChrome(val id: String, val name: String, val category: String = "")

val LocalYHostedPluginChrome = staticCompositionLocalOf<YHostedPluginChrome?> { null }

@Composable
fun YHostedTabStrip(items: List<YHostedNavItem>, selectedId: String?, modifier: Modifier = Modifier, onSelect: (YHostedNavItem) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = yCommonControlGap().dp, vertical = yCommonLabelGap().dp),
            horizontalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)
        ) {
            items.forEach { item ->
                val active = item.id == selectedId
                val content = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                Surface(
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.clickable { onSelect(item) }
                ) {
                    Box {
                        Column(
                            Modifier.widthIn(min = 88.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            YIcon(item.icon, Modifier.size(22.dp), if (active) MaterialTheme.colorScheme.primary else content)
                            Text(
                                if (item.badge.isBlank()) item.title else "${item.title} ${item.badge}",
                                style = if (active) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = content,
                                maxLines = 1
                            )
                        }
                        if (active) {
                            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.primary))
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
fun YHostedNavigationShell(
    items: List<YHostedNavItem>,
    selectedId: String?,
    modifier: Modifier = Modifier,
    onSelect: (YHostedNavItem) -> Unit,
    content: @Composable (String?) -> Unit
) {
    val pluginChrome = LocalYHostedPluginChrome.current
    if (pluginChrome != null) {
        YHostedPluginNavigationShell(items, selectedId, modifier, onSelect, pluginChrome, content)
        return
    }
    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val wide = maxWidth >= 720.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(Modifier.width(80.dp).padding(vertical = yCommonRowVertical().dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        items.forEach { item ->
                            val active = item.id == selectedId
                            Surface(
                                color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.padding(yCommonLabelGap().dp).clickable { onSelect(item) }
                            ) {
                                val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                Column(Modifier.padding(horizontal = yCommonCardPaddingV().dp, vertical = yCommonRowVertical().dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    YIcon(item.icon, Modifier.size(yCommonIconSize().dp), tint)
                                    Text(item.title, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                                    if (item.badge.isNotBlank()) Text(item.badge, style = MaterialTheme.typography.labelSmall, color = tint)
                                }
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxSize()) { CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { content(selectedId) } }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) { CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { content(selectedId) } }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        items.forEach { item ->
                            val active = item.id == selectedId
                            val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(
                                Modifier.weight(1f).clickable { onSelect(item) }.padding(vertical = yCommonRowVertical().dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                YIcon(item.icon, Modifier.size(yCommonIconSize().dp), tint)
                                Text(item.title, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                                if (item.badge.isNotBlank()) Text(item.badge, style = MaterialTheme.typography.labelSmall, color = tint)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YHostedPluginNavigationShell(
    items: List<YHostedNavItem>,
    selectedId: String?,
    modifier: Modifier = Modifier,
    onSelect: (YHostedNavItem) -> Unit,
    chrome: YHostedPluginChrome,
    content: @Composable (String?) -> Unit
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = yCommonLabelGap().dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.fillMaxSize()) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonLabelGap().dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(yCommonControlGap().dp)
                        ) {
                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
                                Text(
                                    stringResource(UiR.string.yc_plugin_badge),
                                    modifier = Modifier.padding(horizontal = yCommonLabelGap().dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1
                                )
                            }
                            YIcon("layers", Modifier.size(yCommonSmallIconSize().dp), MaterialTheme.colorScheme.primary)
                            Text(
                                chrome.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (chrome.category.isNotBlank()) {
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                                    Text(
                                        chrome.category,
                                        modifier = Modifier.padding(horizontal = yCommonLabelGap().dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        YHostedTabStrip(items, selectedId, onSelect = onSelect)
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { content(selectedId) }
                }
            }
        }
    }
}

@Composable
fun YHostedSplitLayout(
    modifier: Modifier = Modifier,
    breakpoint: Dp = 720.dp,
    showDetail: Boolean = true,
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth >= breakpoint) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(340.dp).fillMaxSize()) { list() }
                Box(Modifier.width(1.dp).fillMaxSize().background(MaterialTheme.colorScheme.outlineVariant))
                Box(Modifier.weight(1f).fillMaxSize()) { detail() }
            }
        } else {
            if (showDetail) detail() else list()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YHostedBottomSheet(title: String, onDismiss: () -> Unit, actions: List<YHostedAction> = emptyList(), content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(yCommonPagePadding().dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(yCommonCardGap().dp))
            content()
            if (actions.isNotEmpty()) {
                Spacer(Modifier.height(yCommonCardGap().dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    actions.forEach { action ->
                        TextButton(onClick = { action.onClick.run(); onDismiss() }, enabled = action.enabled) { Text(action.label) }
                    }
                }
            }
        }
    }
}

@Composable
fun YHostedActionSheet(title: String, items: List<YHostedAction>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                items.forEach { action ->
                    TextButton(onClick = { action.onClick.run(); onDismiss() }, enabled = action.enabled, modifier = Modifier.fillMaxWidth()) {
                        Text(action.label, modifier = Modifier.fillMaxWidth(), color = hostedToneColor(action.tone))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun YHostedRichGrid(
    items: List<YHostedMediaItem>,
    modifier: Modifier = Modifier,
    columns: Int = 2,
    selectedIds: Set<String> = emptySet(),
    onSelectedChange: (Set<String>) -> Unit = {},
    onItemClick: (Int, YHostedMediaItem) -> Unit = { _, _ -> },
    onLoadMore: (() -> Unit)? = null,
    onItemLongClick: ((Int, YHostedMediaItem) -> Unit)? = null,
    selectionMode: Boolean = false,
    onMove: ((Int, Int) -> Unit)? = null,
    onSwipe: ((Int, YHostedMediaItem) -> Unit)? = null
) {
    val cols = columns.coerceIn(1, 4)
    val gridState = rememberLazyGridState()
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragDelta by remember { mutableStateOf(Offset.Zero) }
    val swipeThreshold = with(LocalDensity.current) { 80.dp.toPx() }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(cols),
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(yCommonCardGap().dp),
        verticalArrangement = Arrangement.spacedBy(yCommonCardGap().dp),
        horizontalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)
    ) {
        gridItemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            val selected = item.id in selectedIds
            val dragModifier = if (onMove != null && onItemLongClick == null) Modifier.pointerInput(item.id, items) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { draggingId = item.id; dragDelta = Offset.Zero },
                    onDrag = { change, amount ->
                        change.consume()
                        dragDelta += amount
                        val info = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == item.id }
                        if (info != null) {
                            val cx = info.offset.x + info.size.width / 2f + dragDelta.x
                            val cy = info.offset.y + info.size.height / 2f + dragDelta.y
                            val target = gridState.layoutInfo.visibleItemsInfo.firstOrNull { other ->
                                other.key != item.id && other.key is String &&
                                    cx >= other.offset.x && cx <= other.offset.x + other.size.width &&
                                    cy >= other.offset.y && cy <= other.offset.y + other.size.height
                            }
                            if (target != null) {
                                val from = items.indexOfFirst { it.id == item.id }
                                val to = items.indexOfFirst { it.id == target.key }
                                if (from >= 0 && to >= 0 && from != to) {
                                    onMove?.invoke(from, to)
                                    dragDelta = Offset.Zero
                                }
                            }
                        }
                    },
                    onDragEnd = { draggingId = null; dragDelta = Offset.Zero },
                    onDragCancel = { draggingId = null; dragDelta = Offset.Zero }
                )
            } else Modifier
            val swipeModifier = if (onSwipe != null) Modifier.pointerInput(item.id) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onHorizontalDrag = { change, amount ->
                        dx += amount
                        if (abs(dx) > 8f) change.consume()
                    },
                    onDragEnd = {
                        if (abs(dx) >= swipeThreshold) onSwipe?.invoke(index, item)
                        dx = 0f
                    },
                    onDragCancel = { dx = 0f }
                )
            } else Modifier
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .then(dragModifier)
                    .then(swipeModifier)
                    .graphicsLayer {
                        if (draggingId == item.id) {
                            translationX = dragDelta.x
                            translationY = dragDelta.y
                            alpha = 0.85f
                        }
                    }
                    .combinedClickable(enabled = item.enabled, onClick = {
                        if (selectionMode) {
                            if (selected) onSelectedChange(selectedIds - item.id) else onSelectedChange(selectedIds + item.id)
                        }
                        onItemClick(index, item)
                    }, onLongClick = {
                        if (onItemLongClick != null) onItemLongClick(index, item)
                        else if (onMove == null) {
                            if (selected) onSelectedChange(selectedIds - item.id) else onSelectedChange(selectedIds + item.id)
                        }
                    })
            ) {
                Column(Modifier.padding(yCommonCardGap().dp)) {
                    Box(Modifier.fillMaxWidth().height(96.dp).background(MaterialTheme.colorScheme.surface)) {
                        if (item.imageUrl.isNotBlank()) {
                            YHostedImage(item.imageUrl, Modifier.fillMaxSize())
                        } else {
                            YIcon(
                                item.icon ?: "file",
                                Modifier.align(Alignment.Center).size(yCommonIconSize().dp * 1.5f),
                                MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            YIcon(
                                "check",
                                Modifier.align(Alignment.TopEnd).padding(yCommonLabelGap().dp).size(yCommonIconSize().dp),
                                MaterialTheme.colorScheme.primary
                            )
                        }
                        if (item.badge.isNotBlank()) Text(item.badge, Modifier.align(Alignment.TopStart).padding(yCommonLabelGap().dp), style = MaterialTheme.typography.labelSmall, color = hostedToneColor(item.badgeTone))
                    }
                    Text(item.title, Modifier.padding(top = yCommonCardGap().dp), style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    if (item.subtitle.isNotBlank()) Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    if (item.progress in 0..100) {
                        LinearProgressIndicator(progress = { item.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = yCommonLabelGap().dp))
                    }
                }
            }
        }
        if (onLoadMore != null && items.isNotEmpty()) {
            item(span = { GridItemSpan(cols) }) {
                TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(UiR.string.yc_hosted_load_more)) }
            }
        }
    }
}

@Composable
fun YHostedSelectionBar(selectedCount: Int, total: Int, modifier: Modifier = Modifier, onSelectAll: () -> Unit = {}, onClear: () -> Unit = {}, actions: List<YHostedAction> = emptyList()) {
    if (selectedCount <= 0) return
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonCardGap().dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${stringResource(UiR.string.yc_hosted_selected)} $selectedCount/$total", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = onSelectAll) { Text(stringResource(UiR.string.yc_hosted_all)) }
            TextButton(onClick = onClear) { Text(stringResource(UiR.string.yc_hosted_clear)) }
            actions.forEach { action ->
                TextButton(onClick = { action.onClick.run() }, enabled = action.enabled) { Text(action.label) }
            }
        }
    }
}

@Composable
fun YHostedSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    chips: List<YHostedFilterChip> = emptyList(),
    onFilter: (String) -> Unit = {},
    sortOptions: List<String> = emptyList(),
    onSort: (String) -> Unit = {},
    selectedSort: String? = null
) {
    Column(modifier.fillMaxWidth().padding(horizontal = yCommonControlGap().dp, vertical = yCommonLabelGap().dp)) {
        OutlinedTextField(value = query, onValueChange = onQueryChange, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(UiR.string.yc_hosted_search)) })
        if (chips.isNotEmpty() || sortOptions.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = yCommonLabelGap().dp), horizontalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
                chips.forEach { chip ->
                    FilterChip(selected = chip.selected, onClick = { onFilter(chip.id) }, label = {
                        Text(if (chip.count >= 0) "${chip.label} ${chip.count}" else chip.label)
                    })
                }
                sortOptions.forEach { option ->
                    FilterChip(selected = option == selectedSort, onClick = { onSort(option) }, label = { Text(option) })
                }
            }
        }
    }
}

@Composable
fun YHostedLineChart(series: List<YHostedChartSeries>, modifier: Modifier = Modifier, labels: List<String> = emptyList()) {
    val palette = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.error, Color(0xFF8B5CF6))
    val axisColor = MaterialTheme.colorScheme.outline
    Canvas(modifier.fillMaxWidth().height(180.dp).padding(yCommonCardGap().dp)) {
        val maxValue = (series.flatMap { it.values }.maxOrNull() ?: 1f).coerceAtLeast(0.001f)
        val count = series.maxOfOrNull { it.values.size } ?: 0
        drawLine(axisColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1f)
        if (count < 2) return@Canvas
        series.forEachIndexed { index, item ->
            if (item.values.size < 2) return@forEachIndexed
            val color = item.color?.let { Color(it) } ?: palette[index % palette.size]
            val path = Path()
            item.values.forEachIndexed { i, value ->
                val x = size.width * i / (item.values.size - 1).coerceAtLeast(1)
                val y = size.height * (1f - (value / maxValue).coerceIn(0f, 1f))
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = 4f))
        }
    }
    if (labels.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = yCommonControlGap().dp), horizontalArrangement = Arrangement.spacedBy(yCommonSectionGap().dp)) {
            labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
fun YHostedBarChart(values: List<Float>, modifier: Modifier = Modifier, labels: List<String> = emptyList()) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().height(150.dp).padding(yCommonCardGap().dp)) {
        if (values.isEmpty()) return@Canvas
        val maxValue = (values.maxOrNull() ?: 1f).coerceAtLeast(0.001f)
        val slot = size.width / values.size
        val barWidth = slot * 0.62f
        values.forEachIndexed { index, value ->
            val height = size.height * (value / maxValue).coerceIn(0f, 1f)
            drawRect(color, topLeft = Offset(slot * index + (slot - barWidth) / 2f, size.height - height), size = androidx.compose.ui.geometry.Size(barWidth, height))
        }
    }
    if (labels.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = yCommonControlGap().dp), horizontalArrangement = Arrangement.spacedBy(yCommonSectionGap().dp)) {
            labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
fun YHostedGauge(value: Float, modifier: Modifier = Modifier, max: Float = 100f, label: String = "", unit: String = "") {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(yCommonCardPaddingV().dp)) {
            val stroke = 18f
            drawArc(track, 135f, 270f, false, style = Stroke(stroke), topLeft = Offset(stroke, stroke), size = androidx.compose.ui.geometry.Size(size.width - stroke * 2, size.height - stroke * 2))
            drawArc(accent, 135f, 270f * (value / max.coerceAtLeast(0.001f)).coerceIn(0f, 1f), false, style = Stroke(stroke), topLeft = Offset(stroke, stroke), size = androidx.compose.ui.geometry.Size(size.width - stroke * 2, size.height - stroke * 2))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${value.toInt()}${if (unit.isBlank()) "" else " $unit"}", style = MaterialTheme.typography.headlineSmall)
            if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun YHostedLogcatView(entries: List<YHostedLogEntry>, modifier: Modifier = Modifier, onClear: () -> Unit = {}) {
    var minLevel by remember { mutableStateOf(YHostedLogLevel.VERBOSE) }
    var query by remember { mutableStateOf("") }
    val allLabel = stringResource(UiR.string.yc_hosted_all)
    val visible = remember(entries, minLevel, query) {
        entries.filter { it.level.ordinal >= minLevel.ordinal && (query.isBlank() || it.message.contains(query, true) || it.tag.contains(query, true)) }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)) {
            listOf(YHostedLogLevel.VERBOSE to allLabel, YHostedLogLevel.INFO to "INFO", YHostedLogLevel.WARN to "WARN", YHostedLogLevel.ERROR to "ERROR").forEach { (level, label) ->
                FilterChip(selected = minLevel == level, onClick = { minLevel = level }, label = { Text(label) })
            }
            TextButton(onClick = onClear) { Text(stringResource(UiR.string.yc_hosted_clear)) }
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(UiR.string.yc_hosted_search)) })
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().height(240.dp)) {
            LazyColumn(Modifier.padding(yCommonCardGap().dp)) {
                items(visible) { entry ->
                    val color = when (entry.level) {
                        YHostedLogLevel.ERROR -> MaterialTheme.colorScheme.error
                        YHostedLogLevel.WARN -> MaterialTheme.colorScheme.tertiary
                        YHostedLogLevel.INFO -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text("${entry.timestamp} ${entry.level.name.first()} ${entry.tag}: ${entry.message}", color = color, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
            }
        }
    }
}

@Composable
fun YHostedJsonTreeView(json: String, modifier: Modifier = Modifier) {
    val parsed = remember(json) {
        try {
            val trimmed = json.trim()
            if (trimmed.startsWith("[")) org.json.JSONArray(trimmed) else org.json.JSONObject(trimmed)
        } catch (_: Exception) { json }
    }
    val collapsed = remember(json) { mutableStateMapOf<String, Boolean>() }
    val rows = remember(parsed, collapsed.toMap()) {
        val out = mutableListOf<Triple<String, Any?, Int>>()
        fun add(path: String, key: String, value: Any?, depth: Int) {
            val container = value is org.json.JSONObject || value is org.json.JSONArray
            val open = !(collapsed[path] ?: false)
            val label = when (value) {
                is org.json.JSONObject, is org.json.JSONArray -> {
                    val size = if (value is org.json.JSONObject) value.length() else (value as org.json.JSONArray).length()
                    val prefix = if (open) "▾ " else "▸ "
                    prefix + key + " " + (if (value is org.json.JSONObject) "{" else "[") + size + (if (value is org.json.JSONObject) "}" else "]")
                }
                else -> if (key.isEmpty()) org.json.JSONObject.quote(value?.toString() ?: "null") else key + ": " + org.json.JSONObject.quote(value?.toString() ?: "null")
            }
            out.add(Triple(path, label, depth))
            if (container && open) {
                if (value is org.json.JSONObject) {
                    val names = value.keys()
                    while (names.hasNext()) {
                        val name = names.next()
                        add(path + "/" + name, name, value.opt(name), depth + 1)
                    }
                } else if (value is org.json.JSONArray) {
                    for (i in 0 until value.length()) add(path + "/" + i, "[$i]", value.opt(i), depth + 1)
                }
            }
        }
        if (parsed is org.json.JSONObject || parsed is org.json.JSONArray) add("root", "", parsed, 0)
        out
    }
    Surface(
        modifier.padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp).fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        if (rows.isEmpty()) {
            Text(json, Modifier.padding(yCommonCardPaddingV().dp), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
        } else {
            Column(Modifier.fillMaxWidth().padding(yCommonCardGap().dp)) {
                rows.forEach { (path, label, depth) ->
                    val key = label.toString()
                    val container = key.startsWith("▾ ") || key.startsWith("▸ ")
                    Text(
                        text = label.toString(),
                        modifier = Modifier.fillMaxWidth().padding(start = (depth * 14).dp).then(if (container) Modifier.clickable { collapsed[path] = !(collapsed[path] ?: false) } else Modifier).padding(vertical = 2.dp),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (container) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun YHostedEvidenceView(items: List<YHostedEvidenceItem>, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonCardPaddingV().dp),
        verticalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)
    ) {
        items.groupBy { it.group }.forEach { (group, entries) ->
            if (group.isNotBlank()) {
                Text(
                    group,
                    modifier = Modifier.padding(top = yCommonLabelGap().dp, bottom = yCommonLabelGap().dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
                entries.forEach { item ->
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(
                            Modifier.fillMaxWidth().padding(
                                horizontal = yCommonCardPaddingH().dp,
                                vertical = yCommonRowVertical().dp
                            )
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(hostedToneColor(item.tone), CircleShape))
                                Text(
                                    item.title,
                                    Modifier.padding(start = yCommonControlGap().dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = hostedToneColor(item.tone)
                                )
                            }
                            if (item.detail.isNotBlank()) {
                                Text(
                                    item.detail,
                                    Modifier.padding(start = 8.dp + yCommonControlGap().dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YHostedDiffView(items: List<YHostedDiffItem>, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp),
        verticalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)
    ) {
        items.forEach { item ->
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(
                    Modifier.fillMaxWidth().padding(
                        horizontal = yCommonCardPaddingH().dp,
                        vertical = yCommonRowVertical().dp
                    )
                ) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                    if (item.changed) {
                        Text("- ${item.before}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Text("+ ${item.after}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(item.before.ifBlank { item.after }, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun YHostedPermissionCenter(groups: List<YHostedPermissionGroup>, modifier: Modifier = Modifier, onRefresh: (() -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = yCommonPagePadding().dp, vertical = yCommonCardGap().dp),
        verticalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val all = groups.flatMap { it.items }
            Text("${stringResource(UiR.string.yc_hosted_permissions)} ${all.count { it.granted }}/${all.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (onRefresh != null) TextButton(onClick = onRefresh) { Text(stringResource(UiR.string.yc_hosted_refresh)) }
        }
        groups.forEach { group ->
            if (group.title.isNotBlank()) Text(group.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth()) {
                    group.items.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth().padding(
                                horizontal = yCommonCardPaddingH().dp,
                                vertical = yCommonRowVertical().dp
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall)
                                if (item.description.isNotBlank()) Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(if (item.granted) stringResource(UiR.string.yc_hosted_ok) else "!", color = if (item.granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                            item.onAction?.let { action -> TextButton(onClick = { action.run() }) { Text(item.actionLabel.ifBlank { stringResource(UiR.string.yc_hosted_fix) }) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YHostedDatePickerDialog(initialMillis: Long, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val calendar = remember(initialMillis) { java.util.Calendar.getInstance().apply { timeInMillis = if (initialMillis > 0) initialMillis else System.currentTimeMillis() } }
    var year by remember(initialMillis) { mutableStateOf(calendar.get(java.util.Calendar.YEAR).toString()) }
    var month by remember(initialMillis) { mutableStateOf((calendar.get(java.util.Calendar.MONTH) + 1).toString()) }
    var day by remember(initialMillis) { mutableStateOf(calendar.get(java.util.Calendar.DAY_OF_MONTH).toString()) }
    val y = year.toIntOrNull()
    val m = month.toIntOrNull()
    val d = day.toIntOrNull()
    val valid = y != null && m != null && d != null && y in 1900..2200 && m in 1..12 &&
        d in 1..java.time.YearMonth.of(y, m).lengthOfMonth()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiR.string.yc_hosted_pick_date)) },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(yCommonControlGap().dp)) {
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text(stringResource(UiR.string.yc_date_year)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = month,
                    onValueChange = { month = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text(stringResource(UiR.string.yc_date_month)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = day,
                    onValueChange = { day = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text(stringResource(UiR.string.yc_date_day)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val result = java.util.Calendar.getInstance().apply {
                    clear()
                    set(y!!, m!! - 1, d!!)
                }
                onPicked(result.timeInMillis)
            }) { Text(stringResource(UiR.string.yc_hosted_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
fun YHostedTimePickerDialog(initialMinutes: Int = -1, onPicked: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var hour by remember(initialMinutes) { mutableStateOf((if (initialMinutes >= 0) initialMinutes / 60 else 0).toString()) }
    var minute by remember(initialMinutes) { mutableStateOf((if (initialMinutes >= 0) initialMinutes % 60 else 0).toString()) }
    val h = hour.toIntOrNull()
    val m = minute.toIntOrNull()
    val valid = h != null && m != null && h in 0..23 && m in 0..59
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiR.string.yc_hosted_pick_time)) },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(yCommonControlGap().dp)) {
                OutlinedTextField(
                    value = hour,
                    onValueChange = { hour = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text(stringResource(UiR.string.yc_time_hour)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = minute,
                    onValueChange = { minute = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text(stringResource(UiR.string.yc_time_minute)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onPicked(h!!, m!!) }) { Text(stringResource(UiR.string.yc_hosted_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
fun YHostedColorPickerDialog(initialColor: Int, onPicked: (Int) -> Unit, onDismiss: () -> Unit) {
    val palette = remember { listOf(0xFF000000, 0xFFE53935, 0xFF1E88E5, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA, 0xFF00ACC1, 0xFFFFFFFF).map { it.toInt() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiR.string.yc_hosted_color)) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
                    palette.take(4).forEach { color ->
                        Box(Modifier.width(yCommonChipHeight().dp).height(yCommonChipHeight().dp).background(Color(color)).clickable { onPicked(color) })
                    }
                }
                Spacer(Modifier.height(yCommonCardGap().dp))
                Row(horizontalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
                    palette.drop(4).forEach { color ->
                        Box(Modifier.width(yCommonChipHeight().dp).height(yCommonChipHeight().dp).background(Color(color)).clickable { onPicked(color) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
fun YHostedKeyCaptureDialog(onCaptured: (Int, String) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(20.dp).focusRequester(focus).focusable().onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp) {
                    onCaptured(event.key.nativeKeyCode, event.key.toString())
                    true
                } else true
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(UiR.string.yc_hosted_key_capture), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(yCommonCardGap().dp))
                TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
fun YHostedSchemaFormDialog(schema: YHostedFormSchema, initial: Map<String, String> = emptyMap(), onSave: (Map<String, String>) -> Unit, onDismiss: () -> Unit, onTest: ((Map<String, String>) -> Unit)? = null) {
    val values = remember { mutableStateMapOf<String, String>().apply { schema.fields.forEach { put(it.id, initial[it.id] ?: it.defaultValue) } } }
    val errors = remember { mutableStateMapOf<String, String>() }
    var dateField by remember { mutableStateOf<YHostedSchemaField?>(null) }
    var timeField by remember { mutableStateOf<YHostedSchemaField?>(null) }
    var colorField by remember { mutableStateOf<YHostedSchemaField?>(null) }
    val requiredMessage = stringResource(UiR.string.yc_hosted_required)
    val numberMessage = stringResource(UiR.string.yc_hosted_number_expected)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(schema.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (schema.note.isNotBlank()) Text(schema.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                schema.fields.forEach { field ->
                    if (field.type == YHostedFieldType.SECTION) {
                        Text(field.label, Modifier.padding(top = yCommonCardGap().dp), style = MaterialTheme.typography.labelLarge)
                        return@forEach
                    }
                    val visible = field.visibleWhenField.isBlank() || values[field.visibleWhenField] == field.visibleWhenValue
                    if (!visible) return@forEach
                    Column(Modifier.fillMaxWidth().padding(vertical = yCommonLabelGap().dp)) {
                        when (field.type) {
                            YHostedFieldType.SWITCH -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(field.label, Modifier.weight(1f))
                                YCompactSwitch(
                                    checked = values[field.id] == "true",
                                    onCheckedChange = { values[field.id] = it.toString() }
                                )
                            }
                            YHostedFieldType.CHOICE -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)) {
                                    field.options.forEach { option ->
                                        FilterChip(selected = values[field.id] == option, onClick = { values[field.id] = option }, label = { Text(option) })
                                    }
                                }
                            }
                            YHostedFieldType.MULTI_CHOICE -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                val selected = values[field.id].orEmpty().split(",").filter { it.isNotBlank() }.toSet()
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)) {
                                    field.options.forEach { option ->
                                        FilterChip(selected = option in selected, onClick = {
                                            val next = if (option in selected) selected - option else selected + option
                                            values[field.id] = next.joinToString(",")
                                        }, label = { Text(option) })
                                    }
                                }
                            }
                            YHostedFieldType.SLIDER -> {
                                Text("${field.label}: ${values[field.id]}", style = MaterialTheme.typography.labelMedium)
                                val steps = (((field.max - field.min) / field.step.coerceAtLeast(1)) - 1).coerceAtLeast(0)
                                Slider(value = (values[field.id] ?: "").toFloatOrNull() ?: field.min.toFloat(), onValueChange = { values[field.id] = it.toInt().toString() }, valueRange = field.min.toFloat()..field.max.toFloat(), steps = steps)
                            }
                            YHostedFieldType.DATE -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                val raw = values[field.id].orEmpty()
                                val shown = raw.toLongOrNull()?.takeIf { it > 0 }?.let { java.text.DateFormat.getDateInstance().format(java.util.Date(it)) } ?: stringResource(UiR.string.yc_hosted_pick_date)
                                TextButton(onClick = { dateField = field }, modifier = Modifier.fillMaxWidth()) { Text(shown) }
                            }
                            YHostedFieldType.TIME -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                val shown = values[field.id].orEmpty().ifBlank { stringResource(UiR.string.yc_hosted_pick_time) }
                                TextButton(onClick = { timeField = field }, modifier = Modifier.fillMaxWidth()) { Text(shown) }
                            }
                            YHostedFieldType.COLOR -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                val shown = values[field.id].orEmpty().ifBlank { stringResource(UiR.string.yc_hosted_color) }
                                TextButton(onClick = { colorField = field }, modifier = Modifier.fillMaxWidth()) { Text(shown) }
                            }
                            else -> OutlinedTextField(
                                value = values[field.id].orEmpty(),
                                onValueChange = { values[field.id] = it },
                                label = { Text(field.label + if (field.required) " *" else "") },
                                isError = errors[field.id] != null,
                                supportingText = errors[field.id]?.let { message -> { Text(message) } },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                errors.clear()
                var valid = true
                schema.fields.forEach { field ->
                    if (field.type == YHostedFieldType.SECTION) return@forEach
                    val value = values[field.id].orEmpty()
                    val message = when {
                        field.required && value.isBlank() && field.type != YHostedFieldType.SWITCH -> requiredMessage
                        field.type == YHostedFieldType.NUMBER && value.isNotBlank() && value.toDoubleOrNull() == null -> numberMessage
                        field.validator != null -> field.validator?.invoke(value).orEmpty()
                        else -> ""
                    }
                    if (message.isNotBlank()) { errors[field.id] = message; valid = false }
                }
                if (valid) onSave(values.toMap())
            }) { Text(stringResource(UiR.string.yc_hosted_save)) }
        },
        dismissButton = {
            Row {
                if (onTest != null) TextButton(onClick = { onTest(values.toMap()) }) { Text(stringResource(UiR.string.yc_hosted_test)) }
                TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
            }
        }
    )
    dateField?.let { field ->
        YHostedDatePickerDialog(
            initialMillis = values[field.id].orEmpty().toLongOrNull() ?: 0L,
            onPicked = { values[field.id] = it.toString(); dateField = null },
            onDismiss = { dateField = null }
        )
    }
    timeField?.let { field ->
        val raw = values[field.id].orEmpty()
        val initialMinutes = raw.split(":").takeIf { it.size == 2 }?.let { parts ->
            val h = parts[0].toIntOrNull(); val m = parts[1].toIntOrNull()
            if (h != null && m != null) h * 60 + m else -1
        } ?: -1
        YHostedTimePickerDialog(
            initialMinutes = initialMinutes,
            onPicked = { h, m -> values[field.id] = String.format(Locale.US, "%02d:%02d", h, m); timeField = null },
            onDismiss = { timeField = null }
        )
    }
    colorField?.let { field ->
        YHostedColorPickerDialog(
            initialColor = 0,
            onPicked = { color -> values[field.id] = String.format("#%08X", color); colorField = null },
            onDismiss = { colorField = null }
        )
    }
}

@Composable
fun YHostedCodeEditor(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit, readOnly: Boolean = false) {
    var text by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().height(520.dp)) {
            Column(Modifier.padding(yCommonPagePadding().dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = text, onValueChange = { if (!readOnly) text = it }, readOnly = readOnly, modifier = Modifier.weight(1f).fillMaxWidth().padding(top = yCommonCardGap().dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
                    if (!readOnly) TextButton(onClick = { onSave(text) }) { Text(stringResource(UiR.string.yc_hosted_save)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun YHostedFileExplorer(
    entries: List<YHostedFileEntry>,
    modifier: Modifier = Modifier,
    path: String = "/",
    onNavigate: (YHostedFileEntry) -> Unit = {},
    onOpen: (YHostedFileEntry) -> Unit = {},
    onRefresh: () -> Unit = {},
    onDownload: (YHostedFileEntry) -> Unit = {},
    onDelete: ((YHostedFileEntry) -> Unit)? = null,
    onRename: ((YHostedFileEntry) -> Unit)? = null,
    onCreateFolder: (() -> Unit)? = null,
    onUpload: (() -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    val filtered = remember(entries, query) {
        entries.filter { query.isBlank() || it.name.contains(query, true) || it.path.contains(query, true) }
    }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(yCommonCardGap().dp), verticalAlignment = Alignment.CenterVertically) {
            Text(path, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = onRefresh) { Text(stringResource(UiR.string.yc_hosted_refresh)) }
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = yCommonControlGap().dp), singleLine = true, label = { Text(stringResource(UiR.string.yc_hosted_search)) })
        if (onCreateFolder != null || onUpload != null || (onDelete != null && selected.isNotEmpty()) || (onRename != null && selected.size == 1)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = yCommonControlGap().dp), horizontalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)) {
                if (onCreateFolder != null) TextButton(onClick = onCreateFolder) { Text(stringResource(UiR.string.yc_hosted_new_folder)) }
                if (onUpload != null) TextButton(onClick = onUpload) { Text(stringResource(UiR.string.yc_hosted_upload)) }
                if (onRename != null && selected.size == 1) {
                    val target = entries.firstOrNull { it.id in selected }
                    if (target != null) TextButton(onClick = { onRename(target); selected = emptySet() }) { Text(stringResource(UiR.string.yc_hosted_rename)) }
                }
                if (onDelete != null && selected.isNotEmpty()) {
                    TextButton(onClick = { entries.filter { it.id in selected }.forEach(onDelete); selected = emptySet() }) { Text(stringResource(UiR.string.yc_hosted_delete)) }
                }
            }
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(filtered, key = { it.id }) { entry ->
                Row(Modifier.fillMaxWidth().combinedClickable(
                    onClick = { if (entry.directory) onNavigate(entry) else onOpen(entry) },
                    onLongClick = { selected = if (entry.id in selected) selected - entry.id else selected + entry.id }
                ).padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp), verticalAlignment = Alignment.CenterVertically) {
                    YCompactCheckbox(checked = entry.id in selected, onCheckedChange = { checked -> selected = if (checked) selected + entry.id else selected - entry.id })
                    YIcon(if (entry.directory) "folder" else "file", Modifier.size(yCommonIconSize().dp))
                    Column(Modifier.weight(1f).padding(start = yCommonCardPaddingV().dp)) {
                        Text(entry.name, style = MaterialTheme.typography.titleSmall)
                        Text(if (entry.directory) stringResource(UiR.string.yc_hosted_folder) else "${entry.bytes.coerceAtLeast(0)} B", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!entry.directory) TextButton(onClick = { onDownload(entry) }) { Text(stringResource(UiR.string.yc_hosted_download)) }
                }
            }
        }
    }
}

@Composable
fun YHostedDownloadCenter(
    items: List<YHostedDownloadItem>,
    modifier: Modifier = Modifier,
    onPause: (YHostedDownloadItem) -> Unit = {},
    onResume: (YHostedDownloadItem) -> Unit = {},
    onCancel: (YHostedDownloadItem) -> Unit = {},
    onRetry: (YHostedDownloadItem) -> Unit = {},
    onRemove: (YHostedDownloadItem) -> Unit = {},
    onOpen: ((YHostedDownloadItem) -> Unit)? = null,
    onClearFinished: (() -> Unit)? = null
) {
    Column(modifier.fillMaxWidth()) {
        if (onClearFinished != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = yCommonControlGap().dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClearFinished) { Text(stringResource(UiR.string.yc_hosted_clear)) }
            }
        }
        if (items.isEmpty()) {
            Text(stringResource(UiR.string.yc_hosted_empty), Modifier.fillMaxWidth().padding(yCommonTouchTarget().dp / 2), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(yCommonCardGap().dp), verticalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
                items(items, key = { it.id }) { item ->
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(Modifier.fillMaxWidth().padding(yCommonCardPaddingV().dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(item.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                if (item.state.isNotBlank()) Text(item.state, color = hostedToneColor(item.tone), style = MaterialTheme.typography.labelSmall)
                            }
                            if (item.subtitle.isNotBlank()) Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (item.progress in 0..100) LinearProgressIndicator(progress = { item.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = yCommonLabelGap().dp))
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.End) {
                                if (item.failed) TextButton(onClick = { onRetry(item) }) { Text(stringResource(UiR.string.yc_hosted_retry)) }
                                if (item.paused) TextButton(onClick = { onResume(item) }) { Text(stringResource(UiR.string.yc_hosted_resume)) } else if (!item.finished && !item.failed) TextButton(onClick = { onPause(item) }) { Text(stringResource(UiR.string.yc_hosted_pause)) }
                                if (item.finished && onOpen != null) TextButton(onClick = { onOpen(item) }) { Text(stringResource(UiR.string.yc_hosted_open)) }
                                if (!item.finished) TextButton(onClick = { onCancel(item) }) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
                                TextButton(onClick = { onRemove(item) }) { Text(stringResource(UiR.string.yc_hosted_delete)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YHostedDiagnosticCenter(metrics: List<YHostedMetric>, series: List<YHostedChartSeries>, logs: List<YHostedLogEntry>, modifier: Modifier = Modifier, onExport: (() -> Unit)? = null, evidence: List<YHostedEvidenceItem> = emptyList()) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(yCommonCardGap().dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(UiR.string.yc_hosted_diagnostics), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (onExport != null) TextButton(onClick = onExport) { Text(stringResource(UiR.string.yc_hosted_export)) }
        }
        YHostedMetricGrid(metrics)
        YHostedLineChart(series)
        YHostedLogcatView(logs)
        if (evidence.isNotEmpty()) YHostedEvidenceView(evidence)
    }
}

@Composable
fun YHostedBackupWizard(steps: List<YHostedBackupStep>, current: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit = {}, onBack: () -> Unit = {}, onNext: () -> Unit = {}, onFinish: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(yCommonCardPaddingH().dp), verticalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
        Text(steps.getOrNull(current)?.title.orEmpty(), style = MaterialTheme.typography.titleMedium)
        Text(steps.getOrNull(current)?.summary.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        steps.forEachIndexed { index, step ->
            Surface(shape = MaterialTheme.shapes.medium, color = if (index == current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().clickable(enabled = step.enabled) { onSelect(index) }) {
                Row(Modifier.padding(yCommonCardPaddingV().dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", Modifier.padding(end = yCommonControlGap().dp))
                    Column(Modifier.weight(1f)) {
                        Text(step.title, style = MaterialTheme.typography.titleSmall)
                        if (step.summary.isNotBlank()) Text(step.summary, style = MaterialTheme.typography.bodySmall)
                    }
                    if (step.status.isNotBlank()) Text(step.status, color = hostedToneColor(step.tone))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onBack, enabled = current > 0) { Text(stringResource(UiR.string.yc_hosted_back)) }
            TextButton(onClick = { if (current >= steps.lastIndex) onFinish() else onNext() }) { Text(if (current >= steps.lastIndex) stringResource(UiR.string.yc_hosted_done) else stringResource(UiR.string.yc_hosted_next)) }
        }
    }
}

@Composable
fun YHostedUpdateCenter(currentVersion: String, update: YHostedUpdateInfo?, modifier: Modifier = Modifier, progress: Int = -1, status: String = "", onCheck: () -> Unit = {}, onDownload: () -> Unit = {}, onInstall: () -> Unit = {}, onCancel: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(yCommonCardPaddingH().dp), verticalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
        Text(stringResource(UiR.string.yc_update_current_version, currentVersion), style = MaterialTheme.typography.titleMedium)
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
        if (update != null) {
            Text("${update.version} ${update.publishedAt}", style = MaterialTheme.typography.labelLarge)
            if (update.notes.isNotBlank()) Text(update.notes, style = MaterialTheme.typography.bodySmall)
        }
        if (progress in 0..100) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCheck) { Text(stringResource(UiR.string.yc_hosted_check)) }
            if (update != null && update.downloadUrl.isNotBlank()) TextButton(onClick = onDownload) { Text(stringResource(UiR.string.yc_hosted_download)) }
            if (update != null) TextButton(onClick = onInstall) { Text(stringResource(UiR.string.yc_hosted_install)) }
            if (progress in 0..100) TextButton(onClick = onCancel) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
        }
    }
}

@Composable
fun YHostedAppPickerDialog(apps: List<YHostedAppEntry>, selected: Set<String>, onApply: (Set<String>) -> Unit, onDismiss: () -> Unit, protected: Set<String> = emptySet()) {
    val chosen = remember { mutableStateMapOf<String, Boolean>().apply { selected.forEach { put(it, true) } } }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiR.string.yc_hosted_pick_apps)) },
        text = {
            Column {
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(UiR.string.yc_hosted_search)) })
                Column(Modifier.height(360.dp).verticalScroll(rememberScrollState())) {
                    apps.filter { query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true) }.forEach { app ->
                        Row(Modifier.fillMaxWidth().padding(vertical = yCommonLabelGap().dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(app.label, style = MaterialTheme.typography.titleSmall)
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                            }
                            YCompactCheckbox(checked = chosen[app.packageName] == true, enabled = app.packageName !in protected, onCheckedChange = { chosen[app.packageName] = it })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(chosen.filterValues { it }.keys) }) { Text(stringResource(UiR.string.yc_hosted_apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
fun YHostedSearchableMultiPicker(options: List<YHostedPickerOption>, selected: Set<String>, onApply: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    val chosen = remember { mutableStateMapOf<String, Boolean>().apply { selected.forEach { put(it, true) } } }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiR.string.yc_hosted_select)) },
        text = {
            Column {
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(UiR.string.yc_hosted_search)) })
                Column(Modifier.height(320.dp).verticalScroll(rememberScrollState())) {
                    options.filter { query.isBlank() || it.label.contains(query, true) || it.id.contains(query, true) }.forEach { option ->
                        Row(Modifier.fillMaxWidth().padding(vertical = yCommonLabelGap().dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(option.label, Modifier.weight(1f))
                            YCompactCheckbox(checked = chosen[option.id] == true, enabled = !option.locked, onCheckedChange = { chosen[option.id] = it })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(chosen.filterValues { it }.keys) }) { Text(stringResource(UiR.string.yc_hosted_apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
fun YHostedImage(url: String, modifier: Modifier = Modifier, contentDescription: String = "") {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, url) {
        value = null
        if (url.isNotBlank()) {
            value = withContext(Dispatchers.IO) { YImageLoader.loadSync(context.applicationContext, url) }
        }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = contentDescription.ifBlank { null },
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

@Composable
fun YHostedFormSchemaPreview(schema: YHostedFormSchema, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(schema.title, style = MaterialTheme.typography.titleMedium)
        schema.fields.forEach { field -> Text("${field.label}: ${field.type.name}", style = MaterialTheme.typography.bodySmall) }
    }
}

/** Compose route stack that preserves per-route saveable state while pages switch. */
@Composable
fun YHostedPageStack(currentRoute: String, modifier: Modifier = Modifier, content: @Composable (String) -> Unit) {
    val holder = rememberSaveableStateHolder()
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            holder.SaveableStateProvider(currentRoute) { content(currentRoute) }
        }
    }
}

/** Compose result panel matching native YHostedResultPanel. */
@Composable
fun YHostedResultPanel(title: String, message: String, details: String = "", onDismiss: () -> Unit, actions: List<YHostedAction> = emptyList()) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(message, style = MaterialTheme.typography.bodyMedium)
                if (details.isNotBlank()) Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().padding(top = yCommonCardGap().dp)) {
                    Text(details, Modifier.padding(yCommonCardPaddingV().dp), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
            }
        },
        confirmButton = {
            if (actions.isEmpty()) TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_close)) }
            else Row { actions.forEach { action -> TextButton(onClick = { action.onClick.run(); onDismiss() }, enabled = action.enabled) { Text(action.label) } } }
        }
    )
}

/** Compose floating panel with a draggable header within the dialog bounds. */
@Composable
fun YHostedDraggablePanel(title: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            modifier = Modifier.graphicsLayer {
                translationX = offset.x
                translationY = offset.y
            }
        ) {
            Column(Modifier.padding(yCommonCardPaddingV().dp)) {
                Row(
                    Modifier.fillMaxWidth()
                        .pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                offset += drag
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_close)) }
                }
                content()
            }
        }
    }
}

/** Compose edge drawer with scrim; no DrawerLayout dependency. */
@Composable
fun YHostedDrawer(open: Boolean, onOpenChange: (Boolean) -> Unit, modifier: Modifier = Modifier, drawerContent: @Composable () -> Unit, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize()) {
        content()
        if (open) {
            Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable { onOpenChange(false) })
            Surface(Modifier.fillMaxWidth(0.82f).fillMaxHeight(), color = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
                drawerContent()
            }
        }
    }
}
