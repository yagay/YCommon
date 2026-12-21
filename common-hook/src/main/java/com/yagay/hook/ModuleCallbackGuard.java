package com.yagay.hook;
import java.util.Objects;
/** Module-only callback guard. A closed guard releases callback ownership but retains scalar evidence. */
public final class ModuleCallbackGuard {
    public enum Event { FIRST_CALL, FIRST_ERROR, ISOLATED, CLEANUP_FAILED }
    @FunctionalInterface public interface Reporter { void report(Event event,Throwable error); }
    public record Snapshot(long calls,long failures,boolean active,boolean isolated,boolean closed){}
    private final FailureFuse fuse;
    private Runnable cleanup;
    private Reporter reporter;
    private boolean closed;
    private long calls,failures;
    public ModuleCallbackGuard(int threshold,Runnable cleanup,Reporter reporter){
        fuse=new FailureFuse(threshold);this.cleanup=Objects.requireNonNull(cleanup);this.reporter=Objects.requireNonNull(reporter);
    }
    public synchronized boolean active(){return !closed&&!fuse.open();}
    public synchronized Snapshot snapshot(){return new Snapshot(calls,failures,active(),fuse.open(),closed);}
    public synchronized void close(){closed=true;cleanup=null;reporter=null;}
    private static void report(Reporter sink,Event event,Throwable error){
        if(sink!=null)CallbackBoundary.run(()->sink.report(event,error),ignored->{});
    }
    @FunctionalInterface public interface CheckedSupplier<T>{ T get() throws Exception; }
    /** Supply a fallback only for module-owned work, never the native invocation. */
    public synchronized <T> T call(CheckedSupplier<T> action,T fallback){
        if(!active())return fallback;
        Reporter sink=reporter;
        if(++calls==1)report(sink,Event.FIRST_CALL,null);
        try{
            T result=action.get();fuse.success();return result;
        }catch(Exception|LinkageError error){
            if(++failures==1)report(sink,Event.FIRST_ERROR,error);
            if(fuse.failure()){
                report(sink,Event.ISOLATED,error);
                Runnable release=cleanup;cleanup=null;
                if(release!=null)CallbackBoundary.run(release,e->report(sink,Event.CLEANUP_FAILED,e));
            }
            return fallback;
        }
    }
    public void run(Runnable action){call(()->{action.run();return null;},null);}
}
