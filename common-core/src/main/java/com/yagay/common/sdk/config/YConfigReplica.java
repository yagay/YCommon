package com.yagay.common.sdk.config;

import java.io.File;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Read-only same-app process replica of a single-writer YConfigStore.
 * Polls atomically published snapshots off the hook thread, never writes or rolls back the journal.
 * Acknowledgement is explicit: the owner's Applier must return true only after applying the revision. */
public final class YConfigReplica implements AutoCloseable {
    @FunctionalInterface public interface Applier {boolean apply(YConfigStore.Snapshot snapshot)throws Exception;}
    public enum State { WAITING, APPLIED, REJECTED, UNAVAILABLE, CLOSED }
    public record Status(long appliedRevision,State state,String code){}
    private final File file;
    private final Map<String,?> defaults;
    private final YConfigStore.Schema schema;
    private final long expectedEpoch;
    private YConfigStore versionedStore;
    private final Applier applier;
    private final Consumer<Status> observer;
    private final ScheduledExecutorService worker;
    private volatile Status status=new Status(-1,State.WAITING,"initial");
    private volatile boolean closed;
    private final java.util.concurrent.atomic.AtomicBoolean signalled=new java.util.concurrent.atomic.AtomicBoolean();
    private YConfigStore.Snapshot applied;
    public YConfigReplica(File file,Map<String,?> defaults,long intervalMillis,Applier applier,Consumer<Status> observer){
        this(file,defaults,null,0,intervalMillis,applier,observer);
    }
    /** The authenticated owner supplies the intended persistent schema epoch.
     * A rollback to the same schema never reactivates an already superseded replica. */
    public static YConfigReplica versioned(File file,YConfigStore.Schema schema,long expectedEpoch,long intervalMillis,
            Applier applier,Consumer<Status> observer){
        Objects.requireNonNull(schema);
        if(expectedEpoch<0)throw new IllegalArgumentException("schema epoch");
        return new YConfigReplica(file,schema.defaults(),schema,expectedEpoch,intervalMillis,applier,observer);
    }
    private YConfigReplica(File file,Map<String,?> defaults,YConfigStore.Schema schema,long expectedEpoch,long intervalMillis,
            Applier applier,Consumer<Status> observer){
        if(intervalMillis<250||intervalMillis>60000)throw new IllegalArgumentException("poll interval");
        this.schema=schema;this.expectedEpoch=expectedEpoch;
        this.file=Objects.requireNonNull(file);this.defaults=Collections.unmodifiableMap(new LinkedHashMap<>(defaults));
        this.applier=Objects.requireNonNull(applier);this.observer=Objects.requireNonNull(observer);
        worker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"YCommon-config-replica");t.setDaemon(true);return t;});
        worker.scheduleWithFixedDelay(this::refresh,0,intervalMillis,TimeUnit.MILLISECONDS);
    }
    public Status status(){return status;}
    /** Coalesced hint from an authorized transport or filesystem observer; reads the same journal.
     * Polling remains the fallback for lost notifications. Never trusts event payload values. */
    public boolean signalRefresh(){
        if(closed||!signalled.compareAndSet(false,true))return false;
        try{
            worker.execute(()->{signalled.set(false);refresh();});
            return true;
        }catch(RejectedExecutionException closedWorker){signalled.set(false);return false;}
    }
    /** Poll worker owns application order. A deleted/stale/corrupt file never resets an applied revision. */
    private void refresh(){
        if(closed)return;
        try{
            YConfigStore.Snapshot candidate;
            if(schema==null)candidate=new YConfigStore(file,defaults).snapshot();
            else{
                if(versionedStore==null){
                    YConfigStore opened=YConfigStore.openVersioned(file,schema);
                    if(opened.schemaEpoch()!=expectedEpoch){report(State.REJECTED,"schema_changed");return;}
                    versionedStore=opened;
                    candidate=opened.snapshot();
                }else candidate=versionedStore.refresh();
            }
            if(applied!=null&&candidate.revision()<applied.revision()){report(State.REJECTED,"stale_revision");return;}
            if(applied!=null&&candidate.revision()==applied.revision()){
                if(!candidate.values().snapshot().equals(applied.values().snapshot()))report(State.REJECTED,"revision_conflict");
                else report(State.APPLIED,"observed");
                return;
            }
            if(closed)return;
            if(applier.apply(candidate)){applied=candidate;report(State.APPLIED,"observed");}
            else report(State.REJECTED,"not_applied");
        }catch(YConfigStore.SchemaMismatch mismatch){report(State.REJECTED,"schema_changed");}
        catch(Exception|LinkageError failure){report(State.UNAVAILABLE,failure.getClass().getSimpleName());}
    }
    private void report(State state,String code){
        Status next;
        synchronized(this){
            if(closed)return;
            next=new Status(applied==null?-1:applied.revision(),state,code);
            if(next.equals(status))return;status=next;
        }
        try{observer.accept(next);}catch(RuntimeException|LinkageError ignored){}
    }
    /** Stops scheduling; an already executing owner callback may finish. */
    @Override public synchronized void close(){closed=true;worker.shutdownNow();status=new Status(status.appliedRevision(),State.CLOSED,"closed");}
}
