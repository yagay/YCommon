package com.yagay.hook;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Host-neutral validation and cache/scan orchestration. No host classes or DEX parser dependency. */
public final class VerifiedResolution {
    private VerifiedResolution(){}
    public enum Source { CACHE, SCAN }
    public record Result<T>(T value, Source source) {}
    @FunctionalInterface public interface Scan<T> { T run() throws ReflectiveOperationException; }
    @FunctionalInterface public interface Materialize<C,T> { T resolve(C candidate) throws ReflectiveOperationException; }

    public static final class Rejected extends NoSuchMethodException {
        private final DiscoveryEvidence.Outcome outcome;
        private final int candidateCount;
        private Rejected(DiscoveryEvidence.Outcome outcome,int count){
            super(outcome.name()+" candidate count="+count);
            this.outcome=outcome;this.candidateCount=count;
        }
        public DiscoveryEvidence.Outcome outcome(){return outcome;}
        public int candidateCount(){return candidateCount;}
    }

    /** Raw results must be uniquely evidenced before materialization; never deduplicate ambiguity. */
    public static <C,T> T uniqueRaw(List<C> candidates,Materialize<C,T> materialize,Predicate<T> valid)
            throws ReflectiveOperationException {
        int count=candidates.size();
        if(count!=1)throw new Rejected(DiscoveryEvidence.outcome(false,true,count,false),count);
        C candidate=candidates.get(0);
        if(candidate==null)throw new Rejected(DiscoveryEvidence.Outcome.DEFERRED,count);
        T value=materialize.resolve(candidate);
        if(value==null||!valid.test(value))throw new Rejected(DiscoveryEvidence.Outcome.DEFERRED,count);
        return value;
    }

    /** A stale or unverified cached result is not reused. A forced scan never reads cache.
     * Persistence is optional: cache read/erase/write failures cannot authorize a result.
     * The host owns cache identity, structural predicate, and scan lifetime. */
    public static <T> Result<T> resolve(boolean force,Supplier<T> read,Runnable erase,
            Consumer<T> write,Scan<T> scan,Predicate<T> valid)throws ReflectiveOperationException {
        if(!force){
            try{
                T cached=read.get();
                if(cached!=null&&valid.test(cached))return new Result<>(cached,Source.CACHE);
            }catch(RuntimeException|LinkageError ignored){}
        }
        try{erase.run();}catch(RuntimeException|LinkageError ignored){}
        T found=scan.run();
        if(found==null||!valid.test(found))throw new Rejected(DiscoveryEvidence.Outcome.DEFERRED,found==null?0:1);
        try{write.accept(found);}catch(RuntimeException|LinkageError ignored){}
        return new Result<>(found,Source.SCAN);
    }
}
