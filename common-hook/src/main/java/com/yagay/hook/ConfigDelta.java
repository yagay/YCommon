package com.yagay.hook;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Pure settings comparison; missing keys and explicit null are distinct. */
public final class ConfigDelta {
    private ConfigDelta(){}
    public static Set<String> changed(Map<String,?> before,Map<String,?> after){
        var keys=new LinkedHashSet<String>(before.keySet());keys.addAll(after.keySet());
        keys.removeIf(key->Objects.equals(before.get(key),after.get(key))&&before.containsKey(key)==after.containsKey(key));
        return keys;
    }
    public static boolean affected(String key,String pattern){
        return pattern.endsWith("*")?key.startsWith(pattern.substring(0,pattern.length()-1)):key.equals(pattern);
    }
}
