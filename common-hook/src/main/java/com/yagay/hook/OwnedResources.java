package com.yagay.hook;

import com.yagay.hook.internal.Api29;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

/** Terminal owner ledger: detach once, then release outside the lock in reverse order. */
public final class OwnedResources {
    public record Release(String name,Runnable action){}
    private final LinkedHashMap<String,Runnable> owned=new LinkedHashMap<>();
    private volatile boolean active=true;
    public boolean active(){return active;}
    public void own(String name,Runnable action){
        Objects.requireNonNull(name);Objects.requireNonNull(action);
        synchronized(this){
            if(active){if(owned.putIfAbsent(name,action)!=null)throw new IllegalStateException("duplicate resource owner: "+name);return;}
        }
        action.run();
    }
    public synchronized void forget(String name){owned.remove(name);}
    public synchronized List<String> names(){return Api29.copyList(owned.keySet());}
    /** Null means another caller already initiated terminal stop. */
    public synchronized List<Release> beginStop(){
        if(!active)return null;
        active=false;
        var copy=new ArrayList<Release>(owned.size());
        owned.forEach((name,action)->copy.add(new Release(name,action)));
        owned.clear();Collections.reverse(copy);return Api29.copyList(copy);
    }
    public static boolean release(List<Release> releases,BiConsumer<String,Throwable> failed){
        boolean ok=true;
        for(var entry:releases){
            if(!CallbackBoundary.run(entry.action(),error->failed.accept(entry.name(),error)))ok=false;
        }
        return ok;
    }
}
