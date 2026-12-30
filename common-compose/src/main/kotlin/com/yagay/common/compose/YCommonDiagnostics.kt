package com.yagay.common.compose

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yagay.common.hosted.YHostedFormat
import com.yagay.common.ui.R as UiR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Result of loading/filtering a diagnostic snapshot, kept separate from the Compose tree. */
data class YCommonDiagnosticState(
    val loading: Boolean = false,
    val data: Map<String, String> = emptyMap(),
    val source: String = "",
    val level: String = "",
    val query: String = "",
    val error: String = "",
    val status: String = "",
    val clearing: Boolean = false
)

/** Bounded log selection shared by the full diagnostic screen and embedded log views. */
object YCommonDiagnosticFilter {
    const val ALL = ""
    val LEVELS = listOf(ALL, "DEBUG", "INFO", "WARN", "ERROR")
    const val MAX_LINES = 600
    const val MAX_CHARS = 96 * 1024

    data class Selection(val total: Int, val rows: List<String>)

    @JvmStatic
    fun sources(data: Map<String, String>): List<String> = data.keys.sortedWith(
        compareBy<String> { if (it == "timeline.txt") 0 else if (it == "manifest.txt") 1 else 2 }.thenBy { it }
    )

    private fun matchesLevel(line: String, level: String): Boolean {
        if (level.isBlank()) return true
        val token = "level=$level"
        var start = line.indexOf(token)
        while (start >= 0) {
            val end = start + token.length
            val startOk = start == 0 || !line[start - 1].isLetterOrDigit() && line[start - 1] != '_'
            val endOk = end == line.length || !line[end].isLetterOrDigit() && line[end] != '_'
            if (startOk && endOk) return true
            start = line.indexOf(token, start + 1)
        }
        return false
    }

    @JvmStatic
    fun filter(raw: String, level: String, query: String): List<String> {
        val q = query.trim()
        return raw.lineSequence().filter { line ->
            matchesLevel(line, level) && (q.isEmpty() || line.contains(q, ignoreCase = true))
        }.toList()
    }

    /** Streams the raw log and keeps only the bounded tail plus the total match count. */
    @JvmStatic
    fun select(raw: String, level: String, query: String): Selection {
        val q = query.trim()
        val tail = ArrayDeque<String>(MAX_LINES)
        var total = 0
        raw.lineSequence().forEach { line ->
            if (matchesLevel(line, level) && (q.isEmpty() || line.contains(q, ignoreCase = true))) {
                total++
                if (tail.size == MAX_LINES) tail.removeFirst()
                tail.addLast(line)
            }
        }
        return Selection(total, tail.toList())
    }

    @JvmStatic
    fun display(rows: List<String>): String {
        if (rows.isEmpty()) return ""
        return rows.takeLast(MAX_LINES).joinToString("\n").takeLast(MAX_CHARS)
    }
}

/**
 * Full Compose diagnostic log screen: source/level/search filtering, bounded tail display,
 * background refresh, confirmed clearing and export hand-off. Hosts retain the authorized
 * snapshot/clear ports and launch [com.yagay.common.CommonDiagnosticExport] for SAF export.
 */
@Composable
fun YCommonDiagnosticScreen(
    snapshot: () -> Map<String, String>,
    modifier: Modifier = Modifier,
    title: String = "",
    onClear: (() -> Boolean)? = null,
    onExport: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null
) {
    val metrics = yCommonMetrics()
    var data by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var source by remember { mutableStateOf("") }
    var level by remember { mutableStateOf(YCommonDiagnosticFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var clearing by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val currentSnapshot by rememberUpdatedState(snapshot)

    LaunchedEffect(revision) {
        loading = true
        error = ""
        val result = runCatching { withContext(Dispatchers.IO) { currentSnapshot() } }
        result.onSuccess { loaded ->
            data = loaded
            val names = YCommonDiagnosticFilter.sources(loaded)
            if (source !in names) source = names.firstOrNull().orEmpty()
        }.onFailure { error = it.javaClass.simpleName }
        loading = false
    }

    val names = remember(data) { YCommonDiagnosticFilter.sources(data) }
    val selected = if (source in names) source else names.firstOrNull().orEmpty()
    val raw = data[selected].orEmpty()
    val selection = remember(raw, level, query) { YCommonDiagnosticFilter.select(raw, level, query) }
    val shown = remember(selection) { YCommonDiagnosticFilter.display(selection.rows) }
    val levelLabels = listOf(
        stringResource(UiR.string.yc_diag_all_levels),
        "DEBUG", "INFO", "WARN", "ERROR"
    )

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(UiR.string.yc_diag_clear_title)) },
            text = { Text(stringResource(UiR.string.yc_diag_clear_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    clearing = true
                    // The clear callback is host-owned and may touch storage; run it off the UI thread.
                    scope.launch {
                        val ok = runCatching { withContext(Dispatchers.IO) { onClear?.invoke() ?: false } }.getOrDefault(false)
                        message = if (ok) "cleared" else "partial"
                        clearing = false
                        revision++
                    }
                }) { Text(stringResource(UiR.string.yc_diag_clear_action)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
        )
    }

    Column(
        modifier.fillMaxWidth().padding(horizontal = metrics.pagePadding.dp, vertical = metrics.cardGap.dp),
        verticalArrangement = Arrangement.spacedBy(metrics.cardGap.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title.ifBlank { stringResource(UiR.string.yc_diag_title) },
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium
            )
            if (onExport != null) {
                TextButton(onClick = onExport) { Text(stringResource(UiR.string.yc_diag_export_zip)) }
            }
            if (onClose != null) {
                TextButton(onClick = onClose) { Text(stringResource(UiR.string.yc_diag_close)) }
            }
        }
        YSearchField(query, { query = it }, stringResource(UiR.string.yc_diag_search))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(metrics.cardGap.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            YCommonDiagnosticFilter.LEVELS.forEachIndexed { index, value ->
                FilterChip(
                    selected = level == value,
                    onClick = { level = value },
                    label = { Text(levelLabels.getOrElse(index) { value }) }
                )
            }
        }
        if (names.size > 1) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(UiR.string.yc_diag_source),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = metrics.cardGap.dp)
                )
                names.forEach { name ->
                    FilterChip(
                        selected = selected == name,
                        onClick = { source = name },
                        label = { Text(name) },
                        modifier = Modifier.padding(end = metrics.cardGap.dp)
                    )
                }
            }
        }
        val statusText = when {
            loading -> stringResource(UiR.string.yc_diag_loading)
            error.isNotBlank() -> stringResource(UiR.string.yc_diag_failed, error)
            raw.isBlank() && names.isEmpty() -> stringResource(UiR.string.yc_diag_empty)
            else -> stringResource(
                UiR.string.yc_diag_summary,
                selection.total,
                YCommonDiagnosticFilter.MAX_LINES,
                YHostedFormat.humanBytes(YCommonDiagnosticFilter.MAX_CHARS.toLong())
            )
        }
        Text(
            statusText,
            style = MaterialTheme.typography.bodySmall,
            color = if (error.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (message.isNotBlank()) {
            YHostedBanner(
                text = stringResource(if (message == "cleared") UiR.string.yc_diag_cleared else UiR.string.yc_diag_clear_partial),
                tone = if (message == "cleared") com.yagay.common.hosted.YHostedTone.SUCCESS else com.yagay.common.hosted.YHostedTone.WARNING
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 300.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            SelectionContainer {
                Text(
                    when {
                        loading && data.isEmpty() -> stringResource(UiR.string.yc_diag_loading)
                        raw.isBlank() && names.isEmpty() -> stringResource(UiR.string.yc_diag_empty)
                        shown.isEmpty() -> stringResource(UiR.string.yc_diag_no_match)
                        else -> shown
                    },
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(metrics.cardPaddingH.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.cardGap.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { revision++ }, enabled = !loading && !clearing) {
                Text(stringResource(UiR.string.yc_diag_refresh))
            }
            if (onClear != null) {
                TextButton(onClick = { confirmClear = true }, enabled = !loading && !clearing) {
                    Text(stringResource(UiR.string.yc_diag_clear_action))
                }
            }
        }
    }
}

/** Dialog wrapper for [YCommonDiagnosticScreen] with a bounded, scrollable surface. */
@Composable
fun YCommonDiagnosticDialog(
    snapshot: () -> Map<String, String>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    onClear: (() -> Boolean)? = null,
    onExport: (() -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = modifier.fillMaxWidth(0.94f).fillMaxHeight(0.88f),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.fillMaxSize()) {
                YCommonDiagnosticScreen(
                    snapshot = snapshot,
                    title = title,
                    onClear = onClear,
                    onExport = onExport,
                    onClose = onDismiss
                )
            }
        }
    }
}
