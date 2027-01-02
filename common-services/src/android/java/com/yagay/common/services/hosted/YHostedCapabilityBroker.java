package com.yagay.common.services.hosted;

import com.yagay.common.sdk.YCommon;
import com.yagay.common.sdk.concurrent.YTaskScope;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.common.sdk.plugin.hosted.YHostedPluginStore;
import com.yagay.common.services.YScopedDiskCache;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.RejectedExecutionException;
import org.json.JSONObject;

/** Host-side dispatcher for app-owned privileged capabilities exposed to hosted plugins.
 * Operations are explicitly registered with an owning plugin, optional capability grant and action
 * allowlist; request and response payloads travel only through the plugin's bounded private cache. */
public final class YHostedCapabilityBroker implements AutoCloseable {
    public record Operation(String code, String pluginId, String capability, Set<String> actions) {
        public Operation {
            if (code == null || !code.matches("[A-Za-z0-9_.-]{1,80}"))
                throw new IllegalArgumentException("operation code");
            if (!YPluginProtocol.validId(pluginId)) throw new IllegalArgumentException("operation plugin");
            if (capability != null && !YPluginProtocol.validId(capability))
                throw new IllegalArgumentException("operation capability");
            if (actions == null || actions.isEmpty() || actions.size() > 32)
                throw new IllegalArgumentException("operation actions");
            Set<String> copy = new LinkedHashSet<>();
            for (String action : actions) {
                if (action == null || !action.matches("[A-Za-z0-9_.-]{1,80}"))
                    throw new IllegalArgumentException("operation action");
                copy.add(action);
            }
            actions = Collections.unmodifiableSet(copy);
        }
    }

    @FunctionalInterface
    public interface Handler {
        JSONObject handle(Operation operation, String action, JSONObject args) throws Exception;
    }

    private record Registration(Operation operation, Handler handler) {}

    private final YCommon common;
    private final YHostedServices services;
    private final YHostedPluginStore plugins;
    private final Map<String, Registration> operations = new LinkedHashMap<>();
    private final Set<String> inFlight = new HashSet<>();
    private final YTaskScope workers = new YTaskScope("ycommon-capability", 2, 16);
    private AutoCloseable subscription;
    private boolean closed;

    public YHostedCapabilityBroker(YCommon common, YHostedServices services, YHostedPluginStore plugins) {
        this.common = Objects.requireNonNull(common);
        this.services = Objects.requireNonNull(services);
        this.plugins = Objects.requireNonNull(plugins);
    }

    public synchronized void register(Operation operation, Handler handler) {
        Objects.requireNonNull(operation);
        Objects.requireNonNull(handler);
        if (closed) throw new IllegalStateException("broker closed");
        String key = operationKey(operation.pluginId(), operation.code());
        if (!operations.containsKey(key) && operations.size() >= 64)
            throw new IllegalStateException("operation limit");
        operations.put(key, new Registration(operation, handler));
    }

    private static String operationKey(String pluginId, String code) {
        return pluginId + "|" + code;
    }

    public synchronized void start() {
        if (closed) throw new IllegalStateException("broker closed");
        if (subscription != null) return;
        subscription = services.events().subscribe(YHostedCapabilityTransport.TOPIC,
                event -> dispatch(event.source(), event.code()));
        common.log(4, "ycommon.capability.ready", null);
    }

    private void dispatch(String source, String code) {
        Registration registration;
        synchronized (this) {
            if (closed) return;
            registration = operations.get(operationKey(source, code));
            if (registration == null) return;
            if (!inFlight.add(source + "/" + code)) return;
        }
        Operation operation = registration.operation();
        boolean submitted = false;
        try {
            YScopedDiskCache cache = services.cache(source,
                    YHostedCapabilityTransport.CACHE_BYTES, YHostedCapabilityTransport.CACHE_ENTRIES);
            byte[] raw = cache.get(YHostedCapabilityTransport.SCOPE, YHostedCapabilityTransport.REVISION,
                    YHostedCapabilityTransport.requestKey(code));
            if (raw == null) return;
            JSONObject request = new JSONObject(new String(raw, StandardCharsets.UTF_8));
            String id = request.optString("id", "");
            if (!id.matches("[A-Za-z0-9_.:-]{1,64}")) return;
            YHostedPluginStore.State state = null;
            for (YHostedPluginStore.State item : plugins.list()) {
                if (item.descriptor().id().equals(source)) {
                    state = item;
                    break;
                }
            }
            if (state == null) {
                respond(cache, source, code, id, error("PLUGIN_NOT_FOUND", "plugin not installed"));
                return;
            }
            if (!state.enabled()) {
                respond(cache, source, code, id, error("PLUGIN_DISABLED", "plugin is not enabled"));
                return;
            }
            Set<String> grants = plugins.grantedCapabilities(source);
            if (operation.capability() != null && !grants.contains(operation.capability())) {
                respond(cache, source, code, id, error("CAPABILITY_DENIED", "host capability not granted"));
                return;
            }
            long ts = request.optLong("ts", 0L);
            long now = System.currentTimeMillis();
            if (ts <= 0L || ts > now + 5_000L || now - ts > YHostedCapabilityTransport.REQUEST_TTL_MS) return;
            JSONObject args = request.optJSONObject("args");
            if (args == null) args = new JSONObject();
            String action = args.optString("action", "");
            if (!operation.actions().contains(action)) {
                respond(cache, source, code, id, error("BAD_ACTION", "action not allowed"));
                return;
            }
            JSONObject requestArgs = args;
            try {
                workers.submit((Callable<Void>) () -> {
                    try {
                        JSONObject result = registration.handler().handle(operation, action, requestArgs);
                        if (result == null) result = error("EMPTY_RESPONSE", "handler returned null");
                        result.put("id", id);
                        cache.put(YHostedCapabilityTransport.SCOPE, YHostedCapabilityTransport.REVISION,
                                YHostedCapabilityTransport.RESPONSE_KEY,
                                result.toString().getBytes(StandardCharsets.UTF_8),
                                YHostedCapabilityTransport.REQUEST_TTL_MS);
                    } catch (Exception | LinkageError failure) {
                        try {
                            cache.put(YHostedCapabilityTransport.SCOPE, YHostedCapabilityTransport.REVISION,
                                    YHostedCapabilityTransport.RESPONSE_KEY,
                                    error("HOST_ERROR", failure.getClass().getSimpleName()).put("id", id)
                                            .toString().getBytes(StandardCharsets.UTF_8),
                                    YHostedCapabilityTransport.REQUEST_TTL_MS);
                        } catch (Exception ignored) {}
                    } finally {
                        try {
                            services.events().publish(YHostedCapabilityTransport.HOST_SOURCE,
                                    YHostedCapabilityTransport.TOPIC,
                                    YHostedCapabilityTransport.doneKey(source, code));
                        } catch (RuntimeException | LinkageError ignored) {}
                        synchronized (YHostedCapabilityBroker.this) {
                            inFlight.remove(source + "/" + code);
                        }
                    }
                    return null;
                });
                submitted = true;
            } catch (RejectedExecutionException busy) {
                respond(cache, source, code, id, error("HOST_BUSY", "host worker queue full"));
            }
        } catch (Exception | LinkageError failure) {
            common.log(5, "ycommon.capability.dispatch_failed", null);
        } finally {
            if (!submitted) {
                synchronized (this) {
                    inFlight.remove(source + "/" + code);
                }
            }
        }
    }

    private void respond(YScopedDiskCache cache, String pluginId, String code, String id, JSONObject response) {
        try {
            response.put("id", id);
            cache.put(YHostedCapabilityTransport.SCOPE, YHostedCapabilityTransport.REVISION,
                    YHostedCapabilityTransport.RESPONSE_KEY,
                    response.toString().getBytes(StandardCharsets.UTF_8),
                    YHostedCapabilityTransport.REQUEST_TTL_MS);
            services.events().publish(YHostedCapabilityTransport.HOST_SOURCE,
                    YHostedCapabilityTransport.TOPIC,
                    YHostedCapabilityTransport.doneKey(pluginId, code));
        } catch (Exception | LinkageError failure) {
            common.log(5, "ycommon.capability.respond_failed", null);
        }
    }

    private static JSONObject error(String status, String reason) {
        try {
            return new JSONObject().put("ok", false).put("status", status).put("reason", reason);
        } catch (Exception failure) {
            return new JSONObject();
        }
    }

    public synchronized List<Operation> operations() {
        List<Operation> out = new ArrayList<>();
        for (Registration registration : operations.values()) out.add(registration.operation());
        return Collections.unmodifiableList(out);
    }

    @Override
    public void close() {
        AutoCloseable active;
        synchronized (this) {
            if (closed) return;
            closed = true;
            active = subscription;
            subscription = null;
            inFlight.clear();
        }
        if (active != null) {
            try {
                active.close();
            } catch (Exception ignored) {}
        }
        workers.close();
    }
}
