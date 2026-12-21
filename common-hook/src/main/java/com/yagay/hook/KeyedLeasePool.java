package com.yagay.hook;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** Lazy resource leases, serialized use and last-owner release. Caller defines stable resource identity
 * and cleans up any partially allocated resources if its factory throws. No idle resource caching. */
public final class KeyedLeasePool<K,R> {
    public record Snapshot(long opens,long reused,long uses,int active,long releaseFailures){}
    private final Function<K,R> factory;
    private final Consumer<R> release;
    private final HashMap<K,Slot<R>> slots=new HashMap<>();
    private final HashSet<K> opening=new HashSet<>();
    private long opens,reused,uses,releaseFailures;
    private static final class Slot<R>{final R value;int leases;Slot(R value){this.value=value;}}
    public KeyedLeasePool(Function<K,R> factory,Consumer<R> release){
        this.factory=Objects.requireNonNull(factory);this.release=Objects.requireNonNull(release);
    }
    public Lease open(K key){return new Lease(Objects.requireNonNull(key));}
    public synchronized Snapshot snapshot(){return new Snapshot(opens,reused,uses,slots.size(),releaseFailures);}
    public final class Lease implements AutoCloseable {
        private final K key;
        private Slot<R> slot;
        private boolean closed,using;
        private Lease(K key){this.key=key;}
        private Slot<R> acquire(){
            if(slot!=null)return slot;
            var existing=slots.get(key);
            if(existing!=null){existing.leases++;reused++;return slot=existing;}
            if(!opening.add(key))throw new IllegalStateException("resource acquisition reentered");
            try{
                var created=new Slot<>(Objects.requireNonNull(factory.apply(key)));
                created.leases=1;slots.put(key,created);opens++;return slot=created;
            }finally{opening.remove(key);}
        }
        public <T> T use(Function<R,T> action){
            final Slot<R> current;
            synchronized(KeyedLeasePool.this){
                if(closed||using)throw new IllegalStateException("lease unavailable");
                using=true;
                try{current=acquire();}catch(RuntimeException|LinkageError e){using=false;throw e;}
            }
            try{
                T result;
                synchronized(current){result=action.apply(current.value);}
                synchronized(KeyedLeasePool.this){uses++;}
                return result;
            }finally{synchronized(KeyedLeasePool.this){using=false;}}
        }
        @Override public void close(){
            final Slot<R> old;
            synchronized(KeyedLeasePool.this){
                if(closed)return;
                if(using)throw new IllegalStateException("cannot close lease inside use");
                closed=true;
                if(slot==null)return;
                old=slot;slot=null;
                if(--old.leases!=0)return;
                slots.remove(key,old);opening.add(key);
            }
            try{release.accept(old.value);}
            catch(RuntimeException|LinkageError error){synchronized(KeyedLeasePool.this){releaseFailures++;}throw error;}
            finally{synchronized(KeyedLeasePool.this){opening.remove(key);}}
        }
    }
}
