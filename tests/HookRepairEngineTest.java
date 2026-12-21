package com.yagay.hook;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;

public final class HookRepairEngineTest {
    static int checks;
    static void check(boolean ok){if(!ok)throw new AssertionError("registry check "+checks);checks++;}
    public static void main(String[] args){
        var queue=new ArrayDeque<Runnable>();var log=new ArrayList<String>();var registry=new HookRepairEngine(queue::add,log::add);
        var opened=new ArrayList<Runnable>();var installs=new AtomicInteger();var live=new AtomicInteger();var removals=new AtomicInteger();
        HookRepairEngine.Factory factory=(failure,repair)->{check(live.get()==0);check(repair==(installs.get()>0));installs.incrementAndGet();live.incrementAndGet();opened.add(failure);return ()->{check(live.decrementAndGet()==0);removals.incrementAndGet();};};
        var ticket=registry.install("a",factory,true);check(installs.get()==1);check(live.get()==1);check(ticket.snapshot().phase()==HookRepairEngine.Phase.REGISTERED);
        try{registry.install("a",factory,true);throw new AssertionError("duplicate");}catch(IllegalStateException expected){checks++;}
        opened.get(0).run();opened.get(0).run();check(queue.size()==1);check(ticket.snapshot().phase()==HookRepairEngine.Phase.REPAIR_QUEUED);queue.remove().run();check(ticket.snapshot().phase()==HookRepairEngine.Phase.REPAIRED_REGISTERED);check(installs.get()==2);check(removals.get()==1);check(live.get()==1);
        opened.get(0).run();opened.get(1).run();check(queue.isEmpty());check(ticket.status().contains("repairAttempted=true"));check(ticket.snapshot().phase()==HookRepairEngine.Phase.ISOLATED);
        ticket.unhook();check(ticket.snapshot().phase()==HookRepairEngine.Phase.RELEASED);check(registry.snapshots().isEmpty());check(live.get()==0);check(removals.get()==2);check(registry.summary().contains("owned=0"));
        // A queued stale repair must not run after explicit unregister or terminal close.
        var late=new ArrayList<Runnable>();var t=registry.install("b",(f,r)->{late.add(f);return ()->{};},true);late.get(0).run();check(queue.size()==1);t.unhook();queue.remove().run();check(late.size()==1);
        registry.install("c",(f,r)->{late.add(f);return ()->{};},false);late.get(1).run();check(queue.isEmpty());check(registry.close());check(registry.summary().contains("closed=true"));
        try{registry.install("d",factory,true);throw new AssertionError("closed");}catch(IllegalStateException expected){checks++;}
        var r2=new HookRepairEngine(queue::add,log::add);var first=new ArrayList<Runnable>();var tries=new AtomicInteger();
        r2.install("broken",(f,r)->{tries.incrementAndGet();first.add(f);return ()->{throw new IllegalStateException("unhook failed");};},true);first.get(0).run();queue.remove().run();check(tries.get()==1);check(r2.snapshots().get(0).phase()==HookRepairEngine.Phase.RELEASE_FAILED);check(r2.snapshots().get(0).handleOwned());check(!r2.close());check(r2.summary().contains("owned=1"));
        var r3=new HookRepairEngine(queue::add,log::add);
        try{r3.install("bad",(f,r)->{throw new IllegalArgumentException();},true);throw new AssertionError();}catch(IllegalStateException expected){checks++;}check(r3.summary().contains("owned=0"));
        var early=new AtomicInteger();r3.install("early",(f,r)->{early.incrementAndGet();if(!r)f.run();return ()->{};},true);check(queue.size()==1);queue.remove().run();check(early.get()==2);check(r3.close());
        var rejected=new HookRepairEngine(task->{throw new java.util.concurrent.RejectedExecutionException();},log::add);
        var rejectedSignals=new ArrayList<Runnable>();
        var rt=rejected.install("rejected",(f,r)->{rejectedSignals.add(f);return ()->{};},true);
        rejectedSignals.get(0).run();check(rt.snapshot().phase()==HookRepairEngine.Phase.SCHEDULE_FAILED);
        check(rt.snapshot().handleOwned());check(rejected.close());
        var failedRepair=new HookRepairEngine(queue::add,log::add);
        var signals=new ArrayList<Runnable>();
        var ft=failedRepair.install("repair-failure",(f,r)->{if(r)throw new IllegalStateException();signals.add(f);return ()->{};},true);
        signals.get(0).run();queue.remove().run();check(ft.snapshot().phase()==HookRepairEngine.Phase.REPAIR_FAILED);check(!ft.snapshot().handleOwned());check(failedRepair.close());
        System.out.println(checks+" unified registry checks passed");
    }
}
