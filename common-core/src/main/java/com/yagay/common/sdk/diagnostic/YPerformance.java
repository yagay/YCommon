package com.yagay.common.sdk.diagnostic;

import java.util.*;

/** Opt-in aggregate counters, fixed-size registry and no user content. No background sampler. */
public final class YPerformance {
    public record Metric(long calls,long errors,long totalNanos,long maxNanos){}
    private static final class Counter {long calls,errors,total,max;}
    private final Map<String,Counter> metrics=new LinkedHashMap<>();
    private final int limit;
    private long dropped;
    public YPerformance(int limit){if(limit<1||limit>512)throw new IllegalArgumentException("limit");this.limit=limit;}
    public synchronized void record(String operation,long nanos,boolean error){
        if(operation==null||!operation.matches("[A-Za-z0-9_.-]{1,80}")||nanos<0)throw new IllegalArgumentException("metric");
        Counter c=metrics.get(operation);
        if(c==null){if(metrics.size()>=limit){if(dropped<Long.MAX_VALUE)dropped++;return;}c=new Counter();metrics.put(operation,c);}
        c.calls=saturate(c.calls,1);if(error)c.errors=saturate(c.errors,1);c.total=saturate(c.total,nanos);c.max=Math.max(c.max,nanos);
    }
    /** Measure a caller-owned operation without changing its exception or return contract. */
    public <T> T measure(String operation,java.util.concurrent.Callable<T> work)throws Exception{
        Objects.requireNonNull(work);
        if(operation==null||!operation.matches("[A-Za-z0-9_.-]{1,80}"))throw new IllegalArgumentException("metric");
        long start=System.nanoTime();boolean error=true;
        try{T result=work.call();error=false;return result;}
        finally{record(operation,Math.max(0,System.nanoTime()-start),error);}
    }
    private static long saturate(long a,long b){return Long.MAX_VALUE-a<b?Long.MAX_VALUE:a+b;}
    public synchronized Map<String,Metric> snapshot(){
        Map<String,Metric> out=new LinkedHashMap<>();
        metrics.forEach((key,c)->out.put(key,new Metric(c.calls,c.errors,c.total,c.max)));
        return Collections.unmodifiableMap(out);
    }
    public synchronized long dropped(){return dropped;}
}
