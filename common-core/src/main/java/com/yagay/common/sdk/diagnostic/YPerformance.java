package com.yagay.common.sdk.diagnostic;

import java.util.*;

/** Opt-in aggregate counters, fixed-size registry and no user content. No background sampler. */
public final class YPerformance {
    public record Metric(long calls,long errors,long totalNanos,long maxNanos){}
    /** Fixed latency buckets in nanoseconds: <=1ms, <=4ms, <=16ms, <=50ms, <=250ms,
     * <=1s, and over 1s. No per-operation samples are retained. */
    private static final long[] LIMITS={1000000,4000000,16000000,50000000,250000000,1000000000};
    public record Latency(Metric metric,List<Long> buckets){
        public Latency{buckets=Collections.unmodifiableList(new ArrayList<>(buckets));}
    }
    private static final class Counter {long calls,errors,total,max;final long[] buckets=new long[LIMITS.length+1];}
    private final Map<String,Counter> metrics=new LinkedHashMap<>();
    private final int limit;
    private long dropped;
    public YPerformance(int limit){if(limit<1||limit>512)throw new IllegalArgumentException("limit");this.limit=limit;}
    public synchronized void record(String operation,long nanos,boolean error){
        if(operation==null||!operation.matches("[A-Za-z0-9_.-]{1,80}")||nanos<0)throw new IllegalArgumentException("metric");
        Counter c=metrics.get(operation);
        if(c==null){if(metrics.size()>=limit){if(dropped<Long.MAX_VALUE)dropped++;return;}c=new Counter();metrics.put(operation,c);}
        c.calls=saturate(c.calls,1);if(error)c.errors=saturate(c.errors,1);c.total=saturate(c.total,nanos);c.max=Math.max(c.max,nanos);
        int bucket=0;while(bucket<LIMITS.length&&nanos>LIMITS[bucket])bucket++;c.buckets[bucket]=saturate(c.buckets[bucket],1);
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
    public synchronized Map<String,Latency> latencySnapshot(){
        Map<String,Latency> out=new LinkedHashMap<>();
        metrics.forEach((key,c)->{
            List<Long> buckets=new ArrayList<>();for(long count:c.buckets)buckets.add(count);
            out.put(key,new Latency(new Metric(c.calls,c.errors,c.total,c.max),buckets));
        });
        return Collections.unmodifiableMap(out);
    }
    /** Clear a measurement window atomically after collecting it. */
    public synchronized Map<String,Latency> drainLatency(){
        Map<String,Latency> result=latencySnapshot();metrics.clear();dropped=0;return result;
    }
    public synchronized long dropped(){return dropped;}
}
