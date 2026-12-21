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
        volatile List<Entry<H>> entries=Api29.list();
        Handle physical;
        boolean releaseUncertain;
        Object invoke(C chain)throws Throwable{
            var snapshot=entries;
            var hooks=new ArrayList<H>(snapshot.size());
            for(var entry:snapshot)hooks.add(entry.hook());
            return dispatcher.dispatch(Api29.copyList(hooks),chain);
        }
    }
    public SharedHookDispatch(Installer<K,C> installer,Dispatcher<H,C> dispatcher){
        this.installer=Objects.requireNonNull(installer);this.dispatcher=Objects.requireNonNull(dispatcher);
    }
    public synchronized Handle subscribe(K key,int priority,H hook){
        Objects.requireNonNull(key);Objects.requireNonNull(hook);
        var entry=new Entry<>(priority,++sequence,hook);
        Slot slot=slots.get(key);
        if(slot==null){
            if(gate.begin(key)!=RegistrationGate.Result.RESERVED)
                throw new IllegalStateException("physical registration pending or installed");
            slot=new Slot();slot.entries=Api29.list(entry);
            try{
                slot.physical=Objects.requireNonNull(installer.install(key,slot::invoke));
                gate.commit(key);slots.put(key,slot);
            }catch(RuntimeException|LinkageError failure){
                slot.entries=Api29.list();
                throw failure;
            }finally{gate.abort(key);}
        }else{
            if(slot.releaseUncertain)throw new IllegalStateException("physical release status unknown");
            var copy=new ArrayList<>(slot.entries);copy.add(entry);
            copy.sort(Comparator.comparingInt(Entry<H>::priority).thenComparingLong(Entry<H>::sequence));
            slot.entries=Api29.copyList(copy);
        }
        Slot owner=slot;
        return ()->remove(key,owner,entry);
    }
    private synchronized void remove(K key,Slot slot,Entry<H> entry){
        if(slots.get(key)!=slot||!slot.entries.contains(entry))return;
        if(slot.entries.size()==1){
            // Preserve ownership after an uncertain release; never create a duplicate hook.
            try{slot.physical.unhook();}catch(RuntimeException|LinkageError failure){slot.releaseUncertain=true;throw failure;}
            slot.entries=Api29.list();slots.remove(key,slot);gate.released(key);
        }else{
            var copy=new ArrayList<>(slot.entries);copy.remove(entry);slot.entries=Api29.copyList(copy);
        }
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
