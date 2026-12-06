package com.yagay.hook;
import java.lang.ref.WeakReference;
import java.util.function.Predicate;

/** Temporary, scope-owned reveal state; never changes persisted settings.
 * The host applies/restores only its own control mutations. */
public final class ScopedReveal<T> {
    private WeakReference<T> owner=new WeakReference<>(null);
    private long revision;
    public synchronized boolean revealed(T current,Predicate<T> alive){
        T value=owner.get();return value!=null&&value==current&&alive.test(value);
    }
    public synchronized long revision(){return revision;}
    public synchronized boolean toggle(T current,Predicate<T> alive){
        if(current==null||!alive.test(current))return false;
        boolean show=!revealed(current,alive);owner=new WeakReference<>(show?current:null);revision++;return show;
    }
    public synchronized void clear(){if(owner.get()!=null){owner.clear();revision++;}}
    public synchronized void clearOwner(T current){if(owner.get()==current)clear();}
}
