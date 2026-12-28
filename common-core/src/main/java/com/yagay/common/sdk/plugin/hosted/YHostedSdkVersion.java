package com.yagay.common.sdk.plugin.hosted;

import java.util.regex.Pattern;

/** Exact minimum SDK version in a signed hosted descriptor. API major changes fail closed. */
public final class YHostedSdkVersion {
    private static final Pattern VERSION=Pattern.compile("([0-9]{1,5})\\.([0-9]{1,5})\\.([0-9]{1,5})(?:-rc\\.([0-9]{1,5}))?");
    private record Version(int major,int minor,int patch,int rc){}
    private YHostedSdkVersion(){}
    private static Version parse(String raw){
        if(raw==null)throw new IllegalArgumentException("missing SDK version");
        var m=VERSION.matcher(raw);
        if(!m.matches())throw new IllegalArgumentException("SDK version");
        return new Version(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),
            Integer.parseInt(m.group(3)),m.group(4)==null?Integer.MAX_VALUE:Integer.parseInt(m.group(4)));
    }
    public static boolean compatible(String host,String required){
        Version h=parse(host),r=parse(required);
        if(h.major()!=r.major())return false;
        if(h.minor()!=r.minor())return h.minor()>r.minor();
        if(h.patch()!=r.patch())return h.patch()>r.patch();
        return h.rc()>=r.rc();
    }
}
