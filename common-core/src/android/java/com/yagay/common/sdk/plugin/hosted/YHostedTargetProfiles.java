package com.yagay.common.sdk.plugin.hosted;

import com.yagay.common.sdk.config.YConfigStore;
import java.io.IOException;
import java.util.*;
import org.json.JSONObject;
import org.json.JSONException;

/** Shared persistent profiles for explicitly scoped hosted targets. Only non-secret data. */
public final class YHostedTargetProfiles {
    private final YConfigStore store;
    private final String entry, excluded;
    public YHostedTargetProfiles(YConfigStore store, String entry, String excluded) {
        this.store=Objects.requireNonNull(store); this.entry=entry; this.excluded=excluded;
    }
    public static Map<String,Object> schema(){return Collections.singletonMap("profiles","{}");}
    private YHostedTargetSpec spec(String process,String profile){
        String pkg=process.split(":",2)[0];
        if(pkg.equals(excluded)||pkg.equals("android")||pkg.equals("com.android.systemui"))
            throw new IllegalArgumentException("protected target");
        return new YHostedTargetSpec(pkg,process,entry,Collections.singletonMap("profile",profile));
    }
    private Map<String,String> decode(YConfigStore.Snapshot snapshot){
        try{
            JSONObject json=new JSONObject(snapshot.values().text("profiles","{}"));
            Map<String,String> out=new TreeMap<>();
            for(var it=json.keys();it.hasNext();){
                String process=it.next(),profile=json.getString(process);
                spec(process,profile);out.put(process,profile);
            }
            if(out.size()>32)throw new IllegalArgumentException("profile count");
            return Collections.unmodifiableMap(out);
        }catch(JSONException e){throw new IllegalStateException("invalid profiles",e);}
    }
    public Map<String,String> profiles(){return decode(store.snapshot());}
    public List<YHostedTargetSpec> targets(){
        List<YHostedTargetSpec> out=new ArrayList<>();
        profiles().forEach((p,v)->out.add(spec(p,v)));
        return Collections.unmodifiableList(new ArrayList<>(out));
    }
    /** Empty profile removes the entry. Call from a worker. */
    public void save(String process,String profile)throws IOException{
        spec(process,profile);
        var current=store.refresh();
        var next=new TreeMap<>(decode(current));
        if(profile.isEmpty()||profile.equals("{}"))next.remove(process);else next.put(process,profile);
        if(next.size()>32)throw new IllegalArgumentException("profile count");
        String raw=new JSONObject(next).toString();
        if(raw.length()>8192)throw new IllegalArgumentException("profile size");
        if(store.patch(current.revision(),Collections.singletonMap("profiles",raw))==YConfigStore.Result.STALE)
            throw new IOException("profile revision conflict");
    }
}
