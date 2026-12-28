package com.yagay.common.hook.modern;

import com.yagay.common.sdk.plugin.hosted.YHostedHookRule;
import com.yagay.common.sdk.plugin.hosted.YHostedTargetPayload;
import android.os.ParcelFileDescriptor;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;
import java.util.*;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONObject;

/** Single host-side service listener. Explicit user scope request only. */
public final class YHostedHookService implements XposedServiceHelper.OnServiceListener {
    static final String GROUP="ycommon.hosted.hooks.v1", SNAPSHOT="rules", TARGETS="targets";
    private final Supplier<Map<String,List<YHostedHookRule>>> rules;
    private final Supplier<List<YHostedTargetPayload>> targets;
    private final Map<String,String> uploaded=new HashMap<>();
    private volatile XposedService service;
    public YHostedHookService(Supplier<Map<String,List<YHostedHookRule>>> rules){this(rules,Collections::emptyList);}
    public YHostedHookService(Supplier<Map<String,List<YHostedHookRule>>> rules,Supplier<List<YHostedTargetPayload>> targets){
        this.rules=Objects.requireNonNull(rules);this.targets=Objects.requireNonNull(targets);
    }
    public void register(){XposedServiceHelper.registerListener(this);}
    public boolean connected(){return service!=null;}
    @Override public synchronized void onServiceBind(XposedService s){service=s;uploaded.clear();publish();}
    @Override public synchronized void onServiceDied(XposedService s){if(service==s){service=null;uploaded.clear();}}
    public List<String> desiredPackages(){
        Set<String> out=new TreeSet<>();
        rules.get().values().forEach(list->list.forEach(r->out.add(r.targetPackage())));
        targets.get().forEach(p->p.targets().forEach(t->out.add(t.targetPackage())));
        return Collections.unmodifiableList(new ArrayList<>(out));
    }
    public boolean requestScope(){
        XposedService s=service;
        List<String> packages=desiredPackages();
        if(s==null||packages.isEmpty())return false;
        try{
            s.requestScope(packages,new XposedService.OnScopeEventListener(){
                @Override public void onScopeRequestApproved(List<String> approved){publish();}
                @Override public void onScopeRequestFailed(String message){}
            });
            return true;
        }catch(RuntimeException|LinkageError e){return false;}
    }
    public synchronized boolean publish(){
        XposedService s=service;
        if(s==null)return false;
        try{
            if(s.getApiVersion()<102||(s.getFrameworkProperties()&XposedService.PROP_CAP_REMOTE)==0)return false;
            JSONArray records=new JSONArray();
            for(var e:rules.get().entrySet())for(var r:e.getValue()){
                if(records.length()>=256)return false;
                records.put(new JSONObject().put("id",e.getKey()).put("package",r.targetPackage())
                    .put("process",r.process()).put("class",r.className()).put("method",r.method()));
            }
            String snapshot=records.toString();
            if(snapshot.length()>64000)return false;
            JSONArray targetRecords=new JSONArray();
            List<YHostedTargetPayload> payloads=targets.get();
            Map<String,String> next=new HashMap<>();
            for(var payload:payloads){
                String digest=payload.digest();
                if(next.put(payload.id(),digest)!=null||next.size()>64)return false;
                for(var target:payload.targets()){
                    if(targetRecords.length()>=256)return false;
                    targetRecords.put(new JSONObject().put("id",payload.id()).put("digest",digest)
                       .put("package",target.targetPackage()).put("process",target.process()).put("entry",target.entry())
                       .put("config",new JSONObject(target.config())));
                }
            }
            String targetSnapshot=targetRecords.toString();
            if(targetSnapshot.length()>64000)return false;
            // Quiesce callbacks before replacing any executable generation. The target checks
            // its digest before attaching and checks the current snapshot before every call.
            var preferences=s.getRemotePreferences(GROUP);
            if(!next.equals(uploaded)){
                if(!preferences.edit().putString(TARGETS,"[]").commit())return false;
                for(var payload:payloads){
                    String digest=next.get(payload.id());
                    if(digest.equals(uploaded.get(payload.id())))continue;
                    try(var stream=new ParcelFileDescriptor.AutoCloseOutputStream(s.openRemoteFile(YHostedTargetPayload.filename(payload.id())))){
                        stream.getChannel().truncate(0);stream.write(payload.dex());stream.flush();
                    }
                }
            }
            if(!preferences.edit().putString(SNAPSHOT,snapshot).putString(TARGETS,targetSnapshot).commit())return false;
            for(String id:new ArrayList<>(uploaded.keySet()))if(!next.containsKey(id)){
                try{s.deleteRemoteFile(YHostedTargetPayload.filename(id));}catch(RuntimeException ignored){}
            }
            uploaded.clear();uploaded.putAll(next);return true;
        }catch(Exception|LinkageError e){return false;}
    }
}
