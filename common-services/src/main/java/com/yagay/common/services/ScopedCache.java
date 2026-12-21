package com.yagay.common.services;

import java.util.*;
import java.util.function.Supplier;

/** Bounded in-memory LRU with explicit namespace and revision, not a permanent business-data store. */
public final class ScopedCache<K,V> {
    public record Stats(long hits,long misses,long evictions,int size){}
    private record Key<K>(String scope,long revision,K key){}
    private record Value<V>(V value,long expires){}
    private final int limit;
    private final LinkedHashMap<Key<K>,Value<V>> entries=new LinkedHashMap<>(16,.75f,true);
    private long hits,misses,evictions;
    public ScopedCache(int limit){if(limit<1)throw new IllegalArgumentException("capacity");this.limit=limit;}
    public synchronized V get(String scope,long revision,K key){
        Key<K> id=new Key<>(scope,revision,key);Value<V> value=entries.get(id);
        if(value==null||System.nanoTime()-value.expires()>=0){entries.remove(id);misses++;return null;}
        hits++;return value.value();
    }
    public synchronized void put(String scope,long revision,K key,V value,long ttlMillis){
        if(ttlMillis<1||ttlMillis>365L*24*3600*1000)throw new IllegalArgumentException("TTL");
        entries.put(new Key<>(Objects.requireNonNull(scope),revision,Objects.requireNonNull(key)),new Value<>(Objects.requireNonNull(value),System.nanoTime()+java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(ttlMillis)));
        while(entries.size()>limit){var it=entries.keySet().iterator();it.next();it.remove();evictions++;}
    }
    public synchronized void invalidateScope(String scope){entries.keySet().removeIf(k->Objects.equals(k.scope(),scope));}
    public synchronized void clear(){entries.clear();}
    /** Remove expired values without changing cache hit/miss counters. */
    public synchronized int pruneExpired(){
        int before=entries.size();long now=System.nanoTime();entries.values().removeIf(value->now-value.expires()>=0);return before-entries.size();
    }
    public synchronized Stats stats(){return new Stats(hits,misses,evictions,entries.size());}
}
