package com.yagay.common.hook.modern;

import com.yagay.common.sdk.plugin.hosted.YHostedHookRule;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;
import java.util.*;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONObject;

/** Single host-side service listener. Explicit user scope request only. */
public final class YHostedHookService implements XposedServiceHelper.OnServiceListener {
    static final String GROUP="ycommon.hosted.hooks.v1", SNAPSHOT="rules";
    private final Supplier<Map<String,List<YHostedHookRule>>> rules;
    private volatile XposedService service;
    public YHostedHookService(Supplier<Map<String,List<YHostedHookRule>>> rules){this.rules=Objects.requireNonNull(rules);}
    public void register(){XposedServiceHelper.registerListener(this);}
    public boolean connected(){return service!=null;}
    @Override public void onServiceBind(XposedService s){service=s;publish();}
    @Override public void onServiceDied(XposedService s){if(service==s)service=null;}
    public List<String> desiredPackages(){
        Set<String> out=new TreeSet<>();
        rules.get().values().forEach(list->list.forEach(r->out.add(r.targetPackage())));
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
    public boolean publish(){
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
            return s.getRemotePreferences(GROUP).edit().putString(SNAPSHOT,snapshot).commit();
        }catch(Exception|LinkageError e){return false;}
    }
}
