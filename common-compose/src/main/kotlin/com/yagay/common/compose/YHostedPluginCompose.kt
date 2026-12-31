package com.yagay.common.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yagay.common.sdk.plugin.hosted.YHostedPagePlugin
import com.yagay.common.sdk.plugin.hosted.YHostedPageSpec
import com.yagay.common.sdk.plugin.hosted.YHostedPlugin
import com.yagay.common.sdk.plugin.hosted.YHostedPluginAccess
import com.yagay.common.sdk.plugin.hosted.YHostedPluginStore
import com.yagay.common.ui.R as UiR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Compose-native hosted plugin contract for Kotlin plugins. Java plugins can implement YHostedPagePlugin.
 * The composable runs inside the host composition; Compose cannot catch plugin composition exceptions,
 * so plugins must be defensive and same-signer trusted.
 */
interface YHostedComposePlugin : YHostedPlugin {
    @Composable
    fun YHostedContent(access: YHostedPluginAccess)
}

/**
 * Compose page host for a running hosted plugin. The store owns plugin lifetime; this composable only
 * renders the active generation and disposes page composition normally. A missing/stopped plugin or an
 * unsupported plugin shows the shared error state instead of native Views.
 */
@Composable
fun YHostedPluginPage(
    store: YHostedPluginStore,
    id: String,
    modifier: Modifier = Modifier,
    fallback: (@Composable (String) -> Unit)? = null,
    chrome: YHostedPluginChrome? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var revision by remember(id) { mutableIntStateOf(0) }
    var storeRevision by remember(store) { mutableIntStateOf(0) }
    DisposableEffect(store) {
        val listener = YHostedPluginStore.Listener { scope.launch { storeRevision++ } }
        store.addListener(listener)
        onDispose { store.removeListener(listener) }
    }
    val plugin = remember(id, revision, storeRevision) { store.plugin(id) }
    val access = remember(id, revision, storeRevision) { store.access(id) }
    if (plugin == null || access == null) {
        val message = stringResource(UiR.string.yc_plugin_inactive, id)
        if (fallback != null) fallback(message) else YHostedErrorState(
            title = stringResource(UiR.string.yc_plugin_unavailable),
            summary = message,
            retryLabel = stringResource(UiR.string.yc_hosted_retry),
            onRetry = { revision++ },
            modifier = modifier.fillMaxSize()
        )
        return
    }
    val activeChrome = chrome ?: YHostedPluginChrome(id, id, "")
    CompositionLocalProvider(LocalYHostedPluginChrome provides activeChrome) {
        when (plugin) {
            is YHostedComposePlugin -> YHostedComposePluginHost(plugin, access, modifier, fallback, onRetry = { revision++ })
            is YHostedPagePlugin -> YHostedPagePluginHost(plugin, context, modifier, fallback)
            else -> {
                val message = stringResource(UiR.string.yc_plugin_not_compose)
                if (fallback != null) fallback(message) else YHostedErrorState(
                    title = stringResource(UiR.string.yc_plugin_unsupported),
                    summary = message,
                    modifier = modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun YHostedComposePluginHost(
    plugin: YHostedComposePlugin,
    access: YHostedPluginAccess,
    modifier: Modifier,
    fallback: (@Composable (String) -> Unit)?,
    onRetry: () -> Unit
) {
    key(plugin, access) {
        plugin.YHostedContent(access)
    }
}

@Composable
private fun YHostedPagePluginHost(
    plugin: YHostedPagePlugin,
    context: android.content.Context,
    modifier: Modifier,
    fallback: (@Composable (String) -> Unit)?
) {
    val scope = rememberCoroutineScope()
    val workerMutex = remember(plugin) { Mutex() }
    var spec by remember(plugin) { mutableStateOf<YHostedPageSpec?>(null) }
    var error by remember(plugin) { mutableStateOf<String?>(null) }
    var revision by remember(plugin) { mutableIntStateOf(0) }
    LaunchedEffect(plugin, revision) {
        try {
            spec = withContext(Dispatchers.IO) {
                workerMutex.withLock { plugin.pageSpec(context) }
            }
            error = null
        } catch (throwable: Throwable) {
            spec = null
            error = throwable.message?.take(240) ?: throwable.javaClass.simpleName
        }
    }
    val currentError = error
    if (currentError != null) {
        if (fallback != null) fallback(currentError) else YHostedErrorState(
            title = stringResource(UiR.string.yc_plugin_failed),
            summary = currentError,
            retryLabel = stringResource(UiR.string.yc_hosted_retry),
            onRetry = { revision++ },
            modifier = modifier.fillMaxSize()
        )
        return
    }
    val page = spec
    if (page == null) {
        YHostedLoadingState(modifier.fillMaxSize(), stringResource(UiR.string.yc_plugin_loading))
        return
    }
    YHostedPageSpecContent(
        spec = page,
        modifier = modifier,
        onEvent = { rowId, value ->
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        workerMutex.withLock { plugin.onPageEvent(rowId, value) }
                    }
                }
                result.onSuccess { reload ->
                    if (reload) revision++
                }.onFailure { throwable ->
                    error = throwable.message?.take(240) ?: throwable.javaClass.simpleName
                }
            }
        }
    )
}

@Composable
fun YHostedPageSpecContent(
    spec: YHostedPageSpec,
    modifier: Modifier = Modifier,
    onEvent: (String, String) -> Unit = { _, _ -> }
) {
    Column(modifier.fillMaxSize()) {
        YHostedScaffold(
            title = spec.title,
            subtitle = spec.subtitle,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonCardGap().dp)
            ) {
                spec.sections.forEach { section ->
                    if (section.title.isNotBlank()) {
                        Text(
                            section.title,
                            modifier = Modifier.padding(
                                top = yCommonSectionGap().dp,
                                bottom = yCommonSectionBottom().dp
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    section.rows.forEach { row ->
                        YHostedPageSpecRow(row, onEvent)
                    }
                }
            }
        }
    }
}

@Composable
private fun YHostedPageSpecRow(row: YHostedPageSpec.Row, onEvent: (String, String) -> Unit) {
    when (row.type) {
        YHostedPageSpec.RowType.LABEL -> Text(
            row.label,
            modifier = Modifier.fillMaxWidth().padding(vertical = yCommonLabelGap().dp),
            style = MaterialTheme.typography.titleSmall
        )
        YHostedPageSpec.RowType.SUMMARY -> Text(
            row.label,
            modifier = Modifier.fillMaxWidth().padding(vertical = yCommonLabelGap().dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        YHostedPageSpec.RowType.VALUE -> YHostedValueRow(row.label, row.value, summary = row.summary)
        YHostedPageSpec.RowType.ACTION -> YHostedActionRow(
            title = row.label,
            summary = row.summary,
            enabled = row.enabled,
            onClick = { onEvent(row.id, "") }
        )
        YHostedPageSpec.RowType.SWITCH -> YHostedSwitchRow(
            title = row.label,
            checked = row.checked,
            summary = row.summary,
            enabled = row.enabled,
            onCheckedChange = { onEvent(row.id, it.toString()) }
        )
        YHostedPageSpec.RowType.CHECKBOX -> YCompactRow(
            onClick = if (row.enabled) ({ onEvent(row.id, (!row.checked).toString()) }) else null,
            enabled = row.enabled
        ) {
            Column(Modifier.weight(1f)) {
                Text(row.label, style = MaterialTheme.typography.bodyLarge)
                if (row.summary.isNotBlank()) Text(row.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            YCompactCheckbox(checked = row.checked, enabled = row.enabled)
        }
        YHostedPageSpec.RowType.CHOICE -> {
            val selected = row.options.indexOfFirst { it.id == row.value }.coerceAtLeast(0)
            YHostedChoiceRow(
                title = row.label,
                labels = row.options.map { it.label },
                selected = selected,
                summary = row.summary,
                onSelect = { index -> row.options.getOrNull(index)?.let { onEvent(row.id, it.id) } }
            )
        }
        YHostedPageSpec.RowType.SLIDER -> YHostedSliderRow(
            title = row.label,
            value = row.value.toIntOrNull() ?: row.min,
            range = row.min..row.max,
            step = row.step,
            summary = row.summary,
            onValueChange = { onEvent(row.id, it.toString()) }
        )
        YHostedPageSpec.RowType.PROGRESS -> YHostedProgressRow(
            title = row.label,
            value = row.value.toIntOrNull() ?: 0,
            max = row.max.coerceAtLeast(1)
        )
        YHostedPageSpec.RowType.DIVIDER -> HorizontalDivider(Modifier.padding(vertical = yCommonLabelGap().dp))
    }
}
