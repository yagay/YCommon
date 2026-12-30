package com.yagay.common.sdk.plugin;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import java.util.ArrayList;

/** Bundle encoding for approved read-only rows and enumerated local preferences. */
public final class YManagedPageWire {
    private YManagedPageWire() {}
    public static Bundle write(YManagedPage page) {
        Bundle out = new Bundle();
        out.putInt("version", YManagedPage.VERSION);
        out.putString("id", page.id()); out.putString("title", page.title());
        ArrayList<Bundle> fields = new ArrayList<>();
        for (var field : page.fields()) {
            Bundle item = new Bundle();
            item.putString("id", field.id()); item.putString("label", field.label()); item.putString("value", field.value());
            ArrayList<Bundle> choices = new ArrayList<>();
            for (var choice : field.choices()) {
                Bundle one = new Bundle(); one.putString("id", choice.id()); one.putString("label", choice.label()); choices.add(one);
            }
            item.putParcelableArrayList("choices", choices); fields.add(item);
        }
        out.putParcelableArrayList("fields", fields);
        return out;
    }

    @SuppressWarnings("deprecation")
    public static YManagedPage read(Bundle b) {
        if (b == null || b.getInt("version") != YManagedPage.VERSION) return null;
        try {
            ArrayList<Bundle> rows = b.getParcelableArrayList("fields");
            if (rows == null || rows.size() > YManagedPage.MAX_FIELDS) return null;
            var fields = new ArrayList<YManagedPage.Field>();
            for (Bundle row : rows) {
                ArrayList<Bundle> raw = row.getParcelableArrayList("choices");
                if (raw == null || raw.size() > YManagedPage.MAX_CHOICES) return null;
                var choices = new ArrayList<YManagedPage.Choice>();
                for (Bundle c : raw) choices.add(new YManagedPage.Choice(c.getString("id"), c.getString("label")));
                fields.add(new YManagedPage.Field(row.getString("id"), row.getString("label"), row.getString("value"), choices));
            }
            return new YManagedPage(b.getString("id"), b.getString("title"), fields);
        } catch (RuntimeException invalid) { return null; }
    }

    /** Never wake the provider merely to discover that it is installed. */
    public static boolean available(Context host, String pkg) {
        if (!YPluginProtocol.validPackage(pkg) || host.getPackageName().equals(pkg)) return false;
        try {
            var pm = host.getPackageManager();
            var provider = pm.resolveContentProvider(pkg + YManagedPage.SUFFIX, 0);
            return provider != null && provider.enabled && provider.exported && !provider.grantUriPermissions
                    && pkg.equals(provider.packageName)
                    && pm.checkSignatures(host.getPackageName(), pkg) == PackageManager.SIGNATURE_MATCH;
        } catch (RuntimeException unavailable) { return false; }
    }

    public record Snapshot(YManagedPage page, long installed, long updated, long version) {}

    public static Snapshot fetch(Context host, String pkg, String page) {
        return call(host, pkg, page, YManagedPage.READ, null);
    }
    public static Snapshot edit(Context host, String pkg, Snapshot snapshot, String id, String value) {
        YManagedPage page = snapshot.page();
        for (var field : page.fields()) {
            if (field.id().equals(id) && page.permits(id, field.value(), value)) {
                Bundle args = new Bundle();
                args.putString("field", id); args.putString("expected", field.value()); args.putString("value", value);
                args.putLong("installed", snapshot.installed()); args.putLong("updated", snapshot.updated());
                args.putLong("versionCode", snapshot.version());
                return call(host, pkg, page.id(), YManagedPage.WRITE, args);
            }
        }
        return null;
    }
    private static Snapshot call(Context host, String pkg, String page, String method, Bundle args) {
        if (!YManagedPage.validKey(page) || !available(host, pkg)) return null;
        try {
            var pm = host.getPackageManager();
            var before = pm.getPackageInfo(pkg, 0);
            if (args != null && (args.getLong("installed") != before.firstInstallTime
                    || args.getLong("updated") != before.lastUpdateTime
                    || args.getLong("versionCode") != before.getLongVersionCode())) return null;
            YManagedPage data = read(host.getContentResolver().call(Uri.parse("content://" + pkg + YManagedPage.SUFFIX),
                    method, page, args));
            var after = pm.getPackageInfo(pkg, 0);
            return data != null && page.equals(data.id()) && before.firstInstallTime == after.firstInstallTime
                    && before.lastUpdateTime == after.lastUpdateTime && before.getLongVersionCode() == after.getLongVersionCode()
                    && available(host, pkg) ? new Snapshot(data, after.firstInstallTime, after.lastUpdateTime, after.getLongVersionCode()) : null;
        } catch (RuntimeException | PackageManager.NameNotFoundException unavailable) { return null; }
    }
}
