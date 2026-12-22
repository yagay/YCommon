package com.yagay.common.sdk.config;

import android.app.Application;
import android.content.Context;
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
    public static YConfigReplica replica(Context context,String id,Map<String,?> defaults,long intervalMillis,
            YConfigReplica.Applier apply,Consumer<YConfigReplica.Status> observer){
        return new YConfigReplica(file(context,id),defaults,intervalMillis,apply,observer);
    }
}
