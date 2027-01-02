package com.yagay.common.packages;

import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** PackageInstaller session helper. Requires REQUEST_INSTALL_PACKAGES and user-granted
 * "install unknown apps"; the system always shows the final install confirmation. Call on a
 * worker thread. Host manifest should declare YInstallStatusReceiver for status callbacks. */
public final class YPackageInstaller {
    public static final String ACTION_INSTALL_STATUS = "com.yagay.common.action.PACKAGE_INSTALL_STATUS";

    public enum Status { SUBMITTED, DENIED, FAILED, INVALID }

    public record Result(long sessionId, Status status, String message) {
        public Result {
            if (status == null) throw new IllegalArgumentException("status");
            if (message == null) message = "";
        }
        public boolean submitted() { return status == Status.SUBMITTED; }
    }

    private YPackageInstaller() {}

    public static boolean canRequestPackageInstalls(Context context) {
        if (context == null) return false;
        try {
            return context.getApplicationContext().getPackageManager().canRequestPackageInstalls();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public static Intent unknownSourcesSettingsIntent(Context context) {
        if (context == null) throw new IllegalArgumentException("context");
        return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:" + context.getApplicationContext().getPackageName()));
    }

    public static Intent installIntent(Uri apkUri, String mimeType) {
        if (apkUri == null) throw new IllegalArgumentException("APK URI");
        return new Intent(Intent.ACTION_VIEW)
            .setDataAndType(apkUri, mimeType == null || mimeType.trim().isEmpty()
                ? "application/vnd.android.package-archive" : mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static Intent uninstallIntent(Context context, String packageName) {
        if (context == null || !YAppCatalog.validPackageName(packageName))
            throw new IllegalArgumentException("package name");
        return new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static Result install(Context context, File apk, YInstallStatusReceiver.Listener listener) {
        return install(context, apk, null, listener);
    }

    public static Result install(Context context, File apk, YApkVerifier.Expected expected,
                                 YInstallStatusReceiver.Listener listener) {
        if (context == null || apk == null) throw new IllegalArgumentException("arguments");
        if (!apk.isFile() || apk.length() <= 0 || apk.length() > 2L * 1024 * 1024 * 1024)
            return new Result(-1, Status.INVALID, "invalid apk");
        if (expected != null) {
            YApkVerifier.Result verified = YApkVerifier.verify(context, apk, expected);
            if (!verified.valid()) return new Result(-1, Status.INVALID, verified.reason());
        }
        Context app = context.getApplicationContext();
        if (!canRequestPackageInstalls(app)) return new Result(-1, Status.DENIED, "unknown_sources");
        PackageInstaller installer = app.getPackageManager().getPackageInstaller();
        if (installer == null) return new Result(-1, Status.FAILED, "installer_unavailable");
        PackageInstaller.Session session = null;
        int sessionId = -1;
        boolean committed = false;
        try {
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setSize(apk.length());
            sessionId = installer.createSession(params);
            session = installer.openSession(sessionId);
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                session.fsync(out);
            }
            if (listener != null) YInstallStatusReceiver.register(sessionId, listener);
            Intent status = new Intent(app, YInstallStatusReceiver.class).setAction(ACTION_INSTALL_STATUS);
            int flags = PendingIntentFlags.mutable();
            IntentSender sender = android.app.PendingIntent.getBroadcast(app, sessionId, status, flags).getIntentSender();
            session.commit(sender);
            committed = true;
            session.close();
            session = null;
            return new Result(sessionId, Status.SUBMITTED, "");
        } catch (SecurityException denied) {
            YInstallStatusReceiver.unregister(sessionId);
            if (session != null && !committed) try { session.abandon(); } catch (RuntimeException ignored) {}
            return new Result(sessionId, Status.DENIED, "install_denied");
        } catch (IOException | RuntimeException failed) {
            YInstallStatusReceiver.unregister(sessionId);
            if (session != null && !committed) try { session.abandon(); } catch (RuntimeException ignored) {}
            return new Result(sessionId, Status.FAILED, failed.getClass().getSimpleName());
        } finally {
            if (session != null) try { session.close(); } catch (RuntimeException ignored) {}
        }
    }

    private static final class PendingIntentFlags {
        static int mutable() {
            int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
            if (android.os.Build.VERSION.SDK_INT >= 31) flags |= android.app.PendingIntent.FLAG_MUTABLE;
            return flags;
        }
    }
}
