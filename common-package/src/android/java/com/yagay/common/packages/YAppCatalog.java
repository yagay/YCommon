package com.yagay.common.packages;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Installed-app catalog with bounded enumeration and explicit launch intents. Android 11+
 * package visibility requires host <queries> declarations; no permission is requested here. */
public final class YAppCatalog {
    public record AppInfo(String packageName, String label, String versionName, long versionCode,
                          int uid, boolean system, boolean enabled, boolean launchable) {
        public AppInfo {
            if (packageName == null || !packageName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+"))
                throw new IllegalArgumentException("package name");
            if (label == null) label = "";
            if (versionName == null) versionName = "";
        }
    }

    private final Context app;
    private final PackageManager manager;

    public YAppCatalog(Context context) {
        if (context == null) throw new IllegalArgumentException("context");
        this.app = context.getApplicationContext();
        this.manager = app.getPackageManager();
    }

    public static boolean validPackageName(String packageName) {
        return packageName != null && packageName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
            && packageName.length() <= 255;
    }

    private AppInfo toInfo(PackageInfo info) {
        ApplicationInfo application = info.applicationInfo;
        String label = "";
        try { label = application == null ? "" : application.loadLabel(manager).toString(); }
        catch (RuntimeException ignored) {}
        boolean system = application != null && (application.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        boolean enabled = application == null || application.enabled;
        boolean launchable = manager.getLaunchIntentForPackage(info.packageName) != null;
        long versionCode = android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        int uid = application == null ? -1 : application.uid;
        return new AppInfo(info.packageName, label, info.versionName == null ? "" : info.versionName,
            versionCode, uid, system, enabled, launchable);
    }

    @SuppressWarnings("deprecation")
    public List<AppInfo> apps(boolean includeSystem, int limit) {
        int max = Math.max(1, Math.min(limit <= 0 ? 2000 : limit, 5000));
        List<PackageInfo> packages;
        try { packages = manager.getInstalledPackages(0); }
        catch (RuntimeException unavailable) { return Collections.emptyList(); }
        List<AppInfo> out = new ArrayList<>();
        for (PackageInfo info : packages) {
            if (info == null || info.packageName == null) continue;
            try {
                AppInfo appInfo = toInfo(info);
                if (!includeSystem && appInfo.system()) continue;
                out.add(appInfo);
                if (out.size() >= max) break;
            } catch (RuntimeException ignored) {}
        }
        out.sort(Comparator.comparing(AppInfo::label, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(AppInfo::packageName));
        return Collections.unmodifiableList(out);
    }

    @SuppressWarnings("deprecation")
    public AppInfo app(String packageName) {
        if (!validPackageName(packageName)) throw new IllegalArgumentException("package name");
        try {
            PackageInfo info = manager.getPackageInfo(packageName, 0);
            return toInfo(info);
        } catch (PackageManager.NameNotFoundException missing) {
            return null;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    public boolean isInstalled(String packageName) {
        return app(packageName) != null;
    }

    public Intent launchIntent(String packageName) {
        if (!validPackageName(packageName)) throw new IllegalArgumentException("package name");
        Intent intent = manager.getLaunchIntentForPackage(packageName);
        if (intent == null) return null;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

    public byte[] iconPng(String packageName, int sizePx) throws IOException {
        if (!validPackageName(packageName)) throw new IllegalArgumentException("package name");
        if (sizePx < 16 || sizePx > 512) throw new IllegalArgumentException("icon size");
        try {
            Drawable drawable = manager.getApplicationIcon(packageName);
            Bitmap bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            drawable.setBounds(0, 0, sizePx, sizePx);
            drawable.draw(canvas);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("icon encode failed");
            } finally {
                bitmap.recycle();
            }
            return out.toByteArray();
        } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
            throw new IOException("app icon unavailable", unavailable);
        }
    }
}
