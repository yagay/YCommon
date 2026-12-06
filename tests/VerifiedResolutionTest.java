package com.yagay.hook;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class VerifiedResolutionTest {
    private static int checks;
    private static void check(boolean value){if(!value)throw new AssertionError("resolution check "+checks);checks++;}
    public static void main(String[] args)throws Exception {
        var calls=new AtomicInteger();
        check(VerifiedResolution.uniqueRaw(List.of("ok"),s->{calls.incrementAndGet();return s;},s->s.equals("ok")).equals("ok"));
        try{VerifiedResolution.uniqueRaw(List.of("ok","ok"),s->{calls.incrementAndGet();return s;},s->true);throw new AssertionError("ambiguity");}
        catch(VerifiedResolution.Rejected e){check(e.outcome()==DiscoveryEvidence.Outcome.AMBIGUOUS);check(e.candidateCount()==2);}
        check(calls.get()==1);
        try{VerifiedResolution.uniqueRaw(List.<String>of(),s->s,s->true);throw new AssertionError("missing");}
        catch(VerifiedResolution.Rejected e){check(e.outcome()==DiscoveryEvidence.Outcome.NO_MATCH);}
        try{VerifiedResolution.uniqueRaw(List.of("wrong"),s->s,s->false);throw new AssertionError("invalid");}
        catch(VerifiedResolution.Rejected e){check(e.outcome()==DiscoveryEvidence.Outcome.DEFERRED);}
        var cache=new AtomicReference<>("ok");var scans=new AtomicInteger();var reads=new AtomicInteger();
        java.util.function.Supplier<String> read=()->{reads.incrementAndGet();return cache.get();};
        VerifiedResolution.Scan<String> scan=()->{scans.incrementAndGet();return "ok";};
        var result=VerifiedResolution.resolve(false,read,()->cache.set(null),cache::set,scan,"ok"::equals);
        check(result.source()==VerifiedResolution.Source.CACHE);check(scans.get()==0);
        cache.set("stale");result=VerifiedResolution.resolve(false,read,()->cache.set(null),cache::set,scan,"ok"::equals);
        check(result.source()==VerifiedResolution.Source.SCAN);check(cache.get().equals("ok"));check(scans.get()==1);
        result=VerifiedResolution.resolve(true,read,()->cache.set(null),cache::set,scan,"ok"::equals);
        check(result.source()==VerifiedResolution.Source.SCAN);check(reads.get()==2);check(scans.get()==2);
        cache.set("stale");
        try{VerifiedResolution.resolve(true,read,()->cache.set(null),cache::set,()->"wrong","ok"::equals);throw new AssertionError("invalid scan");}
        catch(VerifiedResolution.Rejected e){check(cache.get()==null);check(e.outcome()==DiscoveryEvidence.Outcome.DEFERRED);}
        result=VerifiedResolution.resolve(false,()->{throw new IllegalStateException();},()->{},s->{throw new IllegalStateException();},scan,"ok"::equals);
        check(result.source()==VerifiedResolution.Source.SCAN);
        System.out.println(checks+" verified resolution checks passed");
    }
}
