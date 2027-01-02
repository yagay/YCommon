package com.yagay.common.sdk.config;

import android.app.Application;
import android.content.Context;
import android.os.FileObserver;
import java.io.*;
import java.util.Map;
import java.util.function.Consumer;

/** One main-process writer and read-only secondary-process replicas, using private application storage. */
public final class YAndroidConfig {
    private YAndroidConfig(){}
    private record Owned(YConfigStore store,Map<String,?> schema){}
    private static final java.util.Map<String,Owned> WRITERS=new java.util.HashMap<>();
    private static File file(Context context,String id){
        if(id==null||!id.matches("[a-z][a-z0-9_.-]{0,63}")||id.contains(".."))throw new IllegalArgumentException("config ID");
        String process=Application.getProcessName(),pkg=context.getPackageName();
        if(!process.equals(pkg)&&!process.startsWith(pkg+":"))throw new SecurityException("not app process");
        return new File(context.getFilesDir(),"ycommon/config/"+id+".bin");
    }
    /** Construct one writer per ID in the main application process. */
    public static synchronized YConfigStore writer(Context context,String id,Map<String,?> defaults)throws IOException{
        if(!Application.getProcessName().equals(context.getPackageName()))throw new SecurityException("main-process writer required");
        File path=file(context,id);String key=path.getAbsolutePath();
        Owned existing=WRITERS.get(key);
        if(existing!=null){if(!existing.schema().equals(defaults))throw new IllegalArgumentException("writer schema mismatch");return existing.store();}
        if(WRITERS.size()>=64)throw new IllegalStateException("writer limit");
        YConfigStore store=new YConfigStore(path,defaults);
        WRITERS.put(key,new Owned(store,java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(defaults))));
        return store;
    }
    /** The host retires this writer whenever the owning plugin generation stops. */
    public static YConfigStore hostedWriter(Context context,String id,Map<String,?> defaults)throws IOException{
        if(!Application.getProcessName().equals(context.getPackageName()))throw new SecurityException("main-process writer required");
        if(id==null||!id.startsWith("hosted."))throw new IllegalArgumentException("hosted config ID");
        return new YConfigStore(file(context,id),defaults,true);
    }

    private static File versionedFile(Context context,String id){
        // Reuse authorization and ID validation, but a separate directory prevents
        // an old library or an ordinary legacy ID from touching a versioned journal.
        File legacy=file(context,id);
        return new File(context.getFilesDir(),"ycommon/config-versioned/"+legacy.getName());
    }
    /** Opt-in versioned owner. Reopen with the target schema after upgrade/rollback.
     * Only the main-process owner writes; store-level CAS protects cooperating instances. */
    public static YConfigStore versionedWriter(Context context,String id,YConfigStore.Schema schema)throws IOException{
        if(!Application.getProcessName().equals(context.getPackageName()))throw new SecurityException("main-process writer required");
        return YConfigStore.openVersioned(versionedFile(context,id),schema);
    }
    public static YConfigReplica versionedReplica(Context context,String id,YConfigStore.Schema schema,long expectedEpoch,
            long intervalMillis,YConfigReplica.Applier apply,Consumer<YConfigReplica.Status> observer){
        return YConfigReplica.versioned(versionedFile(context,id),schema,expectedEpoch,intervalMillis,apply,observer);
    }
    public static YConfigReplica replica(Context context,String id,Map<String,?> defaults,long intervalMillis,
            YConfigReplica.Applier apply,Consumer<YConfigReplica.Status> observer){
        return new YConfigReplica(file(context,id),defaults,intervalMillis,apply,observer);
    }
    /** Optional coalesced directory notifications plus polling. Only watches this application's
     * private configuration directory. Close the owner when its process/component stops. */
    public static final class WatchedReplica implements AutoCloseable {
        private final YConfigReplica replica;
        private final FileObserver observer;
        private WatchedReplica(YConfigReplica replica,File config){
            this.replica=replica;
            observer=new FileObserver(config.getParentFile(),FileObserver.MOVED_TO|FileObserver.CLOSE_WRITE|FileObserver.DELETE|FileObserver.CREATE){
                @Override public void onEvent(int event,String path){
                    if(config.getName().equals(path))replica.signalRefresh();
                }
            };
            try{observer.startWatching();replica.signalRefresh();}
            catch(RuntimeException|LinkageError failure){replica.close();throw failure;}
        }
        public YConfigReplica.Status status(){return replica.status();}
        public boolean signalRefresh(){return replica.signalRefresh();}
        @Override public void close(){try{observer.stopWatching();}finally{replica.close();}}
    }
    public static WatchedReplica watchedReplica(Context context,String id,Map<String,?> defaults,long intervalMillis,
            YConfigReplica.Applier apply,Consumer<YConfigReplica.Status> observer)throws IOException{
        File path=file(context,id);
        if(!path.getParentFile().isDirectory()&&!path.getParentFile().mkdirs()&&!path.getParentFile().isDirectory())
            throw new IOException("configuration directory unavailable");
        return new WatchedReplica(new YConfigReplica(path,defaults,intervalMillis,apply,observer),path);
    }
    public static WatchedReplica watchedVersionedReplica(Context context,String id,YConfigStore.Schema schema,long expectedEpoch,
            long intervalMillis,YConfigReplica.Applier apply,Consumer<YConfigReplica.Status> observer)throws IOException{
        File path=versionedFile(context,id);
        if(!path.getParentFile().isDirectory()&&!path.getParentFile().mkdirs()&&!path.getParentFile().isDirectory())
            throw new IOException("configuration directory unavailable");
        return new WatchedReplica(YConfigReplica.versioned(path,schema,expectedEpoch,intervalMillis,apply,observer),path);
    }
}
