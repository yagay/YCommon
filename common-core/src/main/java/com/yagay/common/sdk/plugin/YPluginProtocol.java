package com.yagay.common.sdk.plugin;

import java.util.Objects;

/** Stable wire contract. Package identity is always checked using the Android package manager. */
public final class YPluginProtocol {
    private YPluginProtocol() {}
    public static final int VERSION = 1;
    public static final String MANAGER_ENTRY = "com.yagay.ycommon.MANAGER_ENTRY";
    public static final String MANAGER_PROTOCOL = "com.yagay.ycommon.MANAGER_PROTOCOL";
    public static final String ENTRY = "com.yagay.ycommon.PLUGIN_ENTRY";
    public static final String ID = "com.yagay.ycommon.PLUGIN_ID";
    public static final String PROTOCOL = "com.yagay.ycommon.PLUGIN_PROTOCOL";
    public static final String REPOSITORY = "com.yagay.ycommon.REPOSITORY";
    public static final String SDK_VERSION = "com.yagay.ycommon.SDK_VERSION";
    public static final String CAPABILITIES = "com.yagay.ycommon.CAPABILITIES";
    public static final String STATUS_SUFFIX = ".ycommon.plugin.status";
    public static final String GET_SDK_STATUS = "get_sdk_status_v1";
    public static final String GET_PROCESS_STATUS = "get_process_status_v1";
    public static final String GET_STATUS = "get_status_v1";
    public static final String HOST = "com.yagay.YSuite";
    public static final String PREVIEW_HOST = "com.yagay.YSuite.plugins";
    public enum Support { LEGACY, COMPATIBLE, UNSUPPORTED, AMBIGUOUS }
    public enum Runtime { UNKNOWN, READY, DEGRADED, STOPPED }
    public record Status(Runtime runtime, long observedAtMillis, int registeredHooks, int observedHooks, int errors) {
        public Status {
            Objects.requireNonNull(runtime);
            if (observedAtMillis < 0 || registeredHooks < 0 || observedHooks < 0 || errors < 0
                    || observedHooks > registeredHooks) throw new IllegalArgumentException("invalid status");
        }
        public static Status unknown() { return new Status(Runtime.UNKNOWN, 0, 0, 0, 0); }
    }
    /** Optional additive v1 metadata. Absence is unknown rather than an inferred capability. */
    public record Descriptor(String sdkVersion, java.util.Set<String> capabilities) {
        public Descriptor {
            if(sdkVersion==null || (!sdkVersion.isEmpty() && !sdkVersion.matches("[0-9]{1,5}\\.[0-9]{1,5}\\.[0-9]{1,5}")))throw new IllegalArgumentException("SDK version");
            java.util.Set<String> copy=new java.util.TreeSet<>(capabilities);
            if(copy.size()>32 || copy.stream().anyMatch(id->!validId(id)))throw new IllegalArgumentException("capability");
            capabilities=java.util.Collections.unmodifiableSet(copy);
        }
        public static Descriptor unknown(){return new Descriptor("",java.util.Collections.emptySet());}
        public boolean advertises(String feature){return capabilities.contains(feature);}
    }
    public static Descriptor descriptor(String sdkVersion,String raw) {
        if(raw==null||raw.isEmpty())return new Descriptor(sdkVersion==null?"":sdkVersion,java.util.Collections.emptySet());
        if(raw.length()>1024)throw new IllegalArgumentException("capabilities size");
        java.util.Set<String> result=new java.util.TreeSet<>();
        for(String token:raw.split(",",-1))if(!validId(token)||!result.add(token))throw new IllegalArgumentException("capability");
        return new Descriptor(sdkVersion==null?"":sdkVersion,result);
    }
    public static boolean validId(String value) {
        return value != null && value.matches("[a-z][a-z0-9_.-]{0,63}");
    }
    public static boolean validPackage(String value) {
        return value != null && value.length() <= 255 && value.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");
    }
    public static boolean hostPackage(String value) {
        return HOST.equals(value) || PREVIEW_HOST.equals(value);
    }
    public static Support support(int version, int validEntries) {
        if (validEntries < 0) throw new IllegalArgumentException("invalid count");
        if (validEntries == 0) return Support.LEGACY;
        if (validEntries != 1) return Support.AMBIGUOUS;
        return version == VERSION ? Support.COMPATIBLE : Support.UNSUPPORTED;
    }
}
