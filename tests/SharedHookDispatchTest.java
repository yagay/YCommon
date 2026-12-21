package com.yagay.hook;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
public final class SharedHookDispatchTest {
    static int checks;
    static void check(boolean ok){if(!ok)throw new AssertionError("dispatch check "+checks);checks++;}
    public static void main(String[] args)throws Throwable{
        var installed=new HashMap<String,SharedHookDispatch.Invocation<String>>();
        var opens=new AtomicInteger();var closes=new AtomicInteger();
        var engine=new SharedHookDispatch<String,String,String>((key,call)->{
            check(!installed.containsKey(key));installed.put(key,call);opens.incrementAndGet();
            return ()->{check(installed.remove(key,call));closes.incrementAndGet();};
        },(hooks,chain)->String.join(",",hooks)+":"+chain);
        var a=engine.subscribe("k",10,"a");var b=engine.subscribe("k",-10,"b");var c=engine.subscribe("k",10,"c");
        check(opens.get()==1);check(engine.snapshot().subscribers()==3);
        check(installed.get("k").invoke("host").equals("b,a,c:host"));
        b.unhook();b.unhook();check(installed.get("k").invoke("host").equals("a,c:host"));
        check(closes.get()==0);a.unhook();c.unhook();check(closes.get()==1);check(engine.snapshot().methods()==0);
        var next=engine.subscribe("k",0,"next");a.unhook();check(engine.snapshot().subscribers()==1);next.unhook();
        var attempts=new AtomicInteger();
        var uncertain=new SharedHookDispatch<String,String,String>((key,call)->{attempts.incrementAndGet();return ()->{throw new IllegalStateException();};},(hooks,chain)->null);
        var bad=uncertain.subscribe("x",0,"x");
        try{bad.unhook();throw new AssertionError("release");}catch(IllegalStateException expected){checks++;}
        check(uncertain.snapshot().releaseUncertain()==1);
        try{uncertain.subscribe("x",0,"y");throw new AssertionError("duplicate");}catch(IllegalStateException expected){checks++;}
        check(attempts.get()==1);
        var retryCount=new AtomicInteger();
        var retry=new SharedHookDispatch<String,String,String>((key,call)->{if(retryCount.incrementAndGet()==1)throw new IllegalStateException();return ()->{};},(hooks,chain)->null);
        try{retry.subscribe("k",0,"a");throw new AssertionError("install");}catch(IllegalStateException expected){checks++;}
        check(retry.snapshot().methods()==0);retry.subscribe("k",0,"a").unhook();check(retryCount.get()==2);
        // Framework installation must not hold the registry monitor.
        var entered=new java.util.concurrent.CountDownLatch(1);
        var finish=new java.util.concurrent.CountDownLatch(1);
        var race=new SharedHookDispatch<String,String,String>((key,call)->{
            entered.countDown();
            try{if(!finish.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new IllegalStateException("install timed out");}
            catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
            return ()->{};
        },(hooks,chain)->null);
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try{
            var install=pool.submit(()->race.subscribe("key",0,"first"));
            check(entered.await(2,java.util.concurrent.TimeUnit.SECONDS));
            var snapshot=pool.submit(race::snapshot);
            check(snapshot.get(2,java.util.concurrent.TimeUnit.SECONDS).methods()==1);
            var rejected=pool.submit(()->{
                try{race.subscribe("key",0,"second");return false;}catch(IllegalStateException expected){return true;}
            });
            check(rejected.get(2,java.util.concurrent.TimeUnit.SECONDS));
            finish.countDown();install.get(2,java.util.concurrent.TimeUnit.SECONDS).unhook();
        }finally{finish.countDown();pool.shutdownNow();}
        System.out.println(checks+" shared dispatch checks passed");
    }
}
