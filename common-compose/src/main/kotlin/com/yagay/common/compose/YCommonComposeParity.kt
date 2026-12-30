package com.yagay.common.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yagay.common.YCommonUiTokens
import com.yagay.common.ui.CommonDetailDialogs
import com.yagay.common.ui.UiPalette
import com.yagay.common.ui.R as UiR

@Composable
fun YCommonDetailDialog(
    title: String,
    note: String,
    entries: List<CommonDetailDialogs.Detail>,
    onDismiss: () -> Unit,
    filter: Boolean = true
) {
    var group by remember { mutableStateOf("") }
    val groups = entries.map { it.group }.distinct()
    val visible = if (group.isBlank()) entries else entries.filter { it.group == group }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (filter && groups.size > 1) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(YCommonUiTokens.LabelGap.dp)) {
                        androidx.compose.material3.FilterChip(selected = group.isBlank(), onClick = { group = "" }, label = { Text(stringResource(UiR.string.yc_hosted_all)) })
                        groups.forEach { name -> androidx.compose.material3.FilterChip(selected = group == name, onClick = { group = name }, label = { Text(name) }) }
                    }
                }
                visible.groupBy { it.group }.forEach { (name, list) ->
                    if (name.isNotBlank()) Text(name, Modifier.padding(top = YCommonUiTokens.CardGap.dp), style = MaterialTheme.typography.labelLarge)
                    list.forEach { entry ->
                        Surface(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(Modifier.padding(YCommonUiTokens.CardPaddingV.dp)) {
                                Text(entry.title, style = MaterialTheme.typography.titleSmall)
                                if (entry.description.isNotBlank()) Text(entry.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_close)) } }
    )
}

@Composable
fun YCommonDetailConfirmDialog(title: String, note: String, entries: List<CommonDetailDialogs.Detail>, onApply: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (note.isNotBlank()) Text(note)
                entries.forEach { entry ->
                    Column(Modifier.padding(vertical = YCommonUiTokens.LabelGap.dp)) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall)
                        Text(entry.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(); onDismiss() }) { Text(stringResource(UiR.string.yc_hosted_apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
fun YCommonDetailChooseDialog(
    title: String,
    options: List<CommonDetailDialogs.Option>,
    selected: Set<String>,
    onApply: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val chosen = remember { mutableStateMapOf<String, Boolean>().apply { options.forEach { put(it.id, it.id in selected) } } }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(UiR.string.yc_hosted_search)) }
                )
                Column(Modifier.height(360.dp).verticalScroll(rememberScrollState())) {
                    options.filter { query.isBlank() || it.label.contains(query, true) || it.id.contains(query, true) }.forEach { option ->
                        Row(Modifier.fillMaxWidth().padding(vertical = YCommonUiTokens.LabelGap.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(option.label, Modifier.weight(1f), color = if (option.locked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            if (option.locked) Text(stringResource(UiR.string.yc_hosted_locked), style = MaterialTheme.typography.labelSmall)
                            Checkbox(checked = chosen[option.id] == true, enabled = !option.locked, onCheckedChange = { chosen[option.id] = it })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onApply(
                    options.filter { !it.locked && chosen[it.id] == true }.map { it.id }.toSet() +
                        options.filter { it.locked && it.id in selected }.map { it.id }
                )
            }) { Text(stringResource(UiR.string.yc_hosted_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
fun YCommonDetailOrderDialog(
    title: String,
    note: String,
    options: List<CommonDetailDialogs.Option>,
    onApply: (List<String>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val order = remember { mutableStateOf(options.filterNot { it.locked }.map { it.id }) }
    val labels = options.associate { it.id to it.label }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall)
                order.value.forEachIndexed { index, id ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(labels[id] ?: id, Modifier.weight(1f))
                        TextButton(onClick = {
                            if (index > 0) {
                                val next = order.value.toMutableList()
                                java.util.Collections.swap(next, index, index - 1)
                                order.value = next
                            }
                        }, enabled = index > 0) { Text("↑") }
                        TextButton(onClick = {
                            if (index < order.value.lastIndex) {
                                val next = order.value.toMutableList()
                                java.util.Collections.swap(next, index, index + 1)
                                order.value = next
                            }
                        }, enabled = index < order.value.lastIndex) { Text("↓") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(order.value); onDismiss() }) { Text(stringResource(UiR.string.yc_hosted_apply)) } },
        dismissButton = {
            Row {
                TextButton(onClick = { onReset() }) { Text(stringResource(UiR.string.yc_hosted_reset)) }
                TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
            }
        }
    )
}

@Composable
fun YCommonSettingsTextDialog(title: String, initial: String, hint: String, numeric: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(hint) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { if (!numeric || text.trim().toLongOrNull() != null) { onSave(text); onDismiss() } }) {
                Text(stringResource(UiR.string.yc_hosted_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
fun YCommonSettingsChoiceDialog(title: String, labels: List<String>, selected: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                labels.forEachIndexed { index, label ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(index); onDismiss() }
                            .padding(vertical = YCommonUiTokens.CardGap.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, Modifier.weight(1f))
                        if (index == selected) Text("✓", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_close)) } }
    )
}

@Composable
fun YCommonSettingsPercentDialog(title: String, minimum: Int, maximum: Int, initial: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(initial.coerceIn(minimum, maximum)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text("$value%")
                androidx.compose.material3.Slider(
                    value = value.toFloat(),
                    onValueChange = { value = it.toInt().coerceIn(minimum, maximum) },
                    valueRange = minimum.toFloat()..maximum.toFloat()
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(value); onDismiss() }) { Text(stringResource(UiR.string.yc_hosted_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
fun YCommonAppearancePanel(
    modifier: Modifier = Modifier,
    onChanged: () -> Unit = {},
    themeLabel: String = "主题模式",
    densityLabel: String = "紧凑密度",
    paletteLabel: String = "强调色",
    resetLabel: String = "恢复默认",
    modeLabels: List<String> = listOf("跟随系统", "浅色", "深色", "纯黑"),
    paletteLabels: List<String> = UiPalette.choices.map { it.name }
) {
    val appearance = yCommonAppearance()
    LaunchedEffect(appearance.mode, appearance.compact, appearance.paletteId, appearance.customRgb) { onChanged() }
    Column(modifier.fillMaxWidth()) {
        YAppearanceSettings(
            title = "",
            themeLabel = themeLabel,
            densityLabel = densityLabel,
            paletteLabel = paletteLabel,
            resetLabel = resetLabel,
            modeLabels = modeLabels,
            paletteLabels = paletteLabels
        )
    }
}

@Composable
fun YCommonDiagnosticPanelContent(snapshot: Map<String, String>, modifier: Modifier = Modifier, onExport: (() -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(YCommonUiTokens.CardPaddingH.dp),
        verticalArrangement = Arrangement.spacedBy(YCommonUiTokens.CardGap.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(UiR.string.yc_hosted_diagnostics), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (onExport != null) TextButton(onClick = onExport) { Text(stringResource(UiR.string.yc_hosted_export)) }
        }
        snapshot.forEach { (key, value) ->
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(YCommonUiTokens.CardPaddingV.dp)) {
                    Text(key, style = MaterialTheme.typography.labelLarge)
                    Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 12)
                }
            }
        }
    }
}

@Composable
fun YCommonBackupPanel(title: String, status: String, modifier: Modifier = Modifier, onBackup: () -> Unit = {}, onRestore: () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().padding(YCommonUiTokens.CardPaddingH.dp),
        verticalArrangement = Arrangement.spacedBy(YCommonUiTokens.CardGap.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(YCommonUiTokens.ControlGap.dp)) {
            Button(onClick = onBackup) { Text(stringResource(UiR.string.yc_hosted_backup)) }
            TextButton(onClick = onRestore) { Text(stringResource(UiR.string.yc_hosted_restore)) }
        }
    }
}
