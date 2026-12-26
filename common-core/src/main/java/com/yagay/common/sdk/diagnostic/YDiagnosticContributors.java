package com.yagay.common.sdk.diagnostic;

import com.yagay.common.sdk.concurrent.YTaskScope;
import java.util.*;
import java.util.concurrent.*;

/** Register only app-owned, non-sensitive typed metrics. Never collect raw clipboard, tokens, or arbitrary files.
 * A single bounded worker and shared deadline prevent a slow collector from blocking export indefinitely. */
public final class YDiagnosticContributors implements AutoCloseable {
    @FunctionalInterface public interface Contributor { Map<String,?> collect() throws Exception; }
    private record Registration(Contributor source){}
    private final Map<String,Registration> entries=new LinkedHashMap<>();
    private final YTaskScope scope=new YTaskScope("yc-diagnostics",1,32);
    private final java.util.concurrent.atomic.AtomicBoolean collecting=new java.util.concurrent.atomic.AtomicBoolean();
    private boolean closed;
    public synchronized AutoCloseable register(String id,Contributor source){
        if(closed||id==null||!id.matches("[a-z][a-z0-9_.-]{0,63}")||entries.size()>=32||entries.containsKey(id))throw new IllegalArgumentException("contributor id or limit");
        Registration registration=new Registration(Objects.requireNonNull(source));
        entries.put(id,registration);
        return ()->{synchronized(this){if(entries.get(id)==registration)entries.remove(id);}};
    }
    public Map<String,String> collect(long timeoutMillis) {
        if(timeoutMillis<1||timeoutMillis>5000)throw new IllegalArgumentException("deadline");
        if(!collecting.compareAndSet(false,true))return Collections.singletonMap("contributor.state","BUSY");
        Map<String,Registration> snapshot;
        synchronized(this){if(closed){collecting.set(false);return Collections.singletonMap("contributor.state","CLOSED");}snapshot=new LinkedHashMap<>(entries);}
        Map<String,String> out=new TreeMap<>();
        long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        try {
            for(var e:snapshot.entrySet()){
                String prefix="contributor."+e.getKey()+".";
                long remaining=deadline-System.nanoTime();
                if(remaining<=0){out.put(prefix+"state","TIMEOUT");continue;}
                final Future<Map<String,String>> future;
                try{future=scope.submit(()->safe(e.getValue().source().collect()));}
                catch(RejectedExecutionException rejected){out.put(prefix+"state","UNAVAILABLE");continue;}
                try{
                    future.get(remaining,TimeUnit.NANOSECONDS).forEach((key,value)->out.put(prefix+"metric."+key,value));
                    out.put(prefix+"state","OK");
                }catch(TimeoutException x){future.cancel(true);out.put(prefix+"state","TIMEOUT");}
                catch(InterruptedException x){future.cancel(true);Thread.currentThread().interrupt();out.put(prefix+"state","INTERRUPTED");break;}
                catch(ExecutionException|CancellationException x){out.put(prefix+"state","FAILED");}
            }
        } finally { collecting.set(false); }
        return Collections.unmodifiableMap(out);
    }
    /** Once closed, no new collectors are accepted. Uncooperative callbacks cannot create additional workers. */
    @Override public synchronized void close(){if(!closed){closed=true;entries.clear();scope.close();}}
    private static Map<String,String> safe(Map<String,?> values){
        if(values==null||values.size()>64)throw new IllegalArgumentException("metrics limit");
        Map<String,String> result=new TreeMap<>();
        for(var e:values.entrySet()){
            Object v=e.getValue();
            if(e.getKey()==null||!e.getKey().matches("[a-z][a-z0-9_.-]{0,63}")||!(v instanceof Boolean||v instanceof Long||v instanceof Integer||v instanceof Double d&&Double.isFinite(d)))throw new IllegalArgumentException("only bounded numeric/boolean metrics");
            result.put(e.getKey(),String.valueOf(v));
        }
        return result;
    }
}
