package com.yagay.hook;
import java.util.concurrent.atomic.AtomicInteger;
public final class KeyedLeasePoolTest {
    static int checks;
    static void check(boolean ok){if(!ok)throw new AssertionError("lease check "+checks);checks++;}
    static void rejected(Runnable r){try{r.run();throw new AssertionError("accepted");}catch(IllegalStateException expected){checks++;}}
    public static void main(String[] args){
        var opens=new AtomicInteger();var releases=new AtomicInteger();
        var pool=new KeyedLeasePool<String,Object>(k->{opens.incrementAndGet();return new Object();},r->releases.incrementAndGet());
        var cold=pool.open("cold");cold.close();check(opens.get()==0);check(releases.get()==0);
        var a=pool.open("key");var b=pool.open("key");
        Object first=a.use(x->x);check(b.use(x->x)==first);check(opens.get()==1);
        check(pool.snapshot().reused()==1);check(pool.snapshot().uses()==2);
        a.close();a.close();check(releases.get()==0);check(b.use(x->x)==first);
        rejected(()->a.use(x->x));b.close();check(releases.get()==1);check(pool.snapshot().active()==0);
        var next=pool.open("key");check(next.use(x->x)!=first);rejected(()->next.use(x->{next.close();return x;}));next.close();
        var attempts=new AtomicInteger();
        var failure=new KeyedLeasePool<String,Object>(k->{if(attempts.incrementAndGet()==1)throw new IllegalStateException();return new Object();},x->{throw new IllegalStateException();});
        var retry=failure.open("key");rejected(()->retry.use(x->x));check(failure.snapshot().active()==0);
        retry.use(x->x);rejected(retry::close);check(failure.snapshot().releaseFailures()==1);check(failure.snapshot().active()==0);
        System.out.println(checks+" lazy lease pool checks passed");
    }
}
