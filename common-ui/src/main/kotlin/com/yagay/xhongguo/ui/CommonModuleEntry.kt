package com.yagay.xhongguo.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import com.yagay.common.CommonModuleActions
import com.yagay.common.CommonModuleNotification

/** Module entry points. No foreground service; destructive actions only after caller confirmation. */
class CommonModuleEntry(
    private val activity: Activity, private val prefs: SharedPreferences,
    private val name: String, private val noticeId: Int, private val permissionRequest: Int,
    private val theme: () -> UiTheme, private val settings: () -> Intent,
    private val connected: () -> Boolean, private val enabled: () -> Boolean,
    private val toggle: () -> Unit, private val restart: () -> Unit
) {
    private val prefix = activity.packageName + ".ENTRY."
    private fun toast(s: String) { Toast.makeText(activity, s, Toast.LENGTH_SHORT).show() }
    private fun intent(action: String, request: Int) = CommonModuleNotification.activityIntent(activity, settings()
        .setAction(prefix + action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), request)
    fun configure() {
        val active = prefs.getBoolean("notification", false)
        AlertDialog.Builder(theme().dialogContext()).setTitle("通知栏模块快捷入口")
            .setMessage("按需启用；可打开设置、启停模块及重启宿主。不会启动常驻服务，修改配置及停止宿主仍需确认。")
            .setNegativeButton("取消", null).setNeutralButton("关闭") { _, _ -> prefs.edit().putBoolean("notification", false).apply(); CommonModuleNotification.cancel(activity, noticeId) }
            .setPositiveButton(if (active) "刷新" else "启用") { _, _ ->
                if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), permissionRequest)
                else { prefs.edit().putBoolean("notification", true).apply(); refresh(true) }
            }.showStyled(theme())
    }
    fun permissionResult(code:Int,results:IntArray):Boolean{
        if(code!=permissionRequest)return false
        if(results.firstOrNull()==PackageManager.PERMISSION_GRANTED){prefs.edit().putBoolean("notification",true).apply();refresh(true)}
        else toast("通知权限未授予")
        return true
    }
    fun refresh(feedback: Boolean) {
        if (!prefs.getBoolean("notification", false)) return
        val open = intent("SETTINGS", noticeId)
        val text = if (!connected()) "等待 LSPosed 连接" else if (enabled()) "模块已启用" else "模块已停用"
        val result = CommonModuleNotification.post(activity, "module_shortcut", "$name 快捷入口", noticeId,
            CommonIcons.notificationIcon(activity, "yc_notice_module", android.R.drawable.ic_menu_manage), "$name 模块", text, open, listOf(
                CommonModuleNotification.Action("设置", open, CommonIcons.notificationIcon(activity, "ic_nav_features", android.R.drawable.ic_menu_edit)),
                CommonModuleNotification.Action("启停模块", intent("TOGGLE", noticeId + 1), CommonIcons.notificationIcon(activity, "yc_notice_power", android.R.drawable.ic_menu_view)),
                CommonModuleNotification.Action("重启宿主", intent("RESTART", noticeId + 2), CommonIcons.notificationIcon(activity, "yc_notice_refresh", android.R.drawable.ic_menu_close_clear_cancel))))
        if (feedback) toast(if (result == CommonModuleNotification.Result.POSTED) "快捷入口已显示" else "通知不可用：" + result.name)
    }
    fun handle(source: Intent?) {
        val action = source?.action ?: return
        if (!action.startsWith(prefix)) return
        source.action = Intent.ACTION_MAIN
        if (!prefs.getBoolean("notification", false)) return
        if (action == prefix + "RESTART") restart()
        if (action == prefix + "TOGGLE") {
            if (!connected()) { toast("请先连接 LSPosed"); return }
            val was = enabled()
            AlertDialog.Builder(theme().dialogContext()).setTitle(if (was) "停用模块" else "启用模块")
                .setMessage("只修改模块总开关，保留其他功能配置。")
                .setNegativeButton("取消", null).setPositiveButton("确认") { _, _ ->
                    if (connected() && enabled() == was) toggle() else toast("配置或连接已变化，请重新操作")
                }.showStyled(theme())
        }
    }
    fun launcherVisibility(alias: ComponentName) {
        val visible = activity.packageManager.getComponentEnabledSetting(alias) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (!visible) { toast(if (CommonModuleActions.launcherAlias(activity, alias, true, true)) "桌面图标已恢复" else "恢复失败"); return }
        AlertDialog.Builder(theme().dialogContext()).setTitle("隐藏模块桌面图标")
            .setMessage("只隐藏模块自身桌面图标。请先确认可以通过 LSPosed 管理器打开设置。")
            .setNegativeButton("取消", null).setPositiveButton("确认隐藏") { _, _ ->
                if (!connected()) { toast("框架未连接，不允许隐藏"); return@setPositiveButton }
                toast(if (CommonModuleActions.launcherAlias(activity, alias, false, true)) "桌面图标已隐藏，可通过 LSPosed 打开设置" else "隐藏失败")
            }.showStyled(theme())
    }
}
