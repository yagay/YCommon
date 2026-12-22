package com.yagay.common.sdk.plugin;

import android.app.Application;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

/** Non-exported bootstrap in the app default process, defers until Application.onCreate has run. */
public final class YPluginRuntimeProvider extends ContentProvider {
    @Override public boolean onCreate(){
        Context c=getContext();
        if(c!=null&&Build.VERSION.SDK_INT>=29)new Handler(Looper.getMainLooper()).post(()->{
            Context app=c.getApplicationContext();
            if(app instanceof Application)YPluginRuntime.start((Application)app);
        });
        return true;
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    @Override public String getType(Uri u){return null;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
