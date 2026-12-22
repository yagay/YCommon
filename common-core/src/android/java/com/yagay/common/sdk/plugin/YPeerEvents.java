package com.yagay.common.sdk.plugin;

import android.content.Context;
import android.content.pm.PackageManager;
import java.util.*;

/** Explicit read-only peer discovery and per-peer pull cursor using existing authorized event provider. */
public final class YPeerEvents {
    public enum Availability { AVAILABLE, MISSING, SIGNER_MISMATCH }
    public record Peer(String packageName,Availability availability){}
    public record Poll(boolean available,boolean gap,int delivered){}
    @FunctionalInterface public interface Consumer {void accept(YPluginEventProvider.Event event)throws Exception;}
    private final Context context;
    private final String owner;
    private String session="";
    private long after;
    private boolean polling;
    public YPeerEvents(Context context,String owner){
        if(!YPluginProtocol.validPackage(owner))throw new IllegalArgumentException("peer package");
        this.context=Objects.requireNonNull(context.getApplicationContext());this.owner=owner;
    }
    /** Does not start apps. AVAILABLE denotes a matching exported endpoint, not remote authorization. */
    /** Discover peers from their own plugin declarations; no manually maintained package list. */
    public static List<Peer> discover(Context context){
        Set<String> packages=new TreeSet<>();
        for(var plugin:new YPluginRegistry(context).discover())
            if(plugin.installed()&&plugin.support()==YPluginProtocol.Support.COMPATIBLE)packages.add(plugin.candidate().packageName());
        return discover(context,packages);
    }
    public static List<Peer> discover(Context context,Collection<String> packages){
        if(packages.size()>128)throw new IllegalArgumentException("peer limit");
        PackageManager pm=context.getPackageManager();List<Peer> peers=new ArrayList<>();
        for(String pkg:new TreeSet<>(packages)){
            if(!YPluginProtocol.validPackage(pkg))throw new IllegalArgumentException("peer package");
            var info=pm.resolveContentProvider(pkg+YPluginEventProvider.SUFFIX,0);
            Availability state=info==null||!pkg.equals(info.packageName)||!info.exported?Availability.MISSING:
                pm.checkSignatures(pkg,context.getPackageName())==PackageManager.SIGNATURE_MATCH?Availability.AVAILABLE:Availability.SIGNER_MISMATCH;
            peers.add(new Peer(pkg,state));
        }
        return Collections.unmodifiableList(peers);
    }
    /** Explicit worker-only call; may start remote app. At-least-once on callback failure, no unseen cursor advance. */
    public synchronized Poll poll(Consumer consumer)throws Exception{
        Objects.requireNonNull(consumer);if(polling)throw new IllegalStateException("reentrant poll");polling=true;
        try{
            var batch=YPluginEventProvider.read(context,owner,session,after);
            if(batch==null)return new Poll(false,false,0);
            if(!session.equals(batch.session())||batch.latest()<after){session=batch.session();after=0;}
            int delivered=0;
            for(var event:batch.events()){
                if(event.sequence()<=after)continue;
                consumer.accept(event);after=event.sequence();delivered++;
            }
            return new Poll(true,batch.gap(),delivered);
        }finally{polling=false;}
    }
}
