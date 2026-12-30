package com.yagay.common.compose

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yagay.common.YCommonModuleUpdater
import com.yagay.common.YCommonUpdateError
import com.yagay.common.hosted.YHostedFormat
import com.yagay.common.hosted.YHostedTone
import com.yagay.common.ui.R as UiR

/** Creates and remembers a module updater bound to the host's public release manifest. */
@Composable
fun rememberYCommonModuleUpdater(
    repository: String,
    apkName: String,
    manifestName: String,
    context: Context = LocalContext.current
): YCommonModuleUpdater {
    val appContext = context.applicationContext
    return remember(appContext, repository, apkName, manifestName) {
        YCommonModuleUpdater(appContext, repository, apkName, manifestName)
    }
}

@Composable
private fun yCommonUpdateErrorText(code: String, httpStatus: Int = 0): String = when (code) {
    YCommonUpdateError.INVALID_MANIFEST, YCommonUpdateError.MANIFEST_TOO_LARGE ->
        stringResource(UiR.string.yc_update_invalid_manifest)
    YCommonUpdateError.SIGNATURE_MISMATCH ->
        stringResource(UiR.string.yc_update_signature_mismatch)
    YCommonUpdateError.INSTALL_FAILED ->
        stringResource(UiR.string.yc_update_install_failed)
    YCommonUpdateError.NOT_DOWNLOADED ->
        stringResource(UiR.string.yc_update_not_downloaded)
    YCommonUpdateError.SETTINGS_FAILED ->
        stringResource(UiR.string.yc_update_settings_failed)
    YCommonUpdateError.RELEASE_PAGE_FAILED ->
        stringResource(UiR.string.yc_update_release_page_failed)
    YCommonUpdateError.DOWNLOAD_FAILED, YCommonUpdateError.CACHE_UNAVAILABLE,
    YCommonUpdateError.CACHE_CLEAR_FAILED, YCommonUpdateError.SAVE_FAILED,
    YCommonUpdateError.CANCELLED ->
        stringResource(UiR.string.yc_update_download_failed)
    YCommonUpdateError.VERIFY_FAILED, YCommonUpdateError.SIZE_MISMATCH,
    YCommonUpdateError.DIGEST_MISMATCH, YCommonUpdateError.INVALID_RELEASE_INFO,
    YCommonUpdateError.UNRECOGNIZED_APK, YCommonUpdateError.APK_METADATA_MISMATCH,
    YCommonUpdateError.APK_SIGNATURE_MISMATCH, YCommonUpdateError.DISALLOWED_SOURCE,
    YCommonUpdateError.INVALID_REDIRECT, YCommonUpdateError.TOO_MANY_REDIRECTS ->
        stringResource(UiR.string.yc_update_verify_failed)
    YCommonUpdateError.ELIGIBILITY_CHANGED ->
        stringResource(UiR.string.yc_update_eligibility_changed)
    YCommonUpdateError.CHECK_FAILED ->
        stringResource(UiR.string.yc_update_check_failed_generic)
    YCommonUpdateError.HTTP_ERROR ->
        if (httpStatus > 0) stringResource(UiR.string.yc_update_http_failed, httpStatus)
        else stringResource(UiR.string.yc_update_check_failed_generic)
    else -> stringResource(UiR.string.yc_update_failed_generic)
}

/**
 * Compose module update screen backed by [YCommonModuleUpdater]: six-hour automatic check,
 * interactive check, release notes, download progress/cancel, install permission hand-off and
 * verified APK installation through the system installer.
 */
@Composable
fun YCommonUpdateScreen(
    updater: YCommonModuleUpdater,
    modifier: Modifier = Modifier,
    title: String = "",
    autoCheck: Boolean = true,
    showReleaseNotes: Boolean = true
) {
    val metrics = yCommonMetrics()
    var state by remember(updater) { mutableStateOf(updater.currentState()) }
    DisposableEffect(updater) {
        val listener = YCommonModuleUpdater.Listener { state = it }
        updater.setListener(listener)
        state = updater.currentState()
        onDispose { updater.setListener(null) }
    }
    LaunchedEffect(updater, autoCheck) {
        if (autoCheck) updater.checkAutomatic()
    }
    val busy = state.phase == YCommonModuleUpdater.Phase.CHECKING || state.phase == YCommonModuleUpdater.Phase.DOWNLOADING
    val entry = state.entry
    val statusText = when (state.phase) {
        YCommonModuleUpdater.Phase.IDLE -> stringResource(UiR.string.yc_update_check)
        YCommonModuleUpdater.Phase.CHECKING -> stringResource(UiR.string.yc_update_checking)
        YCommonModuleUpdater.Phase.UP_TO_DATE -> stringResource(UiR.string.yc_update_latest, entry?.name.orEmpty())
        YCommonModuleUpdater.Phase.AVAILABLE -> stringResource(UiR.string.yc_update_available, entry?.name.orEmpty())
        YCommonModuleUpdater.Phase.NO_MANIFEST -> stringResource(UiR.string.yc_update_no_manifest)
        YCommonModuleUpdater.Phase.DOWNLOADING -> stringResource(UiR.string.yc_update_downloading, state.progress.coerceAtLeast(0))
        YCommonModuleUpdater.Phase.READY -> stringResource(UiR.string.yc_update_ready)
        YCommonModuleUpdater.Phase.PERMISSION_REQUIRED -> stringResource(UiR.string.yc_update_permission)
        YCommonModuleUpdater.Phase.ERROR -> yCommonUpdateErrorText(state.error, state.httpStatus)
    }
    val actionErrorText = if (state.actionError.isNotBlank()) {
        yCommonUpdateErrorText(state.actionError)
    } else ""
    val statusTone = when (state.phase) {
        YCommonModuleUpdater.Phase.ERROR -> YHostedTone.DANGER
        YCommonModuleUpdater.Phase.PERMISSION_REQUIRED, YCommonModuleUpdater.Phase.NO_MANIFEST -> YHostedTone.WARNING
        YCommonModuleUpdater.Phase.AVAILABLE, YCommonModuleUpdater.Phase.READY -> YHostedTone.ACCENT
        YCommonModuleUpdater.Phase.UP_TO_DATE -> YHostedTone.SUCCESS
        else -> YHostedTone.NEUTRAL
    }
    Column(
        modifier.fillMaxWidth().padding(horizontal = metrics.pagePadding.dp, vertical = metrics.cardGap.dp),
        verticalArrangement = Arrangement.spacedBy(metrics.cardGap.dp)
    ) {
        Text(
            title.ifBlank { stringResource(UiR.string.yc_update_title) },
            style = MaterialTheme.typography.titleMedium
        )
        if (state.installedVersionCode in 1 until Long.MAX_VALUE) {
            Text(
                stringResource(UiR.string.yc_update_installed_version, state.installedVersionCode),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        YHostedBanner(text = statusText, tone = statusTone)
        if (actionErrorText.isNotBlank()) {
            YHostedBanner(text = actionErrorText, tone = YHostedTone.DANGER)
        }
        if (entry != null && state.updateAvailable) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(metrics.cardPaddingH.dp),
                    verticalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)
                ) {
                    Text(entry.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(UiR.string.yc_update_size, YHostedFormat.humanBytes(entry.size)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!state.signatureMatches) {
                        YHostedBanner(
                            text = stringResource(UiR.string.yc_update_signature_mismatch),
                            tone = YHostedTone.DANGER
                        )
                    }
                    if (showReleaseNotes && entry.notes.isNotBlank()) {
                        Text(
                            stringResource(UiR.string.yc_update_notes),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            entry.notes.take(12000),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        if (state.phase == YCommonModuleUpdater.Phase.DOWNLOADING) {
            YProgress(state.progress.coerceIn(0, 100) / 100f)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.cardGap.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (state.phase) {
                YCommonModuleUpdater.Phase.AVAILABLE -> {
                    if (state.signatureMatches) {
                        Button(onClick = { updater.download() }, enabled = !busy) {
                            Text(stringResource(UiR.string.yc_update_download))
                        }
                    }
                }
                YCommonModuleUpdater.Phase.PERMISSION_REQUIRED -> {
                    if (state.signatureMatches) {
                        Button(onClick = { updater.download() }) {
                            Text(stringResource(UiR.string.yc_update_download))
                        }
                    }
                    TextButton(onClick = { updater.openInstallPermissionSettings() }) {
                        Text(stringResource(UiR.string.yc_update_open_settings))
                    }
                }
                YCommonModuleUpdater.Phase.DOWNLOADING -> {
                    TextButton(onClick = { updater.cancelDownload() }) {
                        Text(stringResource(UiR.string.yc_update_cancel))
                    }
                }
                YCommonModuleUpdater.Phase.READY -> {
                    Button(onClick = { updater.installDownloaded() }) {
                        Text(stringResource(UiR.string.yc_update_install))
                    }
                }
                else -> Unit
            }
            if (state.phase != YCommonModuleUpdater.Phase.DOWNLOADING) {
                TextButton(onClick = { updater.checkInteractive() }, enabled = !busy) {
                    Text(stringResource(UiR.string.yc_update_check))
                }
            }
            if (entry != null) {
                TextButton(onClick = { updater.openReleasePage() }, enabled = !busy) {
                    Text(stringResource(UiR.string.yc_update_release_page))
                }
            }
        }
        if (state.phase == YCommonModuleUpdater.Phase.PERMISSION_REQUIRED) {
            Text(
                stringResource(UiR.string.yc_update_permission),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            stringResource(UiR.string.yc_update_auto_check),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Dialog wrapper around [YCommonUpdateScreen] for hosts that prefer an overlay. */
@Composable
fun YCommonUpdateDialog(
    updater: YCommonModuleUpdater,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    autoCheck: Boolean = true
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                YCommonUpdateScreen(updater = updater, title = title, autoCheck = autoCheck)
                Row(Modifier.fillMaxWidth().padding(horizontal = yCommonMetrics().pagePadding.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_close)) }
                }
            }
        }
    }
}
