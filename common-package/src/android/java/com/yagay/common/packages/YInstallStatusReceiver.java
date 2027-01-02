package com.yagay.common.packages;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import java.util.concurrent.ConcurrentHashMap;

/** Optional host-declared receiver for PackageInstaller session status callbacks. Declare it in
 * the host manifest with android:exported="false"; no install decision is made here. */
public final class YInstallStatusReceiver extends BroadcastReceiver {
    public interface Listener { void onStatus(int status, String message); }

    private static final ConcurrentHashMap<Long, Listener> LISTENERS = new ConcurrentHashMap<>();

    static void register(long sessionId, Listener listener) {
        if (sessionId < 0 || listener == null) return;
        if (LISTENERS.size() >= 128) throw new IllegalStateException("install listener limit");
        LISTENERS.put(sessionId, listener);
    }

    static void unregister(long sessionId) {
        if (sessionId >= 0) LISTENERS.remove(sessionId);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !YPackageInstaller.ACTION_INSTALL_STATUS.equals(intent.getAction())) return;
        int sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (message == null) message = "";
        if (message.length() > 500) message = message.substring(0, 500);
        Listener listener = LISTENERS.get((long) sessionId);
        if (listener != null) {
            if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) LISTENERS.remove((long) sessionId, listener);
            try { listener.onStatus(status, message); } catch (RuntimeException ignored) {}
        }
    }
}
