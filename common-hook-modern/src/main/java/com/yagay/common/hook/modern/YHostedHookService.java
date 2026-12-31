package com.yagay.common.hook.modern;

import com.yagay.common.sdk.plugin.hosted.YHostedHookRule;
import com.yagay.common.sdk.plugin.hosted.YHostedTargetPayload;
import android.os.ParcelFileDescriptor;
import android.util.Log;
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
    private final Map<String,Map<String,String>> uploadedLibraries=new HashMap<>();
    private volatile XposedService service;
    public YHostedHookService(Supplier<Map<String,List<YHostedHookRule>>> rules){this(rules,Collections::emptyList);}
    public YHostedHookService(Supplier<Map<String,List<YHostedHookRule>>> rules,Supplier<List<YHostedTargetPayload>> targets){
        this.rules=Objects.requireNonNull(rules);this.targets=Objects.requireNonNull(targets);
    }
    public void register(){XposedServiceHelper.registerListener(this);}
    public boolean connected(){return service!=null;}
    @Override public synchronized void onServiceBind(XposedService s){service=s;uploaded.clear();uploadedLibraries.clear();publish();}
    @Override public synchronized void onServiceDied(XposedService s){if(service==s){service=null;uploaded.clear();uploadedLibraries.clear();}}
    private static String scopePackage(String targetPackage,String process){
        return "android".equals(targetPackage)&&"system_server".equals(process)?"system":targetPackage;
    }
    public List<String> desiredPackages(){
        Set<String> out=new TreeSet<>();
        rules.get().values().forEach(list->list.forEach(r->out.add(scopePackage(r.targetPackage(),r.process()))));
        targets.get().forEach(p->p.targets().forEach(t->out.add(scopePackage(t.targetPackage(),t.process()))));
        return Collections.unmodifiableList(new ArrayList<>(out));
    }
    public boolean requestScope(){return requestScope(desiredPackages());}
    public boolean requestScope(Collection<String> packages){
        XposedService s=service;
        if(s==null||packages==null)return false;
        Set<String> requested=new TreeSet<>();
        for(String pkg:packages){
            if(pkg!=null&&pkg.matches("[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}"))requested.add(pkg);
        }
        if(requested.isEmpty()||requested.size()>256)return false;
        List<String> scopes=new ArrayList<>(requested);
        try{
            s.requestScope(scopes,new XposedService.OnScopeEventListener(){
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
            if(s.getApiVersion()<102||(s.getFrameworkProperties()&XposedService.PROP_CAP_REMOTE)==0){
                Log.w("YCommon.Hosted","publish unavailable api="+s.getApiVersion()+" caps="+s.getFrameworkProperties());
                return false;
            }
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
            Map<String,Map<String,String>> nextLibraries=new HashMap<>();
            for(var payload:payloads){
                String digest=payload.digest();
                if(next.put(payload.id(),digest)!=null||next.size()>64)return false;
                Map<String,String> libraryDigests=new TreeMap<>();
                Map<String,byte[]> libraries=payload.libraries();
                if(libraries.size()>16)return false;
                for(var library:libraries.entrySet()){
                    if(!YHostedTargetPayload.validLibraryName(library.getKey()))return false;
                    libraryDigests.put(library.getKey(),YHostedTargetPayload.sha256(library.getValue()));
                }
                nextLibraries.put(payload.id(),Collections.unmodifiableMap(libraryDigests));
                JSONObject libraryJson=new JSONObject();
                for(var library:libraryDigests.entrySet())libraryJson.put(library.getKey(),library.getValue());
                for(var target:payload.targets()){
                    if(targetRecords.length()>=256)return false;
                    targetRecords.put(new JSONObject().put("id",payload.id()).put("digest",digest)
                       .put("package",target.targetPackage()).put("process",target.process()).put("entry",target.entry())
                       .put("config",new JSONObject(target.config())).put("libraries",libraryJson));
                }
            }
            String targetSnapshot=targetRecords.toString();
            if(targetSnapshot.length()>64000)return false;
            // Quiesce callbacks before replacing any executable generation. The target checks
            // its digest before attaching and checks the current snapshot before every call.
            var preferences=s.getRemotePreferences(GROUP);
            boolean changed=!next.equals(uploaded)||!nextLibraries.equals(uploadedLibraries);
            if(changed){
                if(!preferences.edit().putString(TARGETS,"[]").commit())return false;
                for(var payload:payloads){
                    String digest=next.get(payload.id());
                    if(!digest.equals(uploaded.get(payload.id()))){
                        try(var stream=new ParcelFileDescriptor.AutoCloseOutputStream(s.openRemoteFile(YHostedTargetPayload.filename(payload.id())))){
                            stream.getChannel().truncate(0);stream.write(payload.dex());stream.flush();
                        }
                    }
                    Map<String,String> previous=uploadedLibraries.getOrDefault(payload.id(),Collections.emptyMap());
                    for(var library:payload.libraries().entrySet()){
                        String libraryDigest=nextLibraries.get(payload.id()).get(library.getKey());
                        if(libraryDigest.equals(previous.get(library.getKey())))continue;
                        try(var stream=new ParcelFileDescriptor.AutoCloseOutputStream(
                                s.openRemoteFile(YHostedTargetPayload.libraryFilename(payload.id(),library.getKey())))){
                            stream.getChannel().truncate(0);stream.write(library.getValue());stream.flush();
                        }
                    }
                }
            }
            if(!preferences.edit().putString(SNAPSHOT,snapshot).putString(TARGETS,targetSnapshot).commit())return false;
            for(String id:new ArrayList<>(uploaded.keySet()))if(!next.containsKey(id)){
                try{s.deleteRemoteFile(YHostedTargetPayload.filename(id));}catch(RuntimeException ignored){}
            }
            for(var entry:new ArrayList<>(uploadedLibraries.entrySet())){
                Map<String,String> current=nextLibraries.getOrDefault(entry.getKey(),Collections.emptyMap());
                for(String library:new ArrayList<>(entry.getValue().keySet()))if(!current.containsKey(library)){
                    try{s.deleteRemoteFile(YHostedTargetPayload.libraryFilename(entry.getKey(),library));}catch(RuntimeException ignored){}
                }
            }
            uploaded.clear();uploaded.putAll(next);
            uploadedLibraries.clear();
            for(var entry:nextLibraries.entrySet())uploadedLibraries.put(entry.getKey(),new HashMap<>(entry.getValue()));
            return true;
        }catch(Exception|LinkageError e){
            Log.w("YCommon.Hosted","publish failed",e);
            return false;
        }
    }
}
