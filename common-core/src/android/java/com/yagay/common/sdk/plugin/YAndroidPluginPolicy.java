package com.yagay.common.sdk.plugin;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import java.util.*;

/** Reads immutable application declarations; no package scanning beyond the plugin entry query. */
public final class YAndroidPluginPolicy {
    private YAndroidPluginPolicy() {}

    public static YPluginIntegrationPolicy read(Context context) {
        try {
            Bundle b = context.getPackageManager().getApplicationInfo(
                context.getPackageName(), PackageManager.GET_META_DATA).metaData;
            if (b == null) return YPluginIntegrationPolicy.legacy(context.getPackageName());
            var legacy = YPluginIntegrationPolicy.legacy(context.getPackageName());
            List<String> hosts=b.containsKey(YPluginIntegrationPolicy.HOSTS_METADATA)
                ? YPluginIntegrationPolicy.parsePackages(b.getString(YPluginIntegrationPolicy.HOSTS_METADATA, ""))
                : b.getBoolean(YPluginIntegrationPolicy.AUTO_HOST_METADATA,false)?Collections.emptyList():legacy.hosts();
            if(hosts.isEmpty()&&b.getBoolean(YPluginIntegrationPolicy.AUTO_HOST_METADATA,false))
                hosts=discoverManagers(context);
            return new YPluginIntegrationPolicy(hosts,
                YPluginIntegrationPolicy.parsePackages(b.getString(YPluginIntegrationPolicy.PEERS_METADATA, "")),
                b.getBoolean(YPluginIntegrationPolicy.LOCALE_HOST_METADATA, legacy.localeHost()));
        } catch (PackageManager.NameNotFoundException | RuntimeException invalid) {
            return YPluginIntegrationPolicy.standalone(); // fail closed
        }
    }

    /** Generic, opt-in manager discovery. Explicit hosts take priority; ambiguous automatic
     * managers fail closed rather than silently selecting one. No external code is loaded. */
    public static List<String> discoverManagers(Context context){
        PackageManager pm=context.getPackageManager();
        Set<String> found=new TreeSet<>();
        for(var result:pm.queryIntentActivities(new Intent(YPluginProtocol.MANAGER_ENTRY),PackageManager.GET_META_DATA)){
            var a=result.activityInfo;
            if(a==null||!a.enabled||!a.exported||a.applicationInfo==null||!a.applicationInfo.enabled||
                a.packageName.equals(context.getPackageName())||a.metaData==null||
                a.metaData.getInt(YPluginProtocol.MANAGER_PROTOCOL,0)!=YPluginProtocol.VERSION||
                pm.checkSignatures(context.getPackageName(),a.packageName)!=PackageManager.SIGNATURE_MATCH)continue;
            found.add(a.packageName);
            if(found.size()>1)return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<>(found));
    }

    /** Candidate list for the explicit user-operated consent screen. Does not authorize anyone. */
    public static List<String> visiblePeers(Context context) {
        var policy = read(context);
        Set<String> candidates = new LinkedHashSet<>(policy.hosts());
        candidates.addAll(policy.peers());
        PackageManager pm = context.getPackageManager();
        for (var entry : pm.queryIntentActivities(new Intent(YPluginProtocol.ENTRY), 0)) {
            if (candidates.size() >= 128) break;
            if (entry.activityInfo != null && entry.activityInfo.enabled && entry.activityInfo.exported &&
                YPluginProtocol.validPackage(entry.activityInfo.packageName))
                candidates.add(entry.activityInfo.packageName);
        }
        candidates.addAll(YPluginEventProvider.allowedPeers(context)); // retain previously granted peers for revocation
        candidates.remove(context.getPackageName());
        List<String> out = new ArrayList<>();
        for (String pkg : candidates) {
            if (pm.checkSignatures(pkg, context.getPackageName()) == PackageManager.SIGNATURE_MATCH ||
                YPluginEventProvider.peerAllowed(context, pkg)) out.add(pkg);
        }
        return Collections.unmodifiableList(out);
    }
}
