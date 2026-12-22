package com.yagay.common.sdk.plugin;

import java.util.*;

/** Tracks actual installer/callback observations, never treats finding or reserving a hook as installing it.
 * Owner process only; transfer over an explicitly authorized transport before publishing in an app process. */
public final class YPluginStatusTracker {
    private static final class Feature { boolean found, registered, observed, failed; }
    private final Map<String,Feature> features=new LinkedHashMap<>();
    private long observedAt;
    private boolean stopped;
    private Feature feature(String id){
        if(!YPluginProtocol.validId(id))throw new IllegalArgumentException("feature");
        Feature f=features.get(id);
        if(f==null){if(features.size()>=1024)throw new IllegalStateException("feature limit");f=new Feature();features.put(id,f);}
        observedAt=System.currentTimeMillis();stopped=false;return f;
    }
    public synchronized void found(String id){feature(id).found=true;}
    public synchronized void registered(String id){Feature f=feature(id);f.found=true;f.registered=true;f.observed=false;f.failed=false;}
    public synchronized void observed(String id){Feature f=features.get(id);if(f==null||!f.registered)throw new IllegalStateException("hook not registered");f.observed=true;observedAt=System.currentTimeMillis();}
    public synchronized void failed(String id){feature(id).failed=true;}
    public synchronized void unregistered(String id){Feature f=features.get(id);if(f!=null){f.registered=false;f.observed=false;observedAt=System.currentTimeMillis();}}
    public synchronized void stop(){features.clear();stopped=true;observedAt=System.currentTimeMillis();}
    public synchronized YPluginProtocol.Status snapshot(){
        int registered=0,observed=0,errors=0;
        for(Feature f:features.values()){if(f.registered)registered++;if(f.observed)observed++;if(f.failed)errors++;}
        var runtime=stopped?YPluginProtocol.Runtime.STOPPED:errors>0?YPluginProtocol.Runtime.DEGRADED:
            observed>0?YPluginProtocol.Runtime.READY:YPluginProtocol.Runtime.UNKNOWN;
        return new YPluginProtocol.Status(runtime,observedAt,registered,observed,errors);
    }
}
