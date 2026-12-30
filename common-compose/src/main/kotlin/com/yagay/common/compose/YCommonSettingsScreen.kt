package com.yagay.common.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.yagay.common.hosted.YHostedTone
import com.yagay.common.settings.YSettingDescriptor
import com.yagay.common.settings.YSettingStatus
import com.yagay.common.settings.YSettingType
import com.yagay.common.settings.YSettingsCatalog
import com.yagay.common.ui.R as UiR

/**
 * Compose settings catalog screen. Search, categories, favorites, dependencies, status/conflicts,
 * write guard, save/retry state and bulk switch editing are built in; persistence and validation stay
 * with the host through [values] and [onValueChange].
 */
@Composable
fun YCommonSettingsScreen(
    catalog: YSettingsCatalog,
    values: Map<String, String>,
    onValueChange: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    favorites: Set<String> = emptySet(),
    onFavoritesChange: ((Set<String>) -> Unit)? = null,
    onAction: (YSettingDescriptor) -> Unit = {},
    onReset: (() -> Unit)? = null,
    onBulkChange: ((Set<String>, String) -> Unit)? = null,
    writeGuard: () -> Boolean = { true },
    enabled: Boolean = true,
    readOnlyReason: String = "",
    saving: Boolean = false,
    saveError: String? = null,
    onRetrySave: (() -> Unit)? = null,
    valueFormatter: ((YSettingDescriptor, String) -> String)? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf("") }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var bulkMode by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var internalFavorites by remember { mutableStateOf(favorites) }
    val activeFavorites = if (onFavoritesChange != null) favorites else internalFavorites
    var choiceKey by remember { mutableStateOf<String?>(null) }
    var textKey by remember { mutableStateOf<String?>(null) }
    val currentWriteGuard by rememberUpdatedState(writeGuard)
    val editable by remember(enabled) { derivedStateOf { enabled && currentWriteGuard() } }
    val readOnlyText = readOnlyReason.ifBlank { stringResource(UiR.string.yc_settings_read_only) }
    LaunchedEffect(catalog, values) {
        val actionable = YCommonSettingsSelection.actionable(selected, catalog, values)
        if (actionable != selected) selected = actionable
    }
    fun toggleFavorite(key: String) {
        val next = if (key in activeFavorites) activeFavorites - key else activeFavorites + key
        if (onFavoritesChange != null) onFavoritesChange(next) else internalFavorites = next
    }
    fun toggleSelected(key: String) {
        selected = if (key in selected) selected - key else selected + key
    }
    YPage(modifier) {
        if (title.isNotBlank()) {
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        if (!editable) {
            YHostedBanner(text = readOnlyText, tone = YHostedTone.WARNING)
        }
        if (saveError != null) {
            YHostedBanner(text = saveError, tone = YHostedTone.DANGER, actionLabel = stringResource(UiR.string.yc_settings_retry), onAction = onRetrySave)
        }
        if (saving) YProgress()
        YSearchField(query, { query = it }, stringResource(UiR.string.yc_settings_search))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(yCommonControlGap().dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected = categoryId.isEmpty() && !favoritesOnly, onClick = { categoryId = ""; favoritesOnly = false }, label = { Text(stringResource(UiR.string.yc_settings_all)) })
            FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly; categoryId = "" }, label = { Text(stringResource(UiR.string.yc_settings_favorites)) })
            if (onBulkChange != null) {
                FilterChip(
                    selected = bulkMode,
                    enabled = editable,
                    onClick = {
                        if (editable) {
                            bulkMode = !bulkMode
                            selected = emptySet()
                        }
                    },
                    label = { Text(stringResource(UiR.string.yc_settings_bulk)) }
                )
            }
            catalog.categories.forEach { category ->
                FilterChip(selected = categoryId == category.id, onClick = { categoryId = category.id; favoritesOnly = false }, label = { Text(category.title) })
            }
            if (onReset != null) {
                TextButton(onClick = onReset, enabled = editable) { Text(stringResource(UiR.string.yc_settings_reset)) }
            }
        }
        val bulkEditing = bulkMode && onBulkChange != null && editable
        if (bulkEditing && selected.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(yCommonControlGap().dp)) {
                Text("${selected.size}", style = MaterialTheme.typography.labelLarge)
                TextButton(
                    onClick = { selected = YCommonSettingsSelection.selectableKeys(catalog, values) },
                    enabled = editable
                ) { Text(stringResource(UiR.string.yc_hosted_select_all)) }
                TextButton(onClick = { selected = emptySet() }) { Text(stringResource(UiR.string.yc_hosted_clear_selection)) }
                TextButton(
                    onClick = {
                        val actionable = YCommonSettingsSelection.actionable(selected, catalog, values)
                        if (actionable.isNotEmpty()) onBulkChange?.invoke(actionable, "true")
                        selected = emptySet()
                    },
                    enabled = editable
                ) { Text(stringResource(UiR.string.yc_settings_bulk_enable)) }
                TextButton(
                    onClick = {
                        val actionable = YCommonSettingsSelection.actionable(selected, catalog, values)
                        if (actionable.isNotEmpty()) onBulkChange?.invoke(actionable, "false")
                        selected = emptySet()
                    },
                    enabled = editable
                ) { Text(stringResource(UiR.string.yc_settings_bulk_disable)) }
            }
        }
        val categories = catalog.categoriesFor(query).mapNotNull { category ->
            if (categoryId.isNotEmpty() && category.id != categoryId) return@mapNotNull null
            val sections = category.sections.mapNotNull { section ->
                val settings = section.settings.filter { item ->
                    !favoritesOnly || item.key in activeFavorites || item.favorite
                }
                if (settings.isEmpty()) null else section.copy(settings = settings.sortedWith(
                    compareByDescending<YSettingDescriptor> { it.pinned }.thenByDescending { it.key in activeFavorites || it.favorite }
                ))
            }
            if (sections.isEmpty()) null else category.copy(sections = sections)
        }
        if (categories.isEmpty()) {
            YEmptyState(stringResource(UiR.string.yc_settings_no_results))
        }
        categories.forEach { category ->
            YSection(category.title) {
                category.sections.forEach { section ->
                    if (section.title.isNotBlank()) {
                        Text(
                            section.title,
                            modifier = Modifier.padding(
                                start = yCommonCardPaddingH().dp,
                                top = yCommonCardGap().dp,
                                bottom = yCommonLabelGap().dp
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    section.settings.forEach { descriptor ->
                        val satisfied = YCommonSettingsSelection.dependenciesSatisfied(descriptor, values)
                        val unavailable = YCommonSettingsSelection.isUnavailable(descriptor, values)
                        val rowEnabled = editable && !unavailable
                        val value = values[descriptor.key] ?: descriptor.value
                        YCommonSettingRow(
                            descriptor = descriptor,
                            value = value,
                            displayValue = valueFormatter?.invoke(descriptor, value) ?: value,
                            favorite = descriptor.key in activeFavorites || descriptor.favorite,
                            enabled = rowEnabled,
                            dependenciesSatisfied = satisfied,
                            bulkMode = bulkEditing,
                            selected = descriptor.key in selected,
                            onSelect = { toggleSelected(descriptor.key) },
                            onFavorite = { toggleFavorite(descriptor.key) },
                            onToggle = { checked ->
                                if (rowEnabled) onValueChange(descriptor.key, checked.toString())
                            },
                            onClick = {
                                if (!rowEnabled) return@YCommonSettingRow
                                when (descriptor.type) {
                                    YSettingType.SWITCH -> onValueChange(descriptor.key, (!(value == "true" || value == "1")).toString())
                                    YSettingType.CHOICE -> choiceKey = descriptor.key
                                    YSettingType.TEXT -> textKey = descriptor.key
                                    YSettingType.ACTION -> onAction(descriptor)
                                    YSettingType.SLIDER -> Unit
                                    YSettingType.INFO -> Unit
                                }
                            },
                            onSliderChange = { next -> if (rowEnabled) onValueChange(descriptor.key, next.toString()) }
                        )
                    }
                }
            }
        }
    }
    val choiceDescriptor = choiceKey?.let { catalog.byKey(it) }
    if (choiceDescriptor != null) {
        val current = values[choiceDescriptor.key] ?: choiceDescriptor.value
        val selectedIndex = choiceDescriptor.choices.indexOfFirst { it.id == current }.coerceAtLeast(0)
        YHostedChoiceDialog(
            title = choiceDescriptor.title,
            labels = choiceDescriptor.choices.map { it.label },
            selected = selectedIndex,
            onSelect = { index ->
                choiceDescriptor.choices.getOrNull(index)?.let { onValueChange(choiceDescriptor.key, it.id) }
                choiceKey = null
            },
            onDismiss = { choiceKey = null }
        )
    }
    val textDescriptor = textKey?.let { catalog.byKey(it) }
    if (textDescriptor != null) {
        var text by remember(textDescriptor.key, values[textDescriptor.key]) {
            mutableStateOf(values[textDescriptor.key] ?: textDescriptor.value)
        }
        AlertDialog(
            onDismissRequest = { textKey = null },
            title = { Text(textDescriptor.title) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(UiR.string.yc_settings_text_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = if (textDescriptor.type == YSettingType.SLIDER) KeyboardType.Number else KeyboardType.Text)
                )
            },
            confirmButton = {
                TextButton(onClick = { onValueChange(textDescriptor.key, text); textKey = null }) { Text(stringResource(UiR.string.yc_settings_apply)) }
            },
            dismissButton = { TextButton(onClick = { textKey = null }) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
        )
    }
}

@Composable
private fun YCommonSettingRow(
    descriptor: YSettingDescriptor,
    value: String,
    displayValue: String,
    favorite: Boolean,
    enabled: Boolean,
    dependenciesSatisfied: Boolean,
    bulkMode: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onFavorite: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onSliderChange: (Int) -> Unit
) {
    val metrics = yCommonMetrics()
    val checked = value == "true" || value == "1"
    val statusLabel = when (descriptor.status) {
        YSettingStatus.NORMAL -> ""
        YSettingStatus.EXPERIMENTAL -> descriptor.statusText.ifBlank { stringResource(UiR.string.yc_settings_experimental) }
        YSettingStatus.CONFLICT -> descriptor.statusText.ifBlank { stringResource(UiR.string.yc_settings_conflict) }
        YSettingStatus.UNAVAILABLE -> descriptor.statusText.ifBlank { stringResource(UiR.string.yc_settings_unavailable) }
    }
    val dependencyLabel = if (!dependenciesSatisfied) {
        "${stringResource(UiR.string.yc_settings_requires)}: ${descriptor.dependencies.joinToString()}"
    } else ""
    Column(Modifier.fillMaxWidth().padding(horizontal = metrics.cardPaddingH.dp, vertical = metrics.cardPaddingV.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (bulkMode) {
                Checkbox(checked = selected, onCheckedChange = { onSelect() })
            }
            if (descriptor.icon.isNotBlank()) {
                YIcon(
                    descriptor.icon,
                    Modifier.padding(end = yCommonControlGap().dp).size(metrics.iconSize.dp)
                )
            }
            Column(
                Modifier.weight(1f).clickable(enabled = enabled, onClick = onClick)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(descriptor.title, style = MaterialTheme.typography.bodyLarge)
                    if (descriptor.moduleOverride) {
                        Text(
                            " · ${stringResource(UiR.string.yc_settings_module_override)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                val summary = listOf(descriptor.summary, dependencyLabel, descriptor.notice).filter { it.isNotBlank() }.joinToString(" · ")
                if (summary.isNotBlank()) {
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (statusLabel.isNotBlank()) {
                    Text(
                        statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (descriptor.status) {
                            YSettingStatus.CONFLICT, YSettingStatus.UNAVAILABLE -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.tertiary
                        }
                    )
                }
            }
            if (!bulkMode) {
                val favoriteLabel = stringResource(if (favorite) UiR.string.yc_settings_favorite_remove else UiR.string.yc_settings_favorite_add)
                IconButton(
                    onClick = onFavorite,
                    modifier = Modifier.semantics { contentDescription = favoriteLabel }
                ) {
                    Text(if (favorite) "★" else "☆", color = MaterialTheme.colorScheme.primary)
                }
            }
            when (descriptor.type) {
                YSettingType.SWITCH -> Switch(checked = checked, onCheckedChange = onToggle, enabled = enabled)
                YSettingType.CHOICE -> {
                    val label = descriptor.choices.firstOrNull { it.id == value }?.label ?: displayValue
                    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                YSettingType.ACTION -> TextButton(onClick = onClick, enabled = enabled) { Text(stringResource(UiR.string.yc_settings_apply)) }
                YSettingType.TEXT -> Text(displayValue, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                YSettingType.SLIDER -> Text(displayValue, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                YSettingType.INFO -> Text(displayValue, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (descriptor.type == YSettingType.SLIDER) {
            val step = descriptor.step.coerceAtLeast(1)
            val current = (value.toIntOrNull() ?: descriptor.min).coerceIn(descriptor.min, descriptor.max)
            val steps = (((descriptor.max - descriptor.min) / step) - 1).coerceAtLeast(0)
            Slider(
                value = current.toFloat(),
                onValueChange = { raw ->
                    val offset = (raw.toInt() - descriptor.min).coerceAtLeast(0)
                    val snapped = descriptor.min + ((offset + step / 2) / step) * step
                    onSliderChange(snapped.coerceIn(descriptor.min, descriptor.max))
                },
                valueRange = descriptor.min.toFloat()..descriptor.max.toFloat(),
                steps = steps,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().padding(top = yCommonLabelGap().dp)
            )
        }
    }
}
