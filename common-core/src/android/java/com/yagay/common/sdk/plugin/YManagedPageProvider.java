package com.yagay.common.sdk.plugin;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;

/** Opt-in base class. App owns records; this endpoint never accepts Intents, arbitrary keys or shell. */
public abstract class YManagedPageProvider extends ContentProvider {
    protected abstract boolean acceptsManager(String packageName);
    protected abstract YManagedPage readPage(String page);
    protected boolean writeChoice(String page, String field, String expected, String value) { return false; }
    @Override public final boolean onCreate() { return true; }
    @Override public final synchronized Bundle call(String method, String page, Bundle args) {
        var context = getContext();
        String caller = getCallingPackage();
        if (context == null || caller == null || !acceptsManager(caller)
                || context.getPackageManager().checkSignatures(Binder.getCallingUid(), android.os.Process.myUid())
                    != PackageManager.SIGNATURE_MATCH) throw new SecurityException("Unapproved manager");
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
    @Override public final Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    @Override public final String getType(Uri u){return null;}
    @Override public final Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public final int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public final int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
