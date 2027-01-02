package com.yagay.common.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yagay.common.hosted.YHostedAppEntry
import com.yagay.common.hosted.YHostedBackupStep
import com.yagay.common.hosted.YHostedChartSeries
import com.yagay.common.hosted.YHostedDownloadItem
import com.yagay.common.hosted.YHostedEvidenceItem
import com.yagay.common.hosted.YHostedFileEntry
import com.yagay.common.hosted.YHostedLogEntry
import com.yagay.common.hosted.YHostedMetric
import com.yagay.common.hosted.YHostedPickerOption
import com.yagay.common.hosted.YHostedUpdateInfo
import com.yagay.common.ui.R as UiR

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun YHostedFileExplorerImpl(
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
fun YHostedDownloadCenterImpl(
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
fun YHostedDiagnosticCenterImpl(metrics: List<YHostedMetric>, series: List<YHostedChartSeries>, logs: List<YHostedLogEntry>, modifier: Modifier = Modifier, onExport: (() -> Unit)? = null, evidence: List<YHostedEvidenceItem> = emptyList()) {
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
fun YHostedBackupWizardImpl(steps: List<YHostedBackupStep>, current: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit = {}, onBack: () -> Unit = {}, onNext: () -> Unit = {}, onFinish: () -> Unit = {}) {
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
fun YHostedUpdateCenterImpl(currentVersion: String, update: YHostedUpdateInfo?, modifier: Modifier = Modifier, progress: Int = -1, status: String = "", onCheck: () -> Unit = {}, onDownload: () -> Unit = {}, onInstall: () -> Unit = {}, onCancel: () -> Unit = {}) {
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
fun YHostedAppPickerDialogImpl(apps: List<YHostedAppEntry>, selected: Set<String>, onApply: (Set<String>) -> Unit, onDismiss: () -> Unit, protected: Set<String> = emptySet()) {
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
fun YHostedSearchableMultiPickerImpl(options: List<YHostedPickerOption>, selected: Set<String>, onApply: (Set<String>) -> Unit, onDismiss: () -> Unit) {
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
