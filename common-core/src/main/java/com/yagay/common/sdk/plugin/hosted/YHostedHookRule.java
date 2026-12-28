package com.yagay.common.sdk.plugin.hosted;

/** V1 deliberately supports non-mutating, exact no-argument method observations.
 * No arbitrary Xposed API object, reflective framework access or downloaded hooker. */
public record YHostedHookRule(String targetPackage,String process,String className,String method) {
    public YHostedHookRule {
        if(!name(targetPackage)||!name(className)||process==null||process.length()>180||
           !(process.equals(targetPackage)||process.startsWith(targetPackage+":"))||
           !process.matches("[A-Za-z0-9_.$:]+")||method==null||!method.matches("[A-Za-z_$][A-Za-z0-9_$]{0,127}"))
            throw new IllegalArgumentException("invalid observation rule");
    }
    private static boolean name(String value){return value!=null&&value.length()<=180&&value.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+");}
}
