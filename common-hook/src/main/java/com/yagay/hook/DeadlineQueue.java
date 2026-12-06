package com.yagay.hook;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Predicate;

/** Main-thread queue; caller owns scheduling and lifecycle. Replacement policy is explicit. */
public final class DeadlineQueue<K,V> {
    public enum Policy { LATEST, EARLIEST }
    public record Entry<K,V>(K key,long at,V value) {}
    private final LinkedHashMap<K,Entry<K,V>> entries=new LinkedHashMap<>();
    public void put(K key,long at,V value,Policy policy) {
        Entry<K,V> prior=entries.get(key);
        if(prior!=null&&policy==Policy.EARLIEST)at=Math.min(at,prior.at());
        entries.put(key,new Entry<>(key,at,value));
    }
    public boolean contains(K key){return entries.containsKey(key);}
    public void cancel(K key){entries.remove(key);}
    public void cancelIf(Predicate<V> predicate){entries.values().removeIf(e->predicate.test(e.value()));}
    public void clear(){entries.clear();}
    public Long nextAt(){
        Long next=null;
        for(var e:entries.values())if(next==null||e.at()<next)next=e.at();
        return next;
    }
    public List<Entry<K,V>> ready(long now){
        List<Entry<K,V>> out=new ArrayList<>();
        for(var e:entries.values())if(e.at()<=now)out.add(e);
        return out;
    }
    /** A reentrant replacement must never be removed by a stale snapshot. */
    public boolean claim(Entry<K,V> e){
        if(entries.get(e.key())!=e)return false;
        entries.remove(e.key());return true;
    }
    public V takeEarliestReady(long now){
        Entry<K,V> first=null;
        for(var e:entries.values())if(first==null||e.at()<first.at())first=e;
        return first!=null&&first.at()<=now&&claim(first)?first.value():null;
    }
}
