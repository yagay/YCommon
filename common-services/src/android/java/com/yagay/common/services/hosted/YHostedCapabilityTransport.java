package com.yagay.common.services.hosted;

/** Wire constants shared by the hosted capability client and host-side broker. */
public final class YHostedCapabilityTransport {
    public static final String TOPIC = "ycommon.capability";
    public static final String SCOPE = "ycommon.capability";
    public static final long CACHE_BYTES = 4L * 1024 * 1024;
    public static final int CACHE_ENTRIES = 64;
    public static final long REVISION = 0L;
    public static final String REQUEST_KEY = "request";
    public static final String RESPONSE_KEY = "response";
    public static final long REQUEST_TTL_MS = 60_000L;
    public static final long CALL_TIMEOUT_MS = 35_000L;
    public static final String HOST_SOURCE = "host";

    public static String requestKey(String code) {
        if (code == null || !code.matches("[A-Za-z0-9_.-]{1,80}")) throw new IllegalArgumentException("operation code");
        return REQUEST_KEY + "." + code;
    }

    public static String responseKey(String code) {
        if (code == null || !code.matches("[A-Za-z0-9_.-]{1,80}")) throw new IllegalArgumentException("operation code");
        return RESPONSE_KEY + "." + code;
    }

    /** Completion event code scoped by plugin so concurrent plugins cannot wake each other. */
    public static String doneKey(String pluginId, String code) {
        if (pluginId == null || !pluginId.matches("[a-z][a-z0-9_.-]{0,63}"))
            throw new IllegalArgumentException("plugin id");
        if (code == null || !code.matches("[A-Za-z0-9_.-]{1,80}"))
            throw new IllegalArgumentException("operation code");
        return pluginId + ":" + code + ".done";
    }

    private YHostedCapabilityTransport() {}
}
