package com.yagay.common.sdk.locale;

import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.common.sdk.plugin.YAndroidPluginPolicy;

/** Install only in the explicitly configured locale host; caller can read its own language policy, not others' settings. */
public final class YLocaleHostProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public Bundle call(String method,String arg,Bundle extras) {
        Context c=getContext();
        String caller=getCallingPackage();
        if (c==null || !YAndroidPluginPolicy.read(c).localeHost() || !YPluginProtocol.validPackage(caller)
            || c.getPackageManager().checkSignatures(Binder.getCallingUid(),android.os.Process.myUid())!=PackageManager.SIGNATURE_MATCH)
            throw new SecurityException("unauthorized locale caller");
        if (!YLocaleBridge.METHOD.equals(method) || arg!=null || extras!=null) throw new IllegalArgumentException("unsupported call");
        String choice=YLocaleBridge.choiceFor(c,caller);
        Bundle result=new Bundle();
        result.putInt("version",1); result.putBoolean("enabled",choice!=null);
        if (choice!=null) result.putString("locale",choice);
        return result;
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
}
