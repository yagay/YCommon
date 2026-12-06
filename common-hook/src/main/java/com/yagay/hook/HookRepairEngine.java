package com.yagay.hook;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;

/** Process-owned registrations. Repair never overlaps an old physical registration. */
public final class HookRepairEngine {
    public interface Handle { void unhook(); }
    public interface Factory { Handle install(Runnable failed, boolean repairing) throws Exception; }
    private final LinkedHashMap<String,Ticket> entries=new LinkedHashMap<>();
    private final Consumer<Runnable> scheduler;
    private final Consumer<String> reporter;
    private volatile boolean closed;
    public HookRepairEngine(Consumer<Runnable> scheduler,Consumer<String> reporter){this.scheduler=scheduler;this.reporter=reporter;}
    public Ticket install(String key,Factory factory,boolean repair){
        Ticket ticket;
        synchronized(this){
            if(closed)throw new IllegalStateException("registry closed");
            if(entries.containsKey(key))throw new IllegalStateException("duplicate hook: "+key);
            ticket=new Ticket(key,factory,repair);entries.put(key,ticket);
        }
        try{ticket.start();return ticket;}
        catch(RuntimeException|LinkageError e){ticket.unhook();throw e;}
    }
    private void remove(Ticket t){synchronized(this){entries.remove(t.key,t);}}
    private void report(String s){try{reporter.accept(s);}catch(RuntimeException|LinkageError ignored){}}
    public final class Ticket implements Handle {
        final String key; final Factory factory; final boolean repair;
        Handle handle; boolean stopped,installing,early;
        final com.yagay.hook.CallbackEpoch generation=new com.yagay.hook.CallbackEpoch();
        final com.yagay.hook.RepairPermit permit=new com.yagay.hook.RepairPermit();
        Ticket(String key,Factory factory,boolean repair){this.key=key;this.factory=factory;this.repair=repair;}
        synchronized void start(){attach(false);}
        private void attach(boolean retry){
            if(stopped||closed)throw new IllegalStateException("registration closed");
            long token=generation.advance();installing=true;early=false;
            try{
                handle=java.util.Objects.requireNonNull(factory.install(()->failed(token),retry));
                report(key+" installed generation="+token);
            }catch(Exception e){throw new IllegalStateException("install failed: "+key,e);}
            finally{installing=false;}
            if(early)failed(token);
        }
        synchronized void failed(long token){
            if(stopped||closed||!generation.valid(token)||!repair)return;
            if(installing){early=true;return;}
            if(!permit.reserve())return;
            report(key+" repair queued generation="+token);
            try{scheduler.accept(()->recover(token));}
            catch(RuntimeException|LinkageError e){permit.cancel();report(key+" repair scheduling failed");}
        }
        synchronized void recover(long token){
            if(stopped||closed||!generation.valid(token)||!permit.claim())return;
            // Invalidate old failure signals before the physical release.
            generation.advance();
            try{
                if(handle==null)throw new IllegalStateException("missing old handle");
                handle.unhook();handle=null;
            }catch(RuntimeException|LinkageError e){report(key+" unhook failed; no duplicate install");return;}
            if(stopped||closed)return;
            try{attach(true);report(key+" repair registered generation="+generation.current()+" (effect unverified)");}catch(RuntimeException|LinkageError e){report(key+" repair failed: "+e.getClass().getSimpleName());}
        }
        @Override public synchronized void unhook(){
            stopped=true;permit.cancel();generation.advance();
            if(handle!=null){handle.unhook();handle=null;}
            remove(this);
        }
        public synchronized String status(){return "generation="+generation.current()+" installed="+(handle!=null)+" repairAttempted="+permit.attempted()+" queued="+permit.queued()+" stopped="+stopped;}
    }
    public boolean close(){
        List<Ticket> copy;
        synchronized(this){closed=true;copy=List.copyOf(entries.values());}
        boolean ok=true;
        for(Ticket t:copy)try{t.unhook();}catch(RuntimeException|LinkageError e){ok=false;report(t.key+" release failed");}
        return ok;
    }
    public String summary(){
        List<Ticket> copy;
        synchronized(this){copy=List.copyOf(entries.values());}
        var b=new StringBuilder("\nUnified registry: closed="+closed+" owned="+copy.size()+"\n");
        for(Ticket t:copy)b.append(t.key).append(": ").append(t.status()).append('\n');
        return b.toString();
    }
}
