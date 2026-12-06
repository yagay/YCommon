package com.yagay.hook;

import java.util.concurrent.atomic.AtomicReference;

/** Exact reference ownership. An equal-valued replacement is a different request. */
public final class IdentitySlot<T> {
    private final AtomicReference<T> active=new AtomicReference<>();
    public T current(){return active.get();}
    public boolean begin(T request){return active.compareAndSet(null,java.util.Objects.requireNonNull(request));}
    public boolean finish(T request){return request!=null&&active.compareAndSet(request,null);}
    public T replace(T request){return active.getAndSet(java.util.Objects.requireNonNull(request));}
    public T reset(){return active.getAndSet(null);}
}
