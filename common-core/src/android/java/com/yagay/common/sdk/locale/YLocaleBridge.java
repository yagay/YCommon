package com.yagay.common.sdk.locale;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.net.Uri;
import android.os.Bundle;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.common.sdk.plugin.YAndroidPluginPolicy;

/** Host policy is read-only across APKs; transport is an explicit same-signer pull. */
public final class YLocaleBridge {
    public static final String SUFFIX = ".ycommon.locale", METHOD = "read_locale_v1";
    private static final String PREFS = "ycommon_locale_host_v1";
    private YLocaleBridge() {}
    private static SharedPreferences prefs(Context c) {
        if (!YAndroidPluginPolicy.read(c).localeHost()) throw new SecurityException("not locale host");
        return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
    }
    public static boolean enabled(Context host) { return prefs(host).getBoolean("enabled",true); }
    public static void setEnabled(Context host,boolean enabled) { prefs(host).edit().putBoolean("enabled",enabled).apply(); }
    public static String override(Context host,String pkg) {
        if (!YPluginProtocol.validPackage(pkg)) throw new IllegalArgumentException("invalid package");
        return YLocalePolicy.validate(prefs(host).getString("override:"+pkg,YLocalePolicy.INHERIT),true);
    }
    public static void setOverride(Context host,String pkg,String value) {
        if (!YPluginProtocol.validPackage(pkg)) throw new IllegalArgumentException("invalid package");
        YLocalePolicy.validate(value,true);
        SharedPreferences.Editor e=prefs(host).edit();
        if (YLocalePolicy.INHERIT.equals(value)) e.remove("override:"+pkg); else e.putString("override:"+pkg,value);
        e.apply();
    }
    static String choiceFor(Context host,String pkg) {
        if (!enabled(host)) return null;
        String override=override(host,pkg);
        return YLocalePolicy.INHERIT.equals(override) ? new YLocaleManager(host).effectiveChoice() : override;
    }
    /** Worker only. No broadcast, no forced app start at host side, no arbitrary remote writes. */
    public static boolean refresh(Context plugin) {
        YLocaleManager manager=new YLocaleManager(plugin);
        PackageManager pm=plugin.getPackageManager();
        for (String host:YAndroidPluginPolicy.read(plugin).hosts()) {
            if (host.equals(plugin.getPackageName())) continue;
            String authority=host+SUFFIX;
            try {
                ProviderInfo info=pm.resolveContentProvider(authority,0);
                if (info==null || !host.equals(info.packageName) || !info.exported ||
                    pm.checkSignatures(host,plugin.getPackageName())!=PackageManager.SIGNATURE_MATCH) continue;
                Bundle response=plugin.getContentResolver().call(Uri.parse("content://"+authority),METHOD,null,null);
                if (response==null || response.getInt("version")!=1) continue;
                manager.updateHostChoice(response.getBoolean("enabled") ? YLocalePolicy.validate(response.getString("locale"),false) : null);
                return true;
            } catch (RuntimeException ignored) { /* isolated transport or malformed response */ }
        }
        manager.updateHostChoice(null);
        return false;
    }
}
