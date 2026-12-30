package com.yagay.common.services.hosted;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Debug;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** Device/app/process/clipboard/network/notification helpers gated by hosted capabilities. */
public final class YHostedDeviceService {
    public record AppInfo(String packageName, String label, String versionName, long versionCode,
                          boolean system, boolean enabled, boolean launchable) {}
    public record ProcessInfo(String processName, String packageName, int pid, int importance, long rssBytes) {}
    public record NetworkSnapshot(boolean connected, boolean wifi, boolean cellular, boolean ethernet,
                                  boolean metered, boolean vpn, String ssid, String ipv4, String ipv6,
                                  int signalLevel, String dns) {}

    private final Context app;
    private final Predicate<String> gate;

    YHostedDeviceService(Context context, Predicate<String> gate) {
        this.app = context.getApplicationContext();
        this.gate = gate == null ? capability -> true : gate;
    }

    private void require(String capability) {
        if (!gate.test(capability)) throw new SecurityException("Hosted capability denied: " + capability);
    }

    public List<AppInfo> apps(boolean includeSystem) {
        require("package_query");
        PackageManager pm = app.getPackageManager();
        List<ApplicationInfo> installed;
        try { installed = pm.getInstalledApplications(PackageManager.GET_META_DATA); }
        catch (RuntimeException denied) { return Collections.emptyList(); }
        List<AppInfo> result = new ArrayList<>();
        for (ApplicationInfo info : installed) {
            boolean system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (system && !includeSystem) continue;
            String versionName = "";
            long versionCode = 0;
            try {
                var pkg = pm.getPackageInfo(info.packageName, 0);
                versionName = pkg.versionName == null ? "" : pkg.versionName;
                versionCode = Build.VERSION.SDK_INT >= 28 ? pkg.getLongVersionCode() : pkg.versionCode;
            } catch (PackageManager.NameNotFoundException ignored) {}
            boolean enabled = info.enabled;
            boolean launchable = pm.getLaunchIntentForPackage(info.packageName) != null;
            result.add(new AppInfo(info.packageName, String.valueOf(pm.getApplicationLabel(info)), versionName,
                    versionCode, system, enabled, launchable));
        }
        result.sort(Comparator.comparing(AppInfo::label, String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(result);
    }

    public Bitmap icon(String packageName, int sizePx) {
        require("package_query");
        int size = Math.max(16, Math.min(sizePx <= 0 ? 96 : sizePx, 512));
        try {
            Drawable drawable = app.getPackageManager().getApplicationIcon(packageName);
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            drawable.setBounds(0, 0, size, size);
            drawable.draw(canvas);
            return bitmap;
        } catch (PackageManager.NameNotFoundException | RuntimeException missing) {
            return null;
        }
    }

    public Intent launchIntent(String packageName) {
        require("package_query");
        return app.getPackageManager().getLaunchIntentForPackage(packageName);
    }

    public Intent appDetailsIntent(String packageName) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName));
    }

    /**
     * Returns processes visible to the host. Android 5+ restricts this to the caller's own
     * processes for normal apps; use Shizuku/root extensions for broader inspection.
     */
    public List<ProcessInfo> processes() {
        require("package_query");
        ActivityManager manager = app.getSystemService(ActivityManager.class);
        if (manager == null) return Collections.emptyList();
        List<ActivityManager.RunningAppProcessInfo> running;
        try { running = manager.getRunningAppProcesses(); }
        catch (RuntimeException denied) { return Collections.emptyList(); }
        if (running == null) return Collections.emptyList();
        int[] pids = new int[running.size()];
        for (int i = 0; i < running.size(); i++) pids[i] = running.get(i).pid;
        Debug.MemoryInfo[] memory = new Debug.MemoryInfo[0];
        try { memory = manager.getProcessMemoryInfo(pids); } catch (RuntimeException ignored) {}
        List<ProcessInfo> result = new ArrayList<>();
        for (int i = 0; i < running.size(); i++) {
            ActivityManager.RunningAppProcessInfo info = running.get(i);
            long rss = i < memory.length ? memory[i].getTotalPss() * 1024L : 0L;
            String pkg = info.processName.contains(":") ? info.processName.substring(0, info.processName.indexOf(':')) : info.processName;
            result.add(new ProcessInfo(info.processName, pkg, info.pid, info.importance, rss));
        }
        result.sort(Comparator.comparingLong(ProcessInfo::rssBytes).reversed());
        return Collections.unmodifiableList(result);
    }

    /** Best-effort kill; modern Android only allows stopping background processes of other apps in limited cases. */
    public boolean killBackgroundProcess(String packageName) {
        require("package_query");
        ActivityManager manager = app.getSystemService(ActivityManager.class);
        if (manager == null) return false;
        try { manager.killBackgroundProcesses(packageName); return true; }
        catch (SecurityException denied) { return false; }
    }

    public String readClipboard() {
        require("clipboard");
        ClipboardManager clipboard = app.getSystemService(ClipboardManager.class);
        if (clipboard == null || !clipboard.hasPrimaryClip()) return "";
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return "";
        CharSequence text = clip.getItemAt(0).coerceToText(app);
        return text == null ? "" : text.toString();
    }

    public boolean writeClipboard(String label, String text) {
        require("clipboard");
        ClipboardManager clipboard = app.getSystemService(ClipboardManager.class);
        if (clipboard == null) return false;
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText(label == null ? "YCommon" : label, text == null ? "" : text));
            return true;
        } catch (RuntimeException denied) { return false; }
    }

    /**
     * Reads active network state. SSID is only populated when the host holds location permission
     * and the platform exposes it; otherwise it is empty.
     */
    public NetworkSnapshot network() {
        require("network_state");
        ConnectivityManager manager = app.getSystemService(ConnectivityManager.class);
        boolean connected = false, wifi = false, cellular = false, ethernet = false, metered = false, vpn = false;
        String ipv4 = "", ipv6 = "", dns = "";
        int signal = 0;
        if (manager != null) {
            Network active = manager.getActiveNetwork();
            if (active != null) {
                NetworkCapabilities caps = manager.getNetworkCapabilities(active);
                if (caps != null) {
                    connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
                    wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                    cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                    ethernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
                    vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                    metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
                }
                LinkProperties links = manager.getLinkProperties(active);
                if (links != null) {
                    if (links.getLinkAddresses() != null) {
                        for (var address : links.getLinkAddresses()) {
                            String host = address.getAddress().getHostAddress();
                            if (host == null) continue;
                            if (host.contains(":")) { if (ipv6.isEmpty()) ipv6 = host; }
                            else if (ipv4.isEmpty()) ipv4 = host;
                        }
                    }
                    if (links.getDnsServers() != null) {
                        StringBuilder servers = new StringBuilder();
                        for (var server : links.getDnsServers()) {
                            if (servers.length() > 0) servers.append(", ");
                            servers.append(server.getHostAddress());
                        }
                        dns = servers.toString();
                    }
                }
            }
        }
        String ssid = "";
        if (wifi) {
            WifiInfo info = null;
            try {
                if (Build.VERSION.SDK_INT >= 29 && manager != null) {
                    Network active = manager.getActiveNetwork();
                    NetworkCapabilities caps = active == null ? null : manager.getNetworkCapabilities(active);
                    Object transport = caps == null ? null : caps.getTransportInfo();
                    if (transport instanceof WifiInfo) info = (WifiInfo) transport;
                }
                if (info == null && Build.VERSION.SDK_INT < 29) info = legacyWifiInfo();
            } catch (RuntimeException denied) {}
            if (info != null) {
                try {
                    String raw = info.getSSID();
                    if (raw != null && !raw.equals("<unknown ssid>")) ssid = raw.startsWith("\"") && raw.endsWith("\"") && raw.length() > 1
                            ? raw.substring(1, raw.length() - 1) : raw;
                    signal = WifiManager.calculateSignalLevel(info.getRssi(), 5);
                } catch (RuntimeException denied) {}
            }
        } else if (cellular) {
            TelephonyManager telephony = app.getSystemService(TelephonyManager.class);
            if (telephony != null) {
                try { signal = telephony.getSignalStrength() == null ? 0 : Math.max(0, Math.min(4, telephony.getSignalStrength().getLevel())); }
                catch (RuntimeException denied) {}
            }
        }
        return new NetworkSnapshot(connected, wifi, cellular, ethernet, metered, vpn, ssid, ipv4, ipv6, signal, dns);
    }

    @SuppressWarnings("deprecation")
    private WifiInfo legacyWifiInfo() {
        WifiManager wifiManager = (WifiManager) app.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        return wifiManager == null ? null : wifiManager.getConnectionInfo();
    }

    private NotificationManager notifications() {
        require("post_notifications");
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        if (manager == null) throw new IllegalStateException("notification manager unavailable");
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel("ycommon_hosted", "YCommon", NotificationManager.IMPORTANCE_LOW);
            manager.createNotificationChannel(channel);
        }
        return manager;
    }

    public boolean notifyProgress(int id, String title, String text, int progress, int max) {
        try {
            NotificationManager manager = notifications();
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(app, "ycommon_hosted") : new Notification.Builder(app);
            builder.setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle(title == null ? "" : title)
                    .setContentText(text == null ? "" : text)
                    .setOngoing(max > 0 && progress < max);
            if (max > 0) builder.setProgress(max, Math.max(0, Math.min(progress, max)), false);
            manager.notify(id, builder.build());
            return true;
        } catch (RuntimeException denied) { return false; }
    }

    public void cancelNotification(int id) {
        try {
            NotificationManager manager = app.getSystemService(NotificationManager.class);
            if (manager != null) manager.cancel(id);
        } catch (RuntimeException ignored) {}
    }

    public boolean canRequestPackageInstalls() {
        if (Build.VERSION.SDK_INT < 26) return true;
        return app.getPackageManager().canRequestPackageInstalls();
    }

    public Intent installIntent(Uri apkUri) {
        require("install_packages");
        return new Intent(Intent.ACTION_VIEW)
                .setDataAndType(apkUri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public Intent installPermissionSettings() {
        return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + app.getPackageName()));
    }

    public Intent notificationSettings() {
        return new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, app.getPackageName());
    }

    public Intent wifiSettings() {
        return new Intent(Settings.ACTION_WIFI_SETTINGS);
    }
}
