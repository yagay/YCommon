package com.yagay.common.sdk.plugin;

import java.lang.reflect.Executable;
import java.util.*;

/** Cooperative process-wide physical Hook lease across module ClassLoaders.
 * Java platform Properties is shared in one process across ClassLoaders. Never a security boundary.
 * Hold until actual unhook succeeds; callers must not use this for independent logical subscribers. */
public final class YProcessHookLease implements AutoCloseable {
    private static final String PREFIX="com.yagay.ycommon.hook.lease.v1.";
    private final Properties properties;
    private final String key,token;
    private YProcessHookLease(Properties properties,String key,String token){this.properties=properties;this.key=key;this.token=token;}
    public static YProcessHookLease acquire(Executable method,String owner){
        Objects.requireNonNull(method);
        if(!YPluginProtocol.validId(owner))throw new IllegalArgumentException("owner");
        Class<?> declaring=method.getDeclaringClass();
        String key=PREFIX+Integer.toHexString(System.identityHashCode(declaring))+":"+method.toGenericString();
        String token=owner+":"+UUID.randomUUID();
        Properties properties=System.getProperties();
        synchronized(properties){
            if(properties.containsKey(key))throw new IllegalStateException("cooperative physical hook conflict");
            properties.setProperty(key,token);
        }
        return new YProcessHookLease(properties,key,token);
    }
    @Override public void close(){
        synchronized(properties){if(token.equals(properties.getProperty(key)))properties.remove(key);}
    }
}
