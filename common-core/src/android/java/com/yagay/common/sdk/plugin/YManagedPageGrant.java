package com.yagay.common.sdk.plugin;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

/** One URI, granted by Android after user consent; no directory or arbitrary RPC surface. */
public final class YManagedPageGrant {
    public static final String SUFFIX = ".ycommon.managed-consent";
    public static final int ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

    private YManagedPageGrant() {}

    public static Uri settingsUri(String packageName) {
        if (!YPluginProtocol.validPackage(packageName)) throw new IllegalArgumentException("Package");
        return Uri.parse("content://" + packageName + SUFFIX + "/settings");
    }

    public static boolean hasAccess(Context host, String pkg) {
        if (!YPluginProtocol.validPackage(pkg) || host.getPackageName().equals(pkg)) return false;
        try {
            var provider = host.getPackageManager().resolveContentProvider(pkg + SUFFIX, 0);
            if (provider == null || !pkg.equals(provider.packageName) || !provider.enabled || provider.exported) return false;
            Uri uri = settingsUri(pkg);
            for (var grant : host.getContentResolver().getPersistedUriPermissions()) {
                if (uri.equals(grant.getUri()) && grant.isReadPermission() && grant.isWritePermission()) return true;
            }
        } catch (RuntimeException unavailable) { return false; }
        return false;
    }

    public static boolean accept(Context host, String pkg, Intent result) {
        if (result == null || !YPluginProtocol.validPackage(pkg) || host.getPackageName().equals(pkg)) return false;
        Uri uri = settingsUri(pkg);
        if (!uri.equals(result.getData()) || (result.getFlags() & ACCESS) != ACCESS) return false;
        try {
            var provider = host.getPackageManager().resolveContentProvider(pkg + SUFFIX, 0);
            if (provider == null || !pkg.equals(provider.packageName) || !provider.enabled || provider.exported) return false;
            host.getContentResolver().takePersistableUriPermission(uri, ACCESS);
            return hasAccess(host, pkg);
        } catch (RuntimeException denied) { return false; }
    }

    public static YManagedPageWire.Snapshot fetch(Context host, String pkg) {
        if (!hasAccess(host, pkg)) return null;
        try {
            var before = host.getPackageManager().getPackageInfo(pkg, 0);
            try (var cursor = host.getContentResolver().query(settingsUri(pkg), null, null, null, null)) {
                if (cursor == null || !cursor.moveToFirst()) return null;
                var page = YManagedPageWire.read(cursor.getExtras());
                var after = host.getPackageManager().getPackageInfo(pkg, 0);
                if (page == null || !"settings".equals(page.id()) || !sameRevision(before, after)
                        || !hasAccess(host, pkg)) return null;
                return new YManagedPageWire.Snapshot(page, after.firstInstallTime,
                        after.lastUpdateTime, after.getLongVersionCode());
            }
        } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) { return null; }
    }

    public static YManagedPageWire.Snapshot edit(Context host, String pkg, YManagedPageWire.Snapshot snapshot,
                                                 String field, String value) {
        if (snapshot == null || !"settings".equals(snapshot.page().id()) || !hasAccess(host, pkg)) return null;
        try {
            for (var row : snapshot.page().fields()) {
                if (!row.id().equals(field) || !snapshot.page().permits(field, row.value(), value)) continue;
                ContentValues update = new ContentValues(6);
                update.put("installed", snapshot.installed());
                update.put("updated", snapshot.updated());
                update.put("versionCode", snapshot.version());
                update.put("field", field);
                update.put("expected", row.value());
                update.put("value", value);
                return host.getContentResolver().update(settingsUri(pkg), update, null, null) == 1
                        ? fetch(host, pkg) : null;
            }
        } catch (RuntimeException unavailable) { return null; }
        return null;
    }

    private static boolean sameRevision(PackageInfo a, PackageInfo b) {
        return a.firstInstallTime == b.firstInstallTime && a.lastUpdateTime == b.lastUpdateTime
                && a.getLongVersionCode() == b.getLongVersionCode();
    }
}
