package com.yagay.hook;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Per-role discovery evidence, independent of a specific DEX parser.
 * Ambiguous or incomplete evidence never publishes a unique candidate. */
public final class DiscoveryEvidence {
    private DiscoveryEvidence() {}
    public enum Outcome {
        MATCHED(true), NO_MATCH(true), AMBIGUOUS(true), DEFERRED(false), ERROR(false);
        private final boolean terminal;
        Outcome(boolean terminal){this.terminal=terminal;}
        public boolean terminal(){return terminal;}
    }
    public static Outcome outcome(boolean failed,boolean valid,int candidates,boolean matched){
        if(failed)return Outcome.ERROR;
        if(!valid)return Outcome.DEFERRED;
        if(candidates==0)return Outcome.NO_MATCH;
        if(candidates>1)return Outcome.AMBIGUOUS;
        return matched?Outcome.MATCHED:Outcome.DEFERRED;
    }

    /** Distinct candidates across splits. An overflow permanently invalidates this pool.
     * Callers still own role-wide failure propagation and live validation. */
    public static final class Pool<T> {
        private final int limit;
        private final LinkedHashSet<T> candidates=new LinkedHashSet<>();
        private boolean failed;
        public Pool(int limit){if(limit<1)throw new IllegalArgumentException("limit");this.limit=limit;}
        public boolean collect(Iterable<T> values){
            if(failed)return false;
            for(T value:values){
                if(value==null){invalidate();return false;}
                candidates.add(value);
                if(candidates.size()>limit){invalidate();return false;}
            }
            return true;
        }
        public void invalidate(){failed=true;candidates.clear();}
        public int size(){return candidates.size();}
        public Set<T> values(){return Collections.unmodifiableSet(new LinkedHashSet<>(candidates));}
        public T unique(){return !failed&&candidates.size()==1?candidates.iterator().next():null;}
    }
}
