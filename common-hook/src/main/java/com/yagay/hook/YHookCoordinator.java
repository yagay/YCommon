package com.yagay.hook;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Coordinates logical ownership in a registry shared by cooperating modules. Does not install hooks
 * itself; physical handles remain with SharedHookDispatch / the framework adapter. */
public final class YHookCoordinator {
    public enum Access { OBSERVE, MUTATE }
    public enum Outcome { EXECUTED, SKIPPED, FAILED, ISOLATED }
    public record Claim(String owner,String feature,String method,String property,Access access,int priority) {
        public Claim {
            checked(owner,100);checked(feature,100);checked(method,300);checked(property,100);Objects.requireNonNull(access);
        }
    }
    public record Evidence(Claim claim,boolean isolated,long calls,long errors,long maxNanos){}
    private final Map<Claim,Lease> claims=new LinkedHashMap<>();
    private static void checked(String id,int max){
        if(id==null||id.isEmpty()||id.length()>max||!id.matches("[A-Za-z0-9_.$:/;()<>\\[\\]-]+"))throw new IllegalArgumentException("hook identity");
    }
    private static boolean conflicts(Claim a,Claim b){
        if(!a.method().equals(b.method()))return false;
        if(a.owner().equals(b.owner())&&a.feature().equals(b.feature())&&a.property().equals(b.property()))return true;
        return a.access()==Access.MUTATE&&b.access()==Access.MUTATE&&
            (a.property().equals(b.property())||a.property().equals("all")||b.property().equals("all"));
    }
    public synchronized List<Claim> conflicts(Claim candidate){
        List<Claim> found=new ArrayList<>();for(Claim c:claims.keySet())if(conflicts(c,candidate))found.add(c);
        return Collections.unmodifiableList(found);
    }
    public synchronized Lease reserve(Claim claim,int failureThreshold){
        Objects.requireNonNull(claim);
        if(claims.size()>=1024||!conflicts(claim).isEmpty())throw new IllegalStateException("hook claim conflicts or limit");
        Lease lease=new Lease(claim,failureThreshold);claims.put(claim,lease);return lease;
    }
    public synchronized List<Evidence> snapshot(){
        List<Evidence> result=new ArrayList<>();for(Lease l:claims.values())result.add(l.evidence());
        result.sort(Comparator.comparingInt(e->e.claim().priority()));return Collections.unmodifiableList(result);
    }
    /** Framework adapter calls markInstalled only after actual installation; reserving a claim is not evidence. */
    public record RuntimeEvidence(int installed,int observed,int failed) {}
    public synchronized RuntimeEvidence runtimeEvidence(){
        int installed=0,observed=0,failed=0;
        for(Lease l:claims.values()){
            Evidence e=l.evidence();
            if(l.installed.get()){installed++;if(e.calls()>e.errors())observed++;}
            if(e.isolated()||e.errors()>0)failed++;
        }
        return new RuntimeEvidence(installed,observed,failed);
    }
    public final class Lease implements AutoCloseable {
        private final Claim claim;
        private final FailureFuse fuse;
        private final AtomicBoolean active=new AtomicBoolean(true);
        private final AtomicBoolean installed=new AtomicBoolean(false);
        /** Explicit framework installation acknowledgement. */
        public void markInstalled(){if(!active.get())throw new IllegalStateException("closed lease");installed.set(true);}
        private long calls,errors,maxNanos;
        private Lease(Claim claim,int threshold){this.claim=claim;fuse=new FailureFuse(threshold);}
        /** Guard only module-owned work, never wrap an original target method or framework chain here.
         * Concurrent in-flight work can finish after close; caller must gate side effects if required. */
        public Outcome run(Runnable moduleCallback){
            if(!active.get()||fuse.open())return Outcome.SKIPPED;
            long start=System.nanoTime();boolean failed=false;
            try{moduleCallback.run();fuse.success();return Outcome.EXECUTED;}
            catch(RuntimeException|LinkageError e){failed=true;return fuse.failure()?Outcome.ISOLATED:Outcome.FAILED;}
            finally{synchronized(this){if(calls<Long.MAX_VALUE)calls++;if(failed&&errors<Long.MAX_VALUE)errors++;maxNanos=Math.max(maxNanos,Math.max(0,System.nanoTime()-start));}}
        }
        public synchronized Evidence evidence(){return new Evidence(claim,fuse.open(),calls,errors,maxNanos);}
        @Override public void close(){if(active.compareAndSet(true,false))synchronized(YHookCoordinator.this){claims.remove(claim,this);}}
    }
}
