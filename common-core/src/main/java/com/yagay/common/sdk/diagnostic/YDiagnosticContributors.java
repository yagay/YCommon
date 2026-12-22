package com.yagay.common.sdk.diagnostic;

import com.yagay.common.sdk.concurrent.YTaskScope;
import java.util.*;
import java.util.concurrent.*;

/** Register only app-owned, non-sensitive typed metrics. Never collect raw clipboard, tokens, or arbitrary files.
 * A single bounded worker and shared deadline prevent a slow collector from blocking export indefinitely. */
public final class YDiagnosticContributors {
    @FunctionalInterface public interface Contributor { Map<String,?> collect() throws Exception; }
    private final Map<String,Contributor> entries=new LinkedHashMap<>();
    public synchronized AutoCloseable register(String id,Contributor source){
        if(id==null||!id.matches("[a-z][a-z0-9_.-]{0,63}")||entries.size()>=32||entries.containsKey(id))throw new IllegalArgumentException("contributor id or limit");
        entries.put(id,Objects.requireNonNull(source));
        return ()->{synchronized(this){entries.remove(id,source);}};
    }
    public Map<String,String> collect(long timeoutMillis) {
        if(timeoutMillis<1||timeoutMillis>5000)throw new IllegalArgumentException("deadline");
        Map<String,Contributor> snapshot; synchronized(this){snapshot=new LinkedHashMap<>(entries);}
        Map<String,String> out=new TreeMap<>();
        long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        try(YTaskScope scope=new YTaskScope("yc-diagnostics",1,32)){
            for(var e:snapshot.entrySet()){
                String prefix="contributor."+e.getKey()+".";
                long remaining=deadline-System.nanoTime();
                if(remaining<=0){out.put(prefix+"state","TIMEOUT");continue;}
                var future=scope.submit(()->safe(e.getValue().collect()));
                try{
                    future.get(remaining,TimeUnit.NANOSECONDS).forEach((key,value)->out.put(prefix+"metric."+key,value));
                    out.put(prefix+"state","OK");
                }catch(TimeoutException x){future.cancel(true);out.put(prefix+"state","TIMEOUT");}
                catch(InterruptedException x){future.cancel(true);Thread.currentThread().interrupt();out.put(prefix+"state","INTERRUPTED");break;}
                catch(ExecutionException x){out.put(prefix+"state","FAILED");}
            }
        }
        return Collections.unmodifiableMap(out);
    }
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
