package com.yagay.common

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

/** Only host-supplied package/component identities. No Root, force-stop, or package-specific logic. */
object CommonModuleActions {
    data class HostInfo(val packageName:String,val versionName:String?,val versionCode:Long,val updatedAt:Long)
    @JvmStatic fun hostInfo(context:Context,packageName:String):HostInfo?=try {
        val p=context.packageManager.getPackageInfo(packageName,0)
        HostInfo(packageName,p.versionName,p.longVersionCode,p.lastUpdateTime)
    }catch(_:Exception){null}
    @JvmStatic fun launch(context:Context,packageName:String):Boolean=try {
        val intent=context.packageManager.getLaunchIntentForPackage(packageName)
        if(intent==null)false else { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true }
    }catch(_:Exception){false}
    @JvmStatic fun appInfo(context:Context,packageName:String):Boolean=try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",packageName,null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true
    }catch(_:Exception){false}
    /** Disable only an explicitly declared launcher alias targeting another Activity in this module.
     * The caller must retain a verified recovery entry (for example LSPosed settings). */
    @JvmStatic fun launcherAlias(context:Context,alias:ComponentName,visible:Boolean,recoveryAvailable:Boolean):Boolean=try {
        if(alias.packageName!=context.packageName||(!visible&&!recoveryAvailable))false else {
            val pm=context.packageManager
            val info=pm.getActivityInfo(alias,PackageManager.MATCH_DISABLED_COMPONENTS)
            if(info.targetActivity.isNullOrBlank()||info.targetActivity==info.name)false else {
                pm.setComponentEnabledSetting(alias,if(visible)PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);true
            }
        }
    }catch(_:Exception){false}
}
