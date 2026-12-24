package com.yagay.common.sdk.plugin;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.content.Intent;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;

/** Opt-in base class. App owns records; this endpoint never accepts Intents, arbitrary keys or shell. */
public abstract class YManagedPageProvider extends ContentProvider {
    protected abstract boolean acceptsManager(String packageName);
    protected abstract YManagedPage readPage(String page);
    protected boolean writeChoice(String page, String field, String expected, String value) { return false; }
    /** Override only on a separate, non-exported provider whose exact settings URI is grantable. */
    protected boolean userGrantEndpoint() { return false; }

    @Override public final boolean onCreate() { return true; }
    @Override public final synchronized Bundle call(String method, String page, Bundle args) {
        var context = getContext();
        String caller = getCallingPackage();
        if (userGrantEndpoint() || context == null || caller == null || !acceptsManager(caller)
                || context.getPackageManager().checkSignatures(Binder.getCallingUid(), android.os.Process.myUid())
                    != PackageManager.SIGNATURE_MATCH) throw new SecurityException("Unapproved manager");
        return dispatch(method, page, args);
    }

    private Bundle dispatch(String method, String page, Bundle args) {
        var context = getContext();
        if (context == null) return null;
        boolean read = YManagedPage.READ.equals(method), write = YManagedPage.WRITE.equals(method);
        if (!YManagedPage.validKey(page) || (!read && !write) || (read && args != null)
                || (write && (args == null || args.size() != 6))) return null;
        long identity = Binder.clearCallingIdentity();
        try {
            if (write) {
                var self = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
                if (args.getLong("installed") != self.firstInstallTime || args.getLong("updated") != self.lastUpdateTime
                        || args.getLong("versionCode") != self.getLongVersionCode()) return null;
            }
            var current = readPage(page);
            if (current == null || !page.equals(current.id())) return null;
            if (read) return YManagedPageWire.write(current);
            String field = args.getString("field"), expected = args.getString("expected"), value = args.getString("value");
            if (!YManagedPage.validKey(field) || !YManagedPage.validKey(value)
                    || expected == null || expected.length() > 256 || !current.permits(field, expected, value)
                    || !writeChoice(page, field, expected, value)) return null;
            var fresh = readPage(page);
            return fresh != null && current.id().equals(fresh.id()) ? YManagedPageWire.write(fresh) : null;
        } catch (PackageManager.NameNotFoundException unavailable) { return null; }
        finally { Binder.restoreCallingIdentity(identity); }
    }
    private void requireSettingsGrant(Uri uri, int access) {
        var context = getContext();
        String caller = getCallingPackage();
        if (!userGrantEndpoint() || context == null || caller == null || !acceptsManager(caller)
                || !YManagedPageGrant.settingsUri(context.getPackageName()).equals(uri)
                || context.checkUriPermission(uri, Binder.getCallingPid(), Binder.getCallingUid(), access)
                   != PackageManager.PERMISSION_GRANTED) throw new SecurityException("Settings access not granted");
    }

    @Override public final synchronized Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort) {
        requireSettingsGrant(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (projection != null || selection != null || args != null || sort != null) return null;
        Bundle data = dispatch(YManagedPage.READ, "settings", null);
        if (data == null) return null;
        MatrixCursor cursor = new MatrixCursor(new String[]{"managed"}, 1);
        cursor.addRow(new Object[]{1});
        cursor.setExtras(data);
        return cursor;
    }
    @Override public final String getType(Uri u){return null;}
    @Override public final Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public final synchronized int update(Uri uri,ContentValues values,String selection,String[] args) {
        requireSettingsGrant(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if (selection != null || args != null || values == null || values.size() != 6) return 0;
        Bundle input = new Bundle();
        for (String key : new String[]{"installed", "updated", "versionCode"}) {
            if (!(values.get(key) instanceof Long value)) return 0;
            input.putLong(key, value);
        }
        for (String key : new String[]{"field", "expected", "value"}) {
            if (!(values.get(key) instanceof String value)) return 0;
            input.putString(key, value);
        }
        return dispatch(YManagedPage.WRITE, "settings", input) == null ? 0 : 1;
    }
    @Override public final int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
