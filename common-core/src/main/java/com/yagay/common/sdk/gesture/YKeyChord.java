package com.yagay.common.sdk.gesture;

import java.util.*;

/** Explicit same-stream key combination, fires once until a constituent key is released. */
public final class YKeyChord {
    private final Set<String> required;
    private final Set<String> held=new HashSet<>();
    private boolean fired;
    public YKeyChord(Set<String> keys){
        Objects.requireNonNull(keys);
        if(keys.size()<2||keys.size()>8||keys.stream().anyMatch(k->k==null||k.isEmpty()||k.length()>100))
            throw new IllegalArgumentException("chord");
        required=Collections.unmodifiableSet(new HashSet<>(keys));
    }
    public boolean press(String key){
        if(required.contains(key))held.add(key);
        if(!fired&&held.containsAll(required)){fired=true;return true;}
        return false;
    }
    public void release(String key){if(held.remove(key))fired=false;}
    public void cancel(){held.clear();fired=false;}
}
