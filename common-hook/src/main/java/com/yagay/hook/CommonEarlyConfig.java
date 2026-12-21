package com.yagay.hook;

import com.yagay.hook.internal.Api29;

import java.util.Map;
import java.util.HashMap;

/** Immutable typed configuration published as one unit after an authoritative read. */
public final class CommonEarlyConfig {
    private final Map<String,Object> values;
    public CommonEarlyConfig(Map<String,?> source){
        Map<String,Object> copy=new HashMap<>();
        source.forEach((key,value)->{if(key!=null&&(value instanceof Boolean||value instanceof String))copy.put(key,value);});
        values=Api29.copyMap(copy);
    }
    public boolean flag(String key,boolean fallback){Object v=values.get(key);return v instanceof Boolean b?b:fallback;}
    public String text(String key,String fallback){Object v=values.get(key);return v instanceof String s?s:fallback;}
}
