package com.yagay.common.sdk.plugin;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import java.util.List;

/**
 * Optional, user-operated launcher alias controls. No root, package-wide disable,
 * background commands or permissions for modifying another application.
 */
public final class YPluginLauncherIcons {
    public static final String REQUEST = "com.yagay.ycommon.SET_PLUGIN_LAUNCHER_ICON";
    public static final String EXTRA_SHOWN = "com.yagay.ycommon.LAUNCHER_ICON_SHOWN";
    private static final String OPT_IN = "com.yagay.ycommon.PLUGIN_LAUNCHER_ICONS";
    private static final String CONTROL = "com.yagay.common.sdk.plugin.YPluginLauncherActivity";
    private YPluginLauncherIcons() {}

    private static ComponentName alias(String pkg){
        // Retain the conventional name so migrated APKs preserve the owner's existing choice.
        return new ComponentName(pkg,pkg+".PluginLauncher");
    }
    private static android.os.Bundle metadata(Context c,String pkg) throws PackageManager.NameNotFoundException {
        return c.getPackageManager().getApplicationInfo(pkg,PackageManager.GET_META_DATA).metaData;
    }
    /** Null means the app has not opted in or the alias is unavailable to this caller. */
    public static Boolean current(Context c,String pkg) {
        try {
            var meta=metadata(c,pkg);
            if(meta==null||!meta.getBoolean(OPT_IN,false))return null;
            var pm=c.getPackageManager();
            var component=alias(pkg);
            var ai=pm.getActivityInfo(component,PackageManager.MATCH_DISABLED_COMPONENTS);
            if(!pkg.equals(ai.packageName)||ai.targetActivity==null)return null;
            return switch(pm.getComponentEnabledSetting(component)){
                case PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true;
                case PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> ai.enabled;
                default -> false;
            };
        }catch(PackageManager.NameNotFoundException|RuntimeException invalid){return null;}
    }
    /** Read-only public launcher status of a discovered plugin; the request changes only that plugin's alias. */
    public static Boolean manageable(Context c,String pkg){
        if(c.getPackageName().equals(pkg))return null;
        try{
            var ai=c.getPackageManager().getActivityInfo(new ComponentName(pkg,CONTROL),0);
            if(!ai.enabled||!ai.exported||!pkg.equals(ai.packageName)||!CONTROL.equals(ai.name))return null;
            return current(c,pkg);
        }catch(PackageManager.NameNotFoundException|RuntimeException invalid){return null;}
    }
    /** Launch with startActivityForResult so the receiver can verify the Android-supplied calling package. */
    public static Intent request(String pkg,boolean shown){
        return new Intent(REQUEST).setComponent(new ComponentName(pkg,CONTROL)).putExtra(EXTRA_SHOWN,shown);
    }
    /** Only the calling app's alias can be written. No writable package parameter. */
    public static boolean setLocal(Context c,boolean shown){
        String pkg=c.getPackageName();
        if(current(c,pkg)==null)return false;
        try{
            c.getPackageManager().setComponentEnabledSetting(alias(pkg),shown
                    ?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
            return Boolean.valueOf(shown).equals(current(c,pkg));
        }catch(RuntimeException unavailable){return false;}
    }
    enum Authority { DENY, CONFIRM, DIRECT }
    static Authority authority(Context c,String caller){
        if(caller==null||caller.equals(c.getPackageName())||!YPluginProtocol.validPackage(caller))return Authority.DENY;
        try{
            var meta=metadata(c,c.getPackageName());
            if(meta==null||!meta.getBoolean(OPT_IN,false))return Authority.DENY;
            var pm=c.getPackageManager();
            var query=new Intent(YPluginProtocol.MANAGER_ENTRY).setPackage(caller);
            boolean manager=pm.queryIntentActivities(query,PackageManager.GET_META_DATA).stream().anyMatch(r->{
                var a=r.activityInfo;
                return a!=null&&a.enabled&&a.exported&&a.applicationInfo!=null&&a.applicationInfo.enabled&&
                    caller.equals(a.packageName)&&a.metaData!=null&&
                    a.metaData.getInt(YPluginProtocol.MANAGER_PROTOCOL,0)==YPluginProtocol.VERSION;
            });
            if(!manager)return Authority.DENY;
            List<String> explicit=YPluginIntegrationPolicy.parsePackages(meta.getString(YPluginIntegrationPolicy.HOSTS_METADATA,""));
            boolean auto=meta.getBoolean(YPluginIntegrationPolicy.AUTO_HOST_METADATA,false);
            if(!explicit.isEmpty()? !explicit.contains(caller) : !auto)return Authority.DENY;
            // Trust the ordinary same-signer policy for direct execution. An explicit call to a
            // different signer (or an ambiguous auto-discovery) always needs local user consent.
            return YAndroidPluginPolicy.read(c).hosts().contains(caller)&&
                    pm.checkSignatures(c.getPackageName(),caller)==PackageManager.SIGNATURE_MATCH
                    ?Authority.DIRECT:Authority.CONFIRM;
        }catch(PackageManager.NameNotFoundException|RuntimeException invalid){return Authority.DENY;}
    }
}
