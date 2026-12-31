package com.yagay.common.sdk.plugin.hosted;

import com.yagay.common.sdk.plugin.YPluginProtocol;
import java.util.*;

/** Explicit target/process and entry for a trusted hosted plugin. No wildcard scope. */
public record YHostedTargetSpec(String targetPackage,String process,String entry,Map<String,String> config) {
    public YHostedTargetSpec {
        boolean system="android".equals(targetPackage)&&"system_server".equals(process);
        if(!system && (!YPluginProtocol.validPackage(targetPackage)||process==null||process.length()>255||
                !(process.equals(targetPackage)||process.startsWith(targetPackage+":"))||!process.matches("[A-Za-z0-9_.$:]+")))
            throw new IllegalArgumentException("target process");
        if(entry==null||entry.length()>255||!entry.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+")||
           entry.startsWith("com.yagay.common.")||entry.startsWith("android.")||entry.startsWith("java.")||entry.startsWith("io.github.libxposed."))
            throw new IllegalArgumentException("target entry");
        TreeMap<String,String> copy=new TreeMap<>(Objects.requireNonNull(config));
        if(copy.size()>64||copy.entrySet().stream().anyMatch(e->!validConfigKey(e.getKey())||e.getValue()==null||e.getValue().length()>1024))
            throw new IllegalArgumentException("target configuration");
        config=Collections.unmodifiableMap(copy);
    }
    private static boolean validConfigKey(String key){
        return key!=null&&key.matches("[A-Za-z][A-Za-z0-9_.-]{0,63}");
    }
    public YHostedTargetSpec(String targetPackage,String process,String entry){this(targetPackage,process,entry,Collections.emptyMap());}
}
