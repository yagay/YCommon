package com.yagay.common

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import com.yagay.common.ui.CommonIcons
import com.yagay.common.ui.R
import java.util.concurrent.CopyOnWriteArrayList
import java.util.function.BooleanSupplier

/** Pure pending-request state so late permission results cannot re-enable a later disable. */
internal class YCommonNotificationPermissionState {
    @Volatile var pending: Boolean = false
        private set

    fun request() {
        pending = true
    }

    fun cancel() {
        pending = false
    }

    fun result(granted: Boolean): Boolean {
        val shouldEnable = granted && pending
        pending = false
        return shouldEnable
    }
}

/**
 * View-free module entry controller: optional notification quick entry (settings, toggle, restart),
 * notification permission handling and launcher-alias visibility. Compose screens own confirmation
 * dialogs and feedback; no foreground service or silent privileged action is introduced.
 */
class YCommonModuleEntry(
    private val activity: Activity,
    private val prefs: SharedPreferences,
    private val name: String,
    private val noticeId: Int,
    private val permissionRequest: Int,
    private val settingsIntent: Intent,
    private val connected: BooleanSupplier,
    private val enabled: BooleanSupplier,
    private val toggle: Runnable,
    private val restart: Runnable
) {
    enum class Action { SETTINGS, TOGGLE, RESTART, NONE }

    /** Observable state change for Compose screens; callbacks run on the calling thread. */
    fun interface Listener {
        fun onChanged()
    }

    private val prefix = activity.packageName + ".ENTRY."
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val permissionState = YCommonNotificationPermissionState()

    fun addListener(listener: Listener) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        listeners.forEach { it.onChanged() }
    }

    init {
        require(settingsIntent.component != null) { "settingsIntent must be explicit" }
        require(noticeId != 0) { "noticeId" }
    }

    fun notificationEnabled(): Boolean = prefs.getBoolean(PREFS_KEY, false)

    fun isConnected(): Boolean = connected.asBoolean

    fun isModuleEnabled(): Boolean = enabled.asBoolean

    fun openSettings() {
        runCatching { activity.startActivity(Intent(settingsIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun restartHost() {
        restart.run()
    }

    fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    /** Requests POST_NOTIFICATIONS on API 33+; returns true when a request was launched. */
    fun requestNotificationPermission(): Boolean {
        if (!needsNotificationPermission()) return false
        activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), permissionRequest)
        return true
    }

    /**
     * Enables/disables the notification entry. Enabling without permission keeps the preference off
     * and launches the system permission request; [permissionResult] completes it on grant.
     */
    fun setNotificationEnabled(value: Boolean) {
        if (!value) {
            permissionState.cancel()
            prefs.edit().putBoolean(PREFS_KEY, false).apply()
            CommonModuleNotification.cancel(activity, noticeId)
            notifyChanged()
            return
        }
        if (needsNotificationPermission()) {
            permissionState.request()
            requestNotificationPermission()
            return
        }
        permissionState.cancel()
        prefs.edit().putBoolean(PREFS_KEY, true).apply()
        refresh()
        notifyChanged()
    }

    /** Forward from Activity.onRequestPermissionsResult. Returns true when this request was ours. */
    fun permissionResult(requestCode: Int, grantResults: IntArray): Boolean {
        if (requestCode != permissionRequest) return false
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        if (permissionState.result(granted)) {
            prefs.edit().putBoolean(PREFS_KEY, true).apply()
            refresh()
        }
        notifyChanged()
        return true
    }

    fun statusText(): String = when {
        !connected.asBoolean -> activity.getString(R.string.yc_entry_waiting)
        enabled.asBoolean -> activity.getString(R.string.yc_entry_enabled)
        else -> activity.getString(R.string.yc_entry_disabled)
    }

    /** Posts or refreshes the quick-entry notification. Returns null when the entry is disabled. */
    fun refresh(): CommonModuleNotification.Result? {
        if (!prefs.getBoolean(PREFS_KEY, false)) return null
        val open = activityIntent("SETTINGS", noticeId)
        val toggleIntent = activityIntent("TOGGLE", noticeId + 1)
        val restartIntent = activityIntent("RESTART", noticeId + 2)
        val title = activity.getString(R.string.yc_entry_notification)
        val actions = listOf(
            CommonModuleNotification.Action(
                activity.getString(R.string.yc_hosted_settings), open,
                CommonIcons.notificationIcon(activity, "ic_nav_features", android.R.drawable.ic_menu_edit)
            ),
            CommonModuleNotification.Action(
                activity.getString(R.string.yc_entry_toggle), toggleIntent,
                CommonIcons.notificationIcon(activity, "yc_notice_power", android.R.drawable.ic_menu_view)
            ),
            CommonModuleNotification.Action(
                activity.getString(R.string.yc_entry_restart), restartIntent,
                CommonIcons.notificationIcon(activity, "yc_notice_refresh", android.R.drawable.ic_menu_close_clear_cancel)
            )
        )
        return CommonModuleNotification.post(
            activity, CHANNEL, title, noticeId,
            CommonIcons.notificationIcon(activity, "yc_notice_module", android.R.drawable.ic_menu_manage),
            title, statusText(), open, actions
        )
    }

    /** Handle a quick-entry action delivered to the settings Activity. */
    fun handle(intent: Intent?): Action {
        val action = intent?.action ?: return Action.NONE
        if (!action.startsWith(prefix)) return Action.NONE
        intent.action = Intent.ACTION_MAIN
        if (!prefs.getBoolean(PREFS_KEY, false)) return Action.NONE
        return when (action) {
            prefix + "RESTART" -> {
                restart.run()
                Action.RESTART
            }
            prefix + "TOGGLE" -> Action.TOGGLE
            prefix + "SETTINGS" -> Action.SETTINGS
            else -> Action.NONE
        }
    }

    /** Apply a toggle after caller confirmation; fails if connectivity or state changed meanwhile. */
    fun confirmToggle(expectedEnabled: Boolean): Boolean {
        if (!connected.asBoolean || enabled.asBoolean != expectedEnabled) return false
        toggle.run()
        return true
    }

    fun launcherVisible(alias: ComponentName): Boolean =
        activity.packageManager.getComponentEnabledSetting(alias) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    /** Hide/restore a declared launcher alias; hiding requires a connected framework recovery path. */
    fun setLauncherVisible(alias: ComponentName, visible: Boolean, recoveryAvailable: Boolean = true): Boolean {
        if (!visible && !connected.asBoolean) return false
        val changed = CommonModuleActions.launcherAlias(activity, alias, visible, recoveryAvailable)
        if (changed) notifyChanged()
        return changed
    }

    private fun activityIntent(action: String, request: Int): android.app.PendingIntent {
        val intent = Intent(settingsIntent)
            .setAction(prefix + action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return CommonModuleNotification.activityIntent(activity, intent, request)
    }

    companion object {
        const val PREFS_KEY = "notification"
        const val CHANNEL = "module_shortcut"
    }
}
