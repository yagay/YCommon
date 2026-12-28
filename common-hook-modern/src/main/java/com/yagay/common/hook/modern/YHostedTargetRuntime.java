package com.yagay.common.hook.modern;

import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.common.sdk.plugin.hosted.*;
import dalvik.system.InMemoryDexClassLoader;
import io.github.libxposed.api.XposedModule;
import java.io.*;
import java.lang.reflect.Executable;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.json.JSONArray;

/** Owned by the single framework entry. No plugin APK or standalone framework entry. */
final class YHostedTargetRuntime {
    private record Record(String id,String digest,YHostedTargetSpec spec) {
        boolean sameGeneration(Record other){
            return id.equals(other.id)&&digest.equals(other.digest)&&
                spec.targetPackage().equals(other.spec.targetPackage())&&spec.process().equals(other.spec.process())&&spec.entry().equals(other.spec.entry());
        }
    }
    private final XposedModule module;
    private final SharedPreferences remote;
    private final YModernHooks hooks;
    private final String process;
    private final Consumer<String> report;
    private final YHostedTargetEventLog events;
    private final Set<String> attempted=new HashSet<>();
    private final Map<String,ClassLoader> loaders=new HashMap<>();
    private final Object snapshotLock=new Object();
    private volatile List<Record> records=Collections.emptyList();
    private volatile long expires;
    YHostedTargetRuntime(XposedModule module,SharedPreferences remote,YModernHooks hooks,String process,Consumer<String> report){
        this(module,remote,hooks,process,report,new YHostedTargetEventLog());
    }
    YHostedTargetRuntime(XposedModule module,SharedPreferences remote,YModernHooks hooks,String process,Consumer<String> report,YHostedTargetEventLog events){
        this.module=module;this.remote=remote;this.hooks=hooks;this.process=process;this.report=report;
        this.events=Objects.requireNonNull(events);
    }
    private List<Record> snapshot(){
        if(SystemClock.elapsedRealtime()<expires)return records;
        synchronized(snapshotLock){
            long now=SystemClock.elapsedRealtime();
            if(now<expires)return records;
            List<Record> parsed=new ArrayList<>();
            try{
                String raw=remote.getString(YHostedHookService.TARGETS,"[]");
                if(raw==null||raw.length()>64000)throw new IOException("snapshot size");
                JSONArray list=new JSONArray(raw);
                if(list.length()>256)throw new IOException("snapshot count");
                for(int i=0;i<list.length();i++){
                    var item=list.getJSONObject(i);
                    String id=item.getString("id"),digest=item.getString("digest");
                    if(!YPluginProtocol.validId(id)||!digest.matches("[0-9a-f]{64}"))throw new IOException("identity");
                    Map<String,String> config=new HashMap<>();
                    var json=item.getJSONObject("config");
                    for(var keys=json.keys();keys.hasNext();){
                        String key=keys.next();config.put(key,json.getString(key));
                    }
                    var spec=new YHostedTargetSpec(item.getString("package"),item.getString("process"),item.getString("entry"),config);
                    if(spec.process().equals(process)){
                        Record next=new Record(id,digest,spec);
                        if(parsed.stream().anyMatch(next::sameGeneration))throw new IOException("duplicate target");
                        parsed.add(next);
                    }
                }
            }catch(Exception|LinkageError error){parsed.clear();}
            records=Collections.unmodifiableList(parsed);
            expires=now+500;
            return records;
        }
    }
    private Record current(Record old){
        for(Record record:snapshot())if(record.sameGeneration(old))return record;
        return null;
    }
    private ClassLoader load(Record record)throws IOException{
        String key=record.id()+":"+record.digest();
        ClassLoader cached=loaders.get(key);
        if(cached!=null)return cached;
        if(loaders.size()>=16)throw new IOException("process generation limit");
        byte[] bytes;
        try(var input=new ParcelFileDescriptor.AutoCloseInputStream(module.openRemoteFile(YHostedTargetPayload.filename(record.id())));
                var out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[16384];int n,size=0;
            while((n=input.read(buffer))!=-1){
                if((size+=n)>YHostedBundle.MAX_DEX)throw new IOException("DEX size");
                out.write(buffer,0,n);
            }
            bytes=out.toByteArray();
        }
        if(bytes.length<8||!record.digest().equals(YHostedTargetPayload.sha256(bytes)))throw new IOException("DEX digest");
        var loader=new InMemoryDexClassLoader(ByteBuffer.wrap(bytes).asReadOnlyBuffer(),YHostedTargetPlugin.class.getClassLoader());
        loaders.put(key,loader);return loader;
    }
    synchronized void attach(String packageName,ClassLoader targetLoader){
        expires=0;
        for(Record record:snapshot()){
            var spec=record.spec();
            if(!spec.targetPackage().equals(packageName))continue;
            String key=record.id()+":"+record.digest()+":"+spec.targetPackage()+":"+spec.entry();
            if(attempted.size()>=64||!attempted.add(key))continue;
            AtomicBoolean active=new AtomicBoolean(false);
            AtomicBoolean registering=new AtomicBoolean(true);
            YModernHooks.Scope scope=hooks.scope();
            try{
                ClassLoader loader=load(record);
                Class<?> clazz=Class.forName(spec.entry(),false,loader);
                if(clazz.getClassLoader()!=loader||!YHostedTargetPlugin.class.isAssignableFrom(clazz))throw new IOException("invalid target entry");
                var plugin=(YHostedTargetPlugin)clazz.getDeclaredConstructor().newInstance();
                plugin.attach(new YHostedTargetContext(){
                    private final java.util.concurrent.atomic.AtomicLong lastEvent=new java.util.concurrent.atomic.AtomicLong(-500);
                    public void event(String code){
                        if(!YPluginProtocol.validId(code))throw new IllegalArgumentException("event code");
                        if((!active.get()&&!registering.get())||current(record)==null)return;
                        long now=SystemClock.elapsedRealtime(),last=lastEvent.get();
                        if(now-last>=500&&lastEvent.compareAndSet(last,now)){
                            events.record(record.id(),packageName,code);
                            report.accept("target event "+record.id()+" "+packageName+" "+code);
                        }
                    }
                    public String targetPackage(){return packageName;}
                    public String process(){return process;}
                    public ClassLoader targetLoader(){return targetLoader;}
                    public Map<String,String> config(){
                        Record current=current(record);return current!=null?current.spec().config():Collections.emptyMap();
                    }
                    public void hook(Executable target,int priority,Hook callback){
                        if(!registering.get()||callback==null)throw new IllegalStateException("registration closed");
                        scope.subscribe(target,priority,chain->{
                            if(!active.get()||current(record)==null)return chain.proceed();
                            return callback.intercept(new Call(){
                                public Object receiver(){return chain.getThisObject();}
                                public List<Object> arguments(){return chain.getArgs();}
                                public Object proceed()throws Throwable{return chain.proceed();}
                                public Object proceed(Object[] replacement)throws Throwable{return chain.proceed(replacement);}
                            });
                        },()->{active.set(false);report.accept("target plugin isolated "+record.id());});
                    }
                });
                active.set(true);
                report.accept("target registered "+record.id()+" "+packageName+" hooks="+scope.size());
            }catch(Exception|LinkageError failure){
                active.set(false);
                try{scope.close();}catch(RuntimeException|LinkageError ignored){}
                report.accept("target registration failed "+record.id()+" "+packageName);
            }finally{registering.set(false);}
        }
    }
}
