package com.yagay.common.hook.modern;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.common.sdk.plugin.hosted.*;
import dalvik.system.InMemoryDexClassLoader;
import io.github.libxposed.api.XposedModule;
import java.io.*;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.json.JSONArray;

/** Owned by the single framework entry. No plugin APK or standalone framework entry. */
final class YHostedTargetRuntime {
    private record Record(String id,String digest,YHostedTargetSpec spec,Map<String,String> libraries) {
        boolean sameGeneration(Record other){
            return id.equals(other.id)&&digest.equals(other.digest)&&
                spec.targetPackage().equals(other.spec.targetPackage())&&spec.process().equals(other.spec.process())&&spec.entry().equals(other.spec.entry())&&
                libraries.equals(other.libraries);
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
    private final Map<String,File> nativeDirectories=new HashMap<>();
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
                    Map<String,String> libraries=new TreeMap<>();
                    var libraryJson=item.optJSONObject("libraries");
                    if(libraryJson!=null){
                        if(libraryJson.length()>16)throw new IOException("libraries");
                        for(var keys=libraryJson.keys();keys.hasNext();){
                            String name=keys.next(),libraryDigest=libraryJson.getString(name);
                            if(!YHostedTargetPayload.validLibraryName(name)||!libraryDigest.matches("[0-9a-f]{64}"))throw new IOException("library");
                            libraries.put(name,libraryDigest);
                        }
                    }
                    var spec=new YHostedTargetSpec(item.getString("package"),item.getString("process"),item.getString("entry"),config);
                    if(spec.process().equals(process)){
                        Record next=new Record(id,digest,spec,Collections.unmodifiableMap(libraries));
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
        String key=record.id()+":"+record.digest()+":"+librarySignature(record);
        ClassLoader cached=loaders.get(key);
        if(cached!=null)return cached;
        if(loaders.size()>=16)throw new IOException("process generation limit");
        File nativeDirectory=materializeLibraries(record);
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
        ClassLoader parent=YHostedTargetPlugin.class.getClassLoader();
        ClassLoader loader=null;
        if(nativeDirectory!=null){
            try{
                var constructor=InMemoryDexClassLoader.class.getConstructor(ByteBuffer[].class,String.class,ClassLoader.class);
                loader=(ClassLoader)constructor.newInstance(new ByteBuffer[]{ByteBuffer.wrap(bytes).asReadOnlyBuffer()},nativeDirectory.getAbsolutePath(),parent);
            }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){}
        }
        if(loader==null)loader=new InMemoryDexClassLoader(ByteBuffer.wrap(bytes).asReadOnlyBuffer(),parent);
        loaders.put(key,loader);return loader;
    }
    private static String librarySignature(Record record){
        if(record.libraries().isEmpty())return "none";
        StringBuilder raw=new StringBuilder();
        for(var entry:record.libraries().entrySet())raw.append(entry.getKey()).append('=').append(entry.getValue()).append(';');
        return YHostedTargetPayload.sha256(raw.toString().getBytes(StandardCharsets.UTF_8));
    }
    private static Context resolveTargetContext(){
        try{
            Class<?> activityThread=Class.forName("android.app.ActivityThread");
            try{
                Object application=activityThread.getMethod("currentApplication").invoke(null);
                if(application instanceof Context context)return context;
            }catch(ReflectiveOperationException|RuntimeException ignored){}
            try{
                Object thread=activityThread.getMethod("currentActivityThread").invoke(null);
                if(thread!=null){
                    Method method=activityThread.getDeclaredMethod("getSystemContext");
                    method.setAccessible(true);
                    Object context=method.invoke(thread);
                    if(context instanceof Context system)return system;
                }
            }catch(ReflectiveOperationException|RuntimeException ignored){}
        }catch(ClassNotFoundException|LinkageError ignored){}
        return null;
    }
    private File nativeBase(){
        Context context=resolveTargetContext();
        File base=null;
        if(context!=null){
            try{base=context.getCodeCacheDir();}catch(RuntimeException ignored){}
            if(base==null)try{base=context.getCacheDir();}catch(RuntimeException ignored){}
        }
        if(base==null){
            String tmp=System.getProperty("java.io.tmpdir");
            if(tmp!=null&&!tmp.isEmpty())base=new File(tmp);
        }
        if(base==null)return null;
        File root=new File(base,"ycommon-native");
        if(!root.isDirectory()&&!root.mkdirs())return null;
        return root.canWrite()?root:null;
    }
    private File nativeDirectory(Record record){
        if(record.libraries().isEmpty())return null;
        String key=record.id()+":"+record.digest()+":"+librarySignature(record);
        synchronized(nativeDirectories){
            File cached=nativeDirectories.get(key);
            if(cached!=null&&cached.isDirectory())return cached;
            File base=nativeBase();
            if(base==null)return null;
            File directory=new File(base,record.id()+"-"+record.digest().substring(0,12)+"-"+librarySignature(record).substring(0,12));
            if(!directory.isDirectory()&&!directory.mkdirs())return null;
            try{
                String basePath=base.getCanonicalPath(),directoryPath=directory.getCanonicalPath();
                if(!directoryPath.startsWith(basePath+File.separator))return null;
            }catch(IOException error){return null;}
            nativeDirectories.put(key,directory);
            return directory;
        }
    }
    private File materializeLibraries(Record record){
        if(record.libraries().isEmpty())return null;
        File directory=nativeDirectory(record);
        if(directory==null)return null;
        for(var entry:record.libraries().entrySet())materializeLibrary(record,entry.getKey(),entry.getValue(),directory);
        return directory;
    }
    private File materializeLibrary(Record record,String name,String digest,File directory){
        if(directory==null)return null;
        try{
            File target=new File(directory,name);
            String directoryPath=directory.getCanonicalPath(),targetPath=target.getCanonicalPath();
            if(!targetPath.startsWith(directoryPath+File.separator))return null;
            if(target.isFile()&&target.length()<=YHostedBundle.MAX_EXTRA_ENTRY){
                byte[] existing=Files.readAllBytes(target.toPath());
                if(digest.equals(YHostedTargetPayload.sha256(existing)))return target;
            }
            byte[] bytes;
            try(var input=new ParcelFileDescriptor.AutoCloseInputStream(module.openRemoteFile(YHostedTargetPayload.libraryFilename(record.id(),name)));
                    var out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[16384];int n,size=0;
                while((n=input.read(buffer))!=-1){
                    if((size+=n)>YHostedBundle.MAX_EXTRA_ENTRY)throw new IOException("library size");
                    out.write(buffer,0,n);
                }
                bytes=out.toByteArray();
            }
            if(bytes.length<8||!digest.equals(YHostedTargetPayload.sha256(bytes)))throw new IOException("library digest");
            File temp=File.createTempFile("lib-",".tmp",directory);
            try{
                try(FileOutputStream output=new FileOutputStream(temp)){
                    output.write(bytes);output.getFD().sync();
                }
                temp.setReadable(true,false);temp.setExecutable(true,false);
                try{Files.move(temp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
                catch(IOException atomic){Files.move(temp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);}
                target.setReadable(true,false);target.setExecutable(true,false);
                return target;
            }finally{temp.delete();}
        }catch(Exception|LinkageError error){
            return null;
        }
    }
    private static String normalizeLibraryName(String raw){
        if(raw==null||raw.isEmpty()||raw.length()>72)throw new IllegalArgumentException("library name");
        String name=raw;
        if(!name.endsWith(".so"))name=name+".so";
        if(!name.startsWith("lib"))name="lib"+name;
        if(!YHostedTargetPayload.validLibraryName(name))throw new IllegalArgumentException("library name");
        return name;
    }
    synchronized void attach(String packageName,ClassLoader targetLoader){
        expires=0;
        for(Record record:snapshot()){
            var spec=record.spec();
            if(!spec.targetPackage().equals(packageName))continue;
            String key=record.id()+":"+record.digest()+":"+librarySignature(record)+":"+spec.targetPackage()+":"+spec.entry();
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
                    public Object context(){return resolveTargetContext();}
                    public Map<String,String> config(){
                        Record current=current(record);return current!=null?current.spec().config():Collections.emptyMap();
                    }
                    public String nativeLibrary(String name){
                        if(!active.get()||current(record)==null)throw new IllegalStateException("target inactive");
                        String library=normalizeLibraryName(name);
                        String digest=record.libraries().get(library);
                        if(digest==null)throw new IllegalArgumentException("native library unavailable");
                        File directory=nativeDirectory(record);
                        File file=materializeLibrary(record,library,digest,directory);
                        if(file==null)throw new IllegalStateException("native library unavailable");
                        return file.getAbsolutePath();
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
                                public Object proceedWith(Object receiver)throws Throwable{return chain.proceedWith(receiver);}
                                public Object proceedWith(Object receiver,Object[] replacement)throws Throwable{return chain.proceedWith(receiver,replacement);}
                            });
                        },()->{active.set(false);report.accept("target plugin isolated "+record.id());});
                    }
                });
                active.set(true);
                report.accept("target registered "+record.id()+" "+packageName+" hooks="+scope.size());
            }catch(Exception|LinkageError failure){
                active.set(false);
                try{scope.close();}catch(RuntimeException|LinkageError ignored){}
                String reason=failure.getClass().getSimpleName();
                String detail=failure.getMessage();
                if(detail!=null&&!detail.isEmpty())reason+=": "+(detail.length()>160?detail.substring(0,160):detail);
                report.accept("target registration failed "+record.id()+" "+packageName+" "+reason);
            }finally{registering.set(false);}
        }
    }
}
