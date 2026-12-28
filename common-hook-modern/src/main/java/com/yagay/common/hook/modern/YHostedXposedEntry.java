package com.yagay.common.hook.modern;

import android.content.SharedPreferences;
import android.util.Log;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.common.sdk.plugin.hosted.YHostedHookRule;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;

/** Registered only through the consumer's one APK entry. No attachFramework or dynamic Xposed calls.
 * Verified hosted target entries and legacy observation rules; new registrations require target process restart. */
public abstract class YHostedXposedEntry extends XposedModule {
    private String process;
    private SharedPreferences remote;
    private YModernHooks hooks;
    private YHostedTargetRuntime targets;
    private final com.yagay.common.sdk.plugin.hosted.YHostedTargetEventLog targetEvents=
        new com.yagay.common.sdk.plugin.hosted.YHostedTargetEventLog();
    private final Map<Method,Set<String>> installed=new HashMap<>();
    public com.yagay.common.sdk.plugin.hosted.YHostedTargetEventLog targetEvents(){return targetEvents;}
    @Override public void onModuleLoaded(ModuleLoadedParam param){
        process=param.getProcessName();
        try{
            if(getApiVersion()<102)return;
            remote=getRemotePreferences(YHostedHookService.GROUP);
            hooks=new YModernHooks(this,"hosted",3,e->log(Log.WARN,"YCommon.Hosted","hook callback error"));
            targets=new YHostedTargetRuntime(this,remote,hooks,process,message->log(Log.INFO,"YCommon.Hosted",message),targetEvents);
        }catch(RuntimeException|LinkageError e){remote=null;hooks=null;targets=null;}
        log(Log.INFO,"YCommon.Hosted","host entry ready; remote="+(remote!=null));
    }
    private record Record(String id,YHostedHookRule rule){}
    private List<Record> snapshot(){
        List<Record> list=new ArrayList<>();
        if(remote==null)return list;
        try{
            String json=remote.getString(YHostedHookService.SNAPSHOT,"[]");
            if(json==null||json.length()>64000)return list;
            JSONArray records=new JSONArray(json);
            if(records.length()>256)return list;
            for(int i=0;i<records.length();i++){
                var item=records.getJSONObject(i);
                String id=item.getString("id");
                if(!YPluginProtocol.validId(id))return Collections.emptyList();
                var rule=new YHostedHookRule(item.getString("package"),item.getString("process"),item.getString("class"),item.getString("method"));
                if(rule.process().equals(process))list.add(new Record(id,rule));
            }
        }catch(Exception|LinkageError e){return Collections.emptyList();}
        return list;
    }
    @Override public synchronized void onPackageReady(PackageReadyParam param){
        if(hooks==null)return;
        if(targets!=null)targets.attach(param.getPackageName(),param.getClassLoader());
        for(Record record:snapshot()){
            var r=record.rule();
            if(!r.targetPackage().equals(param.getPackageName()))continue;
            try{
                Method method=Class.forName(r.className(),false,param.getClassLoader()).getDeclaredMethod(r.method());
                Set<String> seen=installed.computeIfAbsent(method,k->new HashSet<>());
                if(seen.size()>=64||seen.contains(record.id()))continue;
                AtomicBoolean observed=new AtomicBoolean();
                hooks.subscribe(method,0,chain->{
                    if(!observed.get()&&snapshot().contains(record)&&observed.compareAndSet(false,true))
                        log(Log.INFO,"YCommon.Hosted","observed "+record.id()+" "+r.targetPackage()+" "+r.className()+"."+r.method());
                    return chain.proceed();
                },()->{});
                seen.add(record.id());
                log(Log.INFO,"YCommon.Hosted","registered "+record.id()+" "+r.targetPackage());
            }catch(Exception|LinkageError e){log(Log.WARN,"YCommon.Hosted","observation registration failed "+record.id());}
        }
    }
    @Override public synchronized void onSystemServerStarting(SystemServerStartingParam param){
        if(targets!=null)targets.attach("android",param.getClassLoader());
    }
    @Override public boolean onHotReloading(HotReloadingParam param){return false;}
}
