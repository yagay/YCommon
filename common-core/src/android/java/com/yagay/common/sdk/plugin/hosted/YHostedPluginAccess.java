package com.yagay.common.sdk.plugin.hosted;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Capability snapshot owned by one running generation of a verified plugin. */
public final class YHostedPluginAccess {
    private final String pluginId;
    private volatile Set<String> grants;
    private volatile boolean closed;
    private final Set<AutoCloseable> resources = new HashSet<>();

    YHostedPluginAccess(String pluginId, Set<String> grants) {
        this.pluginId = pluginId;
        this.grants = Collections.unmodifiableSet(new HashSet<>(grants));
    }

    public String pluginId() { return pluginId; }

    public boolean granted(String capability) { return !closed && grants.contains(capability); }

    public void require(String capability) {
        if (!granted(capability)) throw new SecurityException("Plugin capability denied: " + capability);
    }

    void update(Set<String> grants) { this.grants = Collections.unmodifiableSet(new HashSet<>(grants)); }

    public AutoCloseable own(AutoCloseable resource) {
        synchronized (this) {
            if (!closed) {
                resources.add(resource);
                return () -> release(resource);
            }
        }
        closeResource(resource);
        throw new IllegalStateException("Plugin stopped");
    }

    private void release(AutoCloseable resource) {
        synchronized (this) {
            if (!resources.remove(resource)) return;
        }
        closeResource(resource);
    }

    private static void closeResource(AutoCloseable resource) {
        try {
            resource.close();
        } catch (Exception ignored) {
            // Remaining resources must still be released.
        }
    }

    void close() {
        ArrayList<AutoCloseable> pending;
        synchronized (this) {
            closed = true;
            pending = new ArrayList<>(resources);
            resources.clear();
        }
        pending.forEach(YHostedPluginAccess::closeResource);
    }
}
