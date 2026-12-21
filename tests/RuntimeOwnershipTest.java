package com.yagay.hook;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
public final class RuntimeOwnershipTest {
    static int checks;
    static void check(boolean ok){if(!ok)throw new AssertionError("runtime ownership check "+checks);checks++;}
    public static void main(String[] args){
        var owned=new OwnedResources();var log=new ArrayList<String>();
        owned.own("a",()->log.add("a"));owned.own("b",()->{log.add("b");throw new IllegalStateException();});
        try{owned.own("a",()->{});throw new AssertionError("duplicate");}catch(IllegalStateException expected){checks++;}
        check(owned.names().equals(List.of("a","b")));
        var stop=owned.beginStop();check(!owned.active());check(owned.beginStop()==null);check(owned.names().isEmpty());
        owned.own("late",()->log.add("late"));
        check(!OwnedResources.release(stop,(name,error)->log.add("error:"+name)));check(log.equals(List.of("late","b","error:b","a")));
        var lifetime=new CallbackLifetime();check(lifetime.active());check(lifetime.requestClose());check(!lifetime.active());check(!lifetime.requestClose());check(lifetime.finishClose());check(!lifetime.finishClose());
        var listeners=new ListenerFanout<String>();listeners.add("a");listeners.add("b");check(!listeners.add("a"));
        var delivered=new ArrayList<String>();listeners.dispatch(l->{delivered.add(l);if(l.equals("a")){listeners.remove("b");throw new IllegalStateException();}},e->delivered.add("error"));
        check(delivered.equals(List.of("a","error","b")));check(listeners.snapshot().equals(List.of("a")));
        var events=new ArrayList<ModuleCallbackGuard.Event>();var cleanup=new AtomicInteger();
        var guard=new ModuleCallbackGuard(2,cleanup::incrementAndGet,(event,error)->events.add(event));
        guard.run(()->{throw new IllegalStateException();});check(guard.active());
        guard.run(()->{});guard.run(()->{throw new IllegalStateException();});check(guard.active());
        guard.run(()->{throw new IllegalStateException();});check(!guard.active());check(cleanup.get()==1);
        check(guard.snapshot().failures()==3);check(guard.snapshot().calls()==4);check(guard.snapshot().isolated());
        guard.close();guard.run(()->{throw new AssertionError();});check(guard.snapshot().closed());check(cleanup.get()==1);
        check(events.equals(List.of(ModuleCallbackGuard.Event.FIRST_CALL,ModuleCallbackGuard.Event.FIRST_ERROR,ModuleCallbackGuard.Event.ISOLATED)));
        var fatal=new ModuleCallbackGuard(2,()->{},(event,error)->{});
        try{fatal.run(()->{throw new OutOfMemoryError();});throw new AssertionError();}catch(OutOfMemoryError expected){checks++;}
        check(fatal.snapshot().failures()==0);
        var calls=new AtomicInteger();
        var checked=new ModuleCallbackGuard(2,calls::incrementAndGet,(event,error)->{});
        check(checked.call(()->"ok","fallback").equals("ok"));
        check(checked.call(()->{throw new ReflectiveOperationException();},"fallback").equals("fallback"));
        check(checked.active());
        check(checked.call(()->{throw new ReflectiveOperationException();},"fallback").equals("fallback"));
        check(!checked.active()&&calls.get()==1);
        check(checked.call(()->{throw new AssertionError();},"disabled").equals("disabled"));
        var queue=new OwnedDeadlineQueue<Object>();Object x=new Object(),y=new Object();Runnable task=()->{};
        queue.schedule(x,task,10);queue.schedule(y,task,20);check(queue.nextAt()==10);
        var old=queue.ready(10).get(0);queue.schedule(x,task,30);check(!queue.claim(old));check(queue.nextAt()==20);
        queue.cancelOwner(y);check(queue.nextAt()==30);queue.cancel(task);check(queue.nextAt()==null);
        queue.schedule(x,task,40);queue.schedule(y,task,40);check(queue.ready(40).size()==2);queue.clear();check(queue.nextAt()==null);
        System.out.println(checks+" runtime ownership checks passed");
    }
}
