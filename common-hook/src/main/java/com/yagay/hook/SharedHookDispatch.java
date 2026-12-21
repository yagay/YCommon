package com.yagay.hook;

import com.yagay.hook.internal.Api29;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/** One physical subscription per key; framework-independent ordered logical leases.
 * The host supplies its chain adapter and exactly-once dispatch implementation.
 * In-flight calls use an immutable subscriber snapshot. */
public final class SharedHookDispatch<K,H,C> {
    @FunctionalInterface public interface Handle { void unhook(); }
    @FunctionalInterface public interface Invocation<C> { Object invoke(C chain)throws Throwable; }
    @FunctionalInterface public interface Installer<K,C> { Handle install(K key,Invocation<C> dispatcher); }
    @FunctionalInterface public interface Dispatcher<H,C> { Object dispatch(List<H> hooks,C chain)throws Throwable; }
    public record Snapshot(int methods,int subscribers,int shared,int releaseUncertain){}
    private record Entry<H>(int priority,long sequence,H hook){}
    private final Installer<K,C> installer;
    private final Dispatcher<H,C> dispatcher;
    private final LinkedHashMap<K,Slot> slots=new LinkedHashMap<>();
    private final RegistrationGate<K> gate=new RegistrationGate<>();
    private long sequence;
    private final class Slot {
        List<Entry<H>> entries=Api29.list();
        volatile List<H> published=Api29.list();
        Handle physical;
        boolean releaseUncertain,transition;
        void publish(List<Entry<H>> next){
            entries=Api29.copyList(next);
            var hooks=new ArrayList<H>(next.size());
            for(var entry:next)hooks.add(entry.hook());
            published=Api29.copyList(hooks);
        }
        Object invoke(C chain)throws Throwable{return dispatcher.dispatch(published,chain);}
    }
    public SharedHookDispatch(Installer<K,C> installer,Dispatcher<H,C> dispatcher){
        this.installer=Objects.requireNonNull(installer);this.dispatcher=Objects.requireNonNull(dispatcher);
    }
    public Handle subscribe(K key,int priority,H hook){
        Objects.requireNonNull(key);Objects.requireNonNull(hook);
        final Entry<H> entry;final Slot slot;
        synchronized(this){
            entry=new Entry<>(priority,++sequence,hook);
            Slot existing=slots.get(key);
            if(existing!=null){
                if(existing.transition||existing.releaseUncertain)throw new IllegalStateException("physical transition pending or uncertain");
                var copy=new ArrayList<>(existing.entries);copy.add(entry);
                copy.sort(Comparator.comparingInt(Entry<H>::priority).thenComparingLong(Entry<H>::sequence));
                existing.publish(copy);
                return ()->remove(key,existing,entry);
            }
            if(gate.begin(key)!=RegistrationGate.Result.RESERVED)throw new IllegalStateException("physical registration pending");
            slot=new Slot();slot.transition=true;slot.publish(Api29.list(entry));slots.put(key,slot);
        }
        try{
            Handle handle=Objects.requireNonNull(installer.install(key,slot::invoke));
            synchronized(this){slot.physical=handle;gate.commit(key);slot.transition=false;}
        }catch(RuntimeException|LinkageError failure){
            synchronized(this){slot.publish(Api29.list());slots.remove(key,slot);gate.abort(key);}
            throw failure;
        }
        return ()->remove(key,slot,entry);
    }
    private void remove(K key,Slot slot,Entry<H> entry){
        synchronized(this){
            if(slots.get(key)!=slot||!slot.entries.contains(entry))return;
            if(slot.transition)throw new IllegalStateException("physical transition pending");
            if(slot.entries.size()>1){
                var copy=new ArrayList<>(slot.entries);copy.remove(entry);slot.publish(copy);return;
            }
            slot.transition=true;
            // Gate new invocations while releasing; keep the entry for explicit release retry.
            slot.published=Api29.list();
        }
        try{slot.physical.unhook();}
        catch(RuntimeException|LinkageError failure){
            synchronized(this){slot.releaseUncertain=true;slot.transition=false;}
            throw failure;
        }
        synchronized(this){slot.publish(Api29.list());slots.remove(key,slot);gate.released(key);slot.transition=false;}
    }
    public synchronized Snapshot snapshot(){
        int subscribers=0,shared=0,uncertain=0;
        for(var slot:slots.values()){
            subscribers+=slot.entries.size();if(slot.entries.size()>1)shared++;
            if(slot.releaseUncertain)uncertain++;
        }
        return new Snapshot(slots.size(),subscribers,shared,uncertain);
    }
    public String summary(){
        var s=snapshot();
        return "\nPhysical dispatch: methods="+s.methods()+" subscribers="+s.subscribers()+" shared="+s.shared()+" releaseUncertain="+s.releaseUncertain()+"\n";
    }
}
