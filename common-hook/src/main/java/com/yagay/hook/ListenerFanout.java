package com.yagay.hook;

import com.yagay.hook.internal.Api29;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
/** Ordered listener snapshots, without holding the listener lock during callbacks. */
public final class ListenerFanout<L> {
    private final LinkedHashSet<L> listeners=new LinkedHashSet<>();
    public synchronized boolean add(L listener){return listeners.add(Objects.requireNonNull(listener));}
    public synchronized boolean remove(L listener){return listeners.remove(listener);}
    public synchronized int size(){return listeners.size();}
    public synchronized boolean isEmpty(){return listeners.isEmpty();}
    public synchronized List<L> snapshot(){return Api29.copyList(listeners);}
    public void dispatch(Consumer<L> callback,Consumer<Throwable> failed){
        for(L listener:snapshot())CallbackBoundary.run(()->callback.accept(listener),failed);
    }
}
