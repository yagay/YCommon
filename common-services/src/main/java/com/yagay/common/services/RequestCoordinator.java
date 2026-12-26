package com.yagay.common.services;

import java.util.*;
import java.util.concurrent.*;

/** Per-service bounded concurrency and in-flight read deduplication; credentials and I/O belong to the caller. */
public final class RequestCoordinator<T> implements AutoCloseable {
    public record Key(String service,String accountScope,String operation,String requestIdentity,long authRevision){}
    public record Policy(int concurrency,long spacingMillis,int retryCount,long baseDelayMillis){
        public Policy{if(concurrency<1||concurrency>32||spacingMillis<0||spacingMillis>60000||retryCount<0||retryCount>5||baseDelayMillis<0||baseDelayMillis>30000)throw new IllegalArgumentException("request policy");}
    }
    @FunctionalInterface public interface Operation<T>{T run()throws Exception;}
    private final ThreadPoolExecutor workers;
    private final Policy policy;
    private final Map<String,Lane> lanes=new HashMap<>();
    private final Map<Key,CompletableFuture<T>> inflight=new HashMap<>();
    private volatile boolean closed;
    private final Set<CompletableFuture<T>> pending=new HashSet<>();
    private final class Lane{
        final Semaphore permits=new Semaphore(policy.concurrency(),true);
        long next;boolean reserved;
        synchronized long reserve(){
            long now=System.nanoTime();long wait=reserved?Math.max(0,next-now):0;
            next=now+wait+TimeUnit.MILLISECONDS.toNanos(policy.spacingMillis());reserved=true;return wait;
        }
    }
    public RequestCoordinator(Policy policy,int threads){
        if(threads<1||threads>64)throw new IllegalArgumentException("threads");
        this.policy=Objects.requireNonNull(policy);
        workers=new ThreadPoolExecutor(threads,threads,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(256));
    }
    public synchronized CompletableFuture<T> submit(Key key,boolean idempotent,Operation<T> operation,java.util.function.Predicate<Exception> retryable){
        if(closed)throw new IllegalStateException("closed");
        Objects.requireNonNull(key);Objects.requireNonNull(operation);Objects.requireNonNull(retryable);
        if(idempotent&&inflight.containsKey(key))return inflight.get(key).thenApply(x->x);
        if(!lanes.containsKey(key.service())&&lanes.size()>=64)throw new RejectedExecutionException("service limit");
        Lane lane=lanes.computeIfAbsent(key.service(),x->new Lane());
        CompletableFuture<T> result=new CompletableFuture<>();
        if(idempotent)inflight.put(key,result);pending.add(result);
        Runnable job=()->{
            T value=null;Throwable failure=null;
            try{
                for(int i=0;;i++){
                    if(closed||result.isCancelled())throw new CancellationException();
                    lane.permits.acquire();
                    try{
                        TimeUnit.NANOSECONDS.sleep(lane.reserve());
                        if(closed||result.isCancelled())throw new CancellationException();
                        value=operation.run();break;
                    }catch(Exception error){
                        if(error instanceof InterruptedException||error instanceof CancellationException||!idempotent||i>=policy.retryCount()||!retryable.test(error))throw error;
                    }finally{lane.permits.release();}
                    Thread.sleep(Math.min(60000,policy.baseDelayMillis()*(1L<<i)));
                }
            }catch(Exception|LinkageError error){if(error instanceof InterruptedException)Thread.currentThread().interrupt();failure=error;}
            catch(Error fatal){failure=fatal;throw fatal;}
            finally{
                // Remove before completing: a dependent callback may synchronously submit a fresh read.
                synchronized(this){inflight.remove(key,result);pending.remove(result);}
                if(failure==null)result.complete(value);else result.completeExceptionally(failure);
            }
        };
        try{workers.execute(job);}catch(RuntimeException error){inflight.remove(key,result);pending.remove(result);result.completeExceptionally(error);}
        CompletableFuture<T> view=result.thenApply(x->x);
        if(!idempotent)view.whenComplete((value,error)->{
            if(view.isCancelled()){
                result.cancel(false);
                if(workers.remove(job)){synchronized(this){pending.remove(result);}}
            }
        });
        return view;
    }
    public void close(){
        List<CompletableFuture<T>> cancellations;
        synchronized(this){
            if(closed)return;closed=true;
            cancellations=new ArrayList<>(pending);pending.clear();inflight.clear();
        }
        workers.shutdownNow();
        for(var f:cancellations)f.cancel(false);
    }
}
