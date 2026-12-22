package com.yagay.common.sdk.plugin;

import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;

/** Optional signature-checked, read-only status bridge. No configuration, commands, logs or credentials. */
public final class YPluginStatusProvider extends ContentProvider {
    private static final String PREFS = "ycommon_plugin_status_v1";
    /** App owner publishes only actual observations; do not publish READY merely on registration. */
    public static void publish(Context context, YPluginProtocol.Status status) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("runtime",status.runtime().name()).putLong("observedAt",status.observedAtMillis())
            .putInt("registered",status.registeredHooks()).putInt("observed",status.observedHooks())
            .putInt("errors",status.errors()).apply();
    }
    /** Caller owns the app process and decides when to persist; never write preferences on every Hook callback. */
    public static void publish(Context context,YPluginStatusTracker tracker) {
        publish(context,tracker.snapshot());
    }
    /** Explicit worker-only publication for an app-owned process, not an injected external process. */
    public static void publishProcess(Context context,YPluginStatusTracker tracker)throws java.io.IOException {
        String process=android.app.Application.getProcessName(),pkg=context.getPackageName();
        if(!process.equals(pkg)&&!process.startsWith(pkg+":"))throw new SecurityException("not an app-owned process");
        YProcessStatusJournal.publish(context.getFilesDir().toPath(),process,tracker.snapshot(),System.currentTimeMillis());
    }
    @Override public boolean onCreate() { return true; }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        Context context = getContext();
        String caller = getCallingPackage();
        if (context == null || !YAndroidPluginPolicy.read(context).acceptsHost(caller)
                || context.getPackageManager().checkSignatures(Binder.getCallingUid(), Process.myUid()) != PackageManager.SIGNATURE_MATCH)
            throw new SecurityException("unauthorized plugin status caller");
        if(YPluginProtocol.GET_SDK_STATUS.equals(method)&&arg==null&&extras==null){
            Bundle result=new Bundle();result.putInt("protocol",YPluginProtocol.VERSION);
            try{
                var d=com.yagay.common.sdk.YCommonAndroid.get().diagnostics();
                result.putString("sdkState",d.state().name());result.putLong("revision",d.revision());
                result.putInt("modules",d.modules().size());result.putString("logState",String.valueOf(d.logState()));
            }catch(RuntimeException|LinkageError unavailable){result.putString("sdkState","UNKNOWN");}
            return result;
        }
        if(YPluginProtocol.GET_PROCESS_STATUS.equals(method)&&arg==null&&extras==null){
            Bundle result=new Bundle();result.putInt("protocol",YPluginProtocol.VERSION);
            try{
                var summary=YProcessStatusJournal.read(context.getFilesDir().toPath(),System.currentTimeMillis(),YProcessStatusJournal.DEFAULT_FRESHNESS_MILLIS);
                var status=summary.aggregate();
                result.putString("runtime",status.runtime().name());result.putLong("observedAt",status.observedAtMillis());
                result.putInt("registered",status.registeredHooks());result.putInt("observed",status.observedHooks());result.putInt("errors",status.errors());
                result.putInt("recent",summary.recent());result.putInt("expired",summary.expired());result.putInt("unreadable",summary.unreadable());result.putBoolean("truncated",summary.truncated());
            }catch(java.io.IOException|RuntimeException unavailable){result.putString("runtime","UNKNOWN");result.putBoolean("truncated",true);}
            return result;
        }
        if (!YPluginProtocol.GET_STATUS.equals(method) || arg != null || extras != null)
            throw new IllegalArgumentException("unsupported call");
        var p = context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        Bundle result = new Bundle();
        result.putInt("protocol",YPluginProtocol.VERSION);
        result.putString("runtime",p.getString("runtime","UNKNOWN"));
        result.putLong("observedAt",p.getLong("observedAt",0));
        result.putInt("registered",p.getInt("registered",0));
        result.putInt("observed",p.getInt("observed",0));
        result.putInt("errors",p.getInt("errors",0));
        return result;
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sortOrder) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri,ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri,String selection,String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args) { throw new UnsupportedOperationException(); }
}
