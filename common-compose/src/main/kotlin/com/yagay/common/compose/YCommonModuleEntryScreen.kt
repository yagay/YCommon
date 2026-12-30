package com.yagay.common.compose

import android.content.ComponentName
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yagay.common.CommonModuleNotification
import com.yagay.common.YCommonModuleEntry
import com.yagay.common.hosted.YHostedTone
import com.yagay.common.ui.R as UiR

/**
 * Compose module entry settings: notification quick entry, launcher icon visibility, module
 * toggle and host restart. Confirmation dialogs remain in the UI; [YCommonModuleEntry] owns
 * notification posting, permission forwarding and alias actions.
 */
@Composable
fun YCommonModuleEntryScreen(
    entry: YCommonModuleEntry,
    modifier: Modifier = Modifier,
    launcherAlias: ComponentName? = null,
    recoveryAvailable: Boolean = true,
    title: String = "",
    onMessage: (String) -> Unit = {}
) {
    val metrics = yCommonMetrics()
    val lifecycleOwner = LocalLifecycleOwner.current
    var notification by remember(entry) { mutableStateOf(entry.notificationEnabled()) }
    var launcherVisible by remember(entry, launcherAlias) {
        mutableStateOf(launcherAlias?.let { entry.launcherVisible(it) } ?: true)
    }
    var message by remember(entry) { mutableStateOf("") }
    var messageTone by remember(entry) { mutableStateOf(YHostedTone.NEUTRAL) }
    var confirmToggle by remember { mutableStateOf<Boolean?>(null) }
    var confirmHide by remember { mutableStateOf(false) }
    var awaitingPermission by remember(entry) { mutableStateOf(false) }
    var refreshTick by remember(entry) { mutableIntStateOf(0) }
    val currentOnMessage by rememberUpdatedState(onMessage)
    val posted = stringResource(UiR.string.yc_entry_posted)
    val permissionDenied = stringResource(UiR.string.yc_entry_permission_denied)
    val permissionRequest = stringResource(UiR.string.yc_entry_permission_request)
    val connectFirst = stringResource(UiR.string.yc_entry_connect_first)
    val launcherHidden = stringResource(UiR.string.yc_entry_launcher_hidden)
    val launcherRestored = stringResource(UiR.string.yc_entry_launcher_restored)
    val launcherFailed = stringResource(UiR.string.yc_entry_launcher_failed)
    fun report(text: String, tone: YHostedTone) {
        message = text
        messageTone = tone
        currentOnMessage(text)
    }
    val unavailableTexts = mapOf(
        CommonModuleNotification.Result.PERMISSION_REQUIRED to
            stringResource(UiR.string.yc_entry_unavailable, permissionDenied),
        CommonModuleNotification.Result.BLOCKED to
            stringResource(UiR.string.yc_entry_unavailable, stringResource(UiR.string.yc_entry_unavailable_blocked)),
        CommonModuleNotification.Result.FAILED to
            stringResource(UiR.string.yc_entry_unavailable, stringResource(UiR.string.yc_entry_unavailable_failed))
    )

    DisposableEffect(entry, lifecycleOwner) {
        val listener = YCommonModuleEntry.Listener { refreshTick++ }
        entry.addListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            entry.removeListener(listener)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(entry, launcherAlias, refreshTick) {
        notification = entry.notificationEnabled()
        if (launcherAlias != null) launcherVisible = entry.launcherVisible(launcherAlias)
        if (!awaitingPermission) return@LaunchedEffect
        if (notification) {
            awaitingPermission = false
            val result = entry.refresh()
            if (result == CommonModuleNotification.Result.POSTED) report(posted, YHostedTone.SUCCESS)
            else if (result != null) report(unavailableTexts[result] ?: result.name, YHostedTone.WARNING)
        } else if (!entry.needsNotificationPermission()) {
            awaitingPermission = false
            entry.setNotificationEnabled(true)
            notification = entry.notificationEnabled()
            if (notification) {
                val result = entry.refresh()
                if (result == CommonModuleNotification.Result.POSTED) report(posted, YHostedTone.SUCCESS)
                else if (result != null) report(unavailableTexts[result] ?: result.name, YHostedTone.WARNING)
            } else {
                report(permissionDenied, YHostedTone.WARNING)
            }
        } else {
            awaitingPermission = false
            report(permissionDenied, YHostedTone.WARNING)
        }
    }

    if (confirmToggle != null) {
        val wasEnabled = confirmToggle ?: false
        AlertDialog(
            onDismissRequest = { confirmToggle = null },
            title = { Text(stringResource(UiR.string.yc_entry_toggle)) },
            text = { Text(stringResource(UiR.string.yc_entry_toggle_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmToggle = null
                    if (!entry.isConnected()) report(connectFirst, YHostedTone.WARNING)
                    else if (entry.confirmToggle(wasEnabled)) report(entry.statusText(), YHostedTone.SUCCESS)
                    else report(connectFirst, YHostedTone.WARNING)
                }) { Text(stringResource(UiR.string.yc_hosted_ok)) }
            },
            dismissButton = { TextButton(onClick = { confirmToggle = null }) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
        )
    }
    if (confirmHide) {
        AlertDialog(
            onDismissRequest = { confirmHide = false },
            title = { Text(stringResource(UiR.string.yc_entry_launcher)) },
            text = { Text(stringResource(UiR.string.yc_entry_hide_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmHide = false
                    val alias = launcherAlias ?: return@TextButton
                    if (!entry.isConnected()) {
                        report(connectFirst, YHostedTone.WARNING)
                    } else if (entry.setLauncherVisible(alias, false, recoveryAvailable)) {
                        launcherVisible = false
                        report(launcherHidden, YHostedTone.SUCCESS)
                    } else {
                        report(launcherFailed, YHostedTone.DANGER)
                    }
                }) { Text(stringResource(UiR.string.yc_hosted_ok)) }
            },
            dismissButton = { TextButton(onClick = { confirmHide = false }) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
        )
    }
    Column(
        modifier.fillMaxWidth().padding(horizontal = metrics.pagePadding.dp, vertical = metrics.cardGap.dp),
        verticalArrangement = Arrangement.spacedBy(metrics.cardGap.dp)
    ) {
        Text(
            title.ifBlank { stringResource(UiR.string.yc_entry_notification) },
            style = MaterialTheme.typography.titleMedium
        )
        YSwitchControl(
            text = stringResource(UiR.string.yc_entry_notification),
            checked = notification,
            description = stringResource(UiR.string.yc_entry_notification_desc),
            onCheckedChange = { next ->
                if (!next) {
                    awaitingPermission = false
                    entry.setNotificationEnabled(false)
                    notification = entry.notificationEnabled()
                    message = ""
                } else if (entry.needsNotificationPermission()) {
                    awaitingPermission = true
                    entry.setNotificationEnabled(true)
                    notification = entry.notificationEnabled()
                    report(permissionRequest, YHostedTone.NEUTRAL)
                } else {
                    awaitingPermission = false
                    entry.setNotificationEnabled(true)
                    notification = entry.notificationEnabled()
                    if (notification) {
                        val result = entry.refresh()
                        if (result == CommonModuleNotification.Result.POSTED) report(posted, YHostedTone.SUCCESS)
                        else if (result != null) report(unavailableTexts[result] ?: result.name, YHostedTone.WARNING)
                    } else {
                        message = ""
                    }
                }
            }
        )
        if (launcherAlias != null) {
            YSwitchControl(
                text = stringResource(UiR.string.yc_entry_launcher),
                checked = launcherVisible,
                description = if (launcherVisible) "" else stringResource(UiR.string.yc_entry_launcher_hidden),
                onCheckedChange = { next ->
                    if (!next) {
                        confirmHide = true
                    } else if (entry.setLauncherVisible(launcherAlias, true, recoveryAvailable)) {
                        launcherVisible = true
                        report(launcherRestored, YHostedTone.SUCCESS)
                    } else {
                        report(launcherFailed, YHostedTone.DANGER)
                    }
                }
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.cardGap.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            YSecondaryButton(
                text = stringResource(UiR.string.yc_entry_toggle),
                onClick = { confirmToggle = entry.isModuleEnabled() },
                modifier = Modifier.weight(1f)
            )
            YSecondaryButton(
                text = stringResource(UiR.string.yc_entry_restart),
                onClick = { entry.restartHost() },
                modifier = Modifier.weight(1f)
            )
        }
        TextButton(onClick = { entry.openSettings() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(UiR.string.yc_hosted_settings))
        }
        if (message.isNotBlank()) {
            YHostedBanner(text = message, tone = messageTone)
        }
    }
}
