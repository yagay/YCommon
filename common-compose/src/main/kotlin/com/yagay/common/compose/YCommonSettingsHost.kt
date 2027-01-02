package com.yagay.common.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.yagay.common.YModuleSettings
import com.yagay.common.settings.YSettingDescriptor
import com.yagay.common.settings.YSettingsCatalog

/**
 * Connects [YModuleSettings] to [YCommonSettingsScreen]: typed parsing, persistence, reset, bulk
 * edits and backup-compatible state stay in the View-free settings binding.
 */
@Composable
fun YCommonSettingsHost(
    settings: YModuleSettings,
    catalog: YSettingsCatalog,
    modifier: Modifier = Modifier,
    title: String = "",
    favorites: Set<String> = emptySet(),
    onFavoritesChange: ((Set<String>) -> Unit)? = null,
    onAction: (YSettingDescriptor) -> Unit = {},
    onBulkChange: ((Set<String>, String) -> Unit)? = null,
    writeGuard: () -> Boolean = { true },
    enabled: Boolean = true,
    readOnlyReason: String = "",
    valueFormatter: ((YSettingDescriptor, String) -> String)? = null,
    refreshKey: Any? = null,
    onSaveResult: ((YModuleSettings.SaveResult) -> Unit)? = null
) {
    var tick by remember { mutableIntStateOf(0) }
    val values = remember(settings, tick, refreshKey, settings.revision) { settings.stringValues() }
    val error = remember(settings, tick, refreshKey, settings.revision) { settings.lastError }
    YCommonSettingsScreen(
        catalog = catalog,
        values = values,
        onValueChange = { key, value ->
            val result = settings.setString(key, value)
            onSaveResult?.invoke(result)
            tick++
        },
        modifier = modifier,
        title = title,
        favorites = favorites,
        onFavoritesChange = onFavoritesChange,
        onAction = onAction,
        onReset = {
            val result = settings.reset()
            onSaveResult?.invoke(result)
            tick++
        },
        onBulkChange = { keys, value ->
            if (onBulkChange != null) {
                onBulkChange.invoke(keys, value)
            } else {
                val result = settings.bulkSet(keys, value)
                onSaveResult?.invoke(result)
            }
            tick++
        },
        writeGuard = writeGuard,
        enabled = enabled,
        readOnlyReason = readOnlyReason,
        saving = false,
        saveError = error,
        onRetrySave = {
            settings.reload()
            tick++
        },
        valueFormatter = valueFormatter
    )
}
