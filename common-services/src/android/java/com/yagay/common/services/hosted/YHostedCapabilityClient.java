package com.yagay.common.services.hosted;

import com.yagay.common.services.YScopedDiskCache;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/** Bounded client for host-implemented privileged capabilities. Requires the host_events grant. */
public final class YHostedCapabilityClient {
    private static final int CALL_LOCK_STRIPES = 64;
    private static final Object[] CALL_LOCKS = new Object[CALL_LOCK_STRIPES];

    static {
        for (int i = 0; i < CALL_LOCKS.length; i++) CALL_LOCKS[i] = new Object();
    }

    private YHostedCapabilityClient() {}

    public static JSONObject call(YHostedServices services, String pluginId, String code, JSONObject args) {
        if (services == null) return error("CLIENT_ERROR", "services unavailable");
        if (!services.capabilityGranted("host_events")) return error("CAPABILITY_DENIED", "host_events not granted");
        if (pluginId == null || !pluginId.matches("[a-z][a-z0-9_.-]{0,63}")) {
            return error("CLIENT_ERROR", "plugin id invalid");
        }
        if (code == null || !code.matches("[A-Za-z0-9_.-]{1,80}")) {
            return error("CLIENT_ERROR", "operation code invalid");
        }
        String id = pluginId + "-" + System.nanoTime();
        String requestKey = YHostedCapabilityTransport.requestKey(code);
        String responseKey = YHostedCapabilityTransport.responseKey(code);
        Object lock = CALL_LOCKS[(pluginId + "|" + code).hashCode() & (CALL_LOCK_STRIPES - 1)];
        synchronized (lock) {
            try {
                JSONObject request = new JSONObject()
                        .put("id", id)
                        .put("ts", System.currentTimeMillis())
                        .put("args", args == null ? new JSONObject() : args);
                YScopedDiskCache cache = services.cache(pluginId,
                        YHostedCapabilityTransport.CACHE_BYTES, YHostedCapabilityTransport.CACHE_ENTRIES);
                cache.put(YHostedCapabilityTransport.SCOPE, YHostedCapabilityTransport.REVISION,
                        requestKey,
                        request.toString().getBytes(StandardCharsets.UTF_8),
                        YHostedCapabilityTransport.REQUEST_TTL_MS);
                CountDownLatch latch = new CountDownLatch(1);
                String doneCode = YHostedCapabilityTransport.doneKey(pluginId, code);
                AutoCloseable subscription = services.events().subscribe(YHostedCapabilityTransport.TOPIC, event -> {
                    if (doneCode.equals(event.code())) latch.countDown();
                });
                try {
                    services.events().publish(pluginId, YHostedCapabilityTransport.TOPIC, code);
                    if (!latch.await(YHostedCapabilityTransport.CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                        return error("TIMEOUT", "host did not respond");
                    }
                } finally {
                    subscription.close();
                }
                byte[] raw = cache.get(YHostedCapabilityTransport.SCOPE, YHostedCapabilityTransport.REVISION,
                        responseKey);
                if (raw == null) return error("NO_RESPONSE", "host response missing");
                JSONObject response = new JSONObject(new String(raw, StandardCharsets.UTF_8));
                if (!id.equals(response.optString("id"))) return error("STALE_RESPONSE", "response id mismatch");
                return response;
            } catch (Exception | LinkageError failure) {
                return error("CLIENT_ERROR", failure.getClass().getSimpleName());
            }
        }
    }

    private static JSONObject error(String status, String reason) {
        try {
            return new JSONObject().put("ok", false).put("status", status).put("reason", reason);
        } catch (Exception failure) {
            return new JSONObject();
        }
    }
}
