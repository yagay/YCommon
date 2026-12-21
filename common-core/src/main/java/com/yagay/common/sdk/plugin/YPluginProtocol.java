package com.yagay.common.sdk.plugin;

import java.util.Objects;

/** Stable wire contract. Package identity is always checked using the Android package manager. */
public final class YPluginProtocol {
    private YPluginProtocol() {}
    public static final int VERSION = 1;
    public static final String ENTRY = "com.yagay.ycommon.PLUGIN_ENTRY";
    public static final String ID = "com.yagay.ycommon.PLUGIN_ID";
    public static final String PROTOCOL = "com.yagay.ycommon.PLUGIN_PROTOCOL";
    public static final String STATUS_SUFFIX = ".ycommon.plugin.status";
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
