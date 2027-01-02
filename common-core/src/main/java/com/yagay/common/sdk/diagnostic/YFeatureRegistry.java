package com.yagay.common.sdk.diagnostic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe feature status and evidence registry shared by standalone modules, hosted plugins and
 * ordinary apps. It stores code-defined identifiers and counters only, never user content.
 */
public final class YFeatureRegistry {
    public enum State { UNKNOWN, DISABLED, AVAILABLE, INSTALLED, OBSERVED, DEGRADED, FAILED, ISOLATED, UNAVAILABLE }

    public record Feature(String id, String title, String group, String description) {
        public Feature {
            id = featureId(id);
            title = text(title, 120, "title");
            group = text(group, 64, "group");
            description = text(description, 240, "description");
        }
    }

    public record Snapshot(
            String id,
            String title,
            String group,
            String description,
            boolean enabled,
            State state,
            long calls,
            long errors,
            long lastDurationMs,
            long updatedAtMs,
            String detailCode) {}

    private static final int MAX_FEATURES = 256;
    private static final class Entry {
        final Feature feature;
        volatile boolean enabled;
        volatile State state;
        volatile String detailCode = "";
        volatile long updatedAtMs;
        final AtomicLong calls = new AtomicLong();
        final AtomicLong errors = new AtomicLong();
        volatile long lastDurationMs;

        Entry(Feature feature, boolean enabled, State state, String detailCode, long now) {
            this.feature = feature;
            this.enabled = enabled;
            this.state = state;
            this.detailCode = detailCode;
            this.updatedAtMs = now;
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    private static String featureId(String value) {
        if (value == null || !value.matches("[a-z][a-z0-9_.-]{0,63}"))
            throw new IllegalArgumentException("feature id");
        return value;
    }

    private static String text(String value, int max, String field) {
        String clean = value == null ? "" : value.trim();
        if (clean.length() > max) throw new IllegalArgumentException(field + " too long");
        return clean;
    }

    private static String detailCode(String value) {
        if (value == null || value.isEmpty()) return "";
        if (!value.matches("[A-Za-z0-9_.:-]{1,64}")) throw new IllegalArgumentException("detail code");
        return value;
    }

    public synchronized Feature register(Feature feature) {
        return register(feature, true, State.UNKNOWN, "");
    }

    public synchronized Feature register(Feature feature, boolean enabled, State initialState, String detail) {
        Objects.requireNonNull(feature);
        Objects.requireNonNull(initialState);
        if (entries.containsKey(feature.id())) throw new IllegalStateException("duplicate feature: " + feature.id());
        if (entries.size() >= MAX_FEATURES) throw new IllegalStateException("feature limit");
        entries.put(feature.id(), new Entry(feature, enabled, initialState, detailCode(detail), now()));
        return feature;
    }

    public synchronized boolean remove(String id) {
        return entries.remove(featureId(id)) != null;
    }

    public synchronized boolean setEnabled(String id, boolean enabled) {
        Entry entry = entries.get(featureId(id));
        if (entry == null) return false;
        entry.enabled = enabled;
        if (!enabled) entry.state = State.DISABLED;
        else if (entry.state == State.DISABLED) entry.state = State.UNKNOWN;
        entry.updatedAtMs = now();
        return true;
    }

    public synchronized boolean update(String id, State state, String detailCode) {
        Objects.requireNonNull(state);
        Entry entry = entries.get(featureId(id));
        if (entry == null) return false;
        entry.state = state;
        entry.detailCode = detailCode(detailCode);
        entry.updatedAtMs = now();
        return true;
    }

    /** Records a bounded callback/feature invocation without inferring installation or success. */
    public synchronized boolean record(String id, boolean success, long durationMs) {
        Entry entry = entries.get(featureId(id));
        if (entry == null) return false;
        entry.calls.incrementAndGet();
        if (!success) entry.errors.incrementAndGet();
        entry.lastDurationMs = Math.max(0, durationMs);
        entry.updatedAtMs = now();
        return true;
    }

    public synchronized Snapshot get(String id) {
        Entry entry = entries.get(featureId(id));
        return entry == null ? null : snapshot(entry);
    }

    public synchronized List<Snapshot> snapshot() {
        List<Snapshot> result = new ArrayList<>(entries.size());
        for (Entry entry : entries.values()) result.add(snapshot(entry));
        return Collections.unmodifiableList(result);
    }

    private static Snapshot snapshot(Entry entry) {
        return new Snapshot(entry.feature.id(), entry.feature.title(), entry.feature.group(),
                entry.feature.description(), entry.enabled, entry.state, entry.calls.get(), entry.errors.get(),
                entry.lastDurationMs, entry.updatedAtMs, entry.detailCode);
    }

    /** Content-free key/value view for YDiagnosticContributors and diagnostic archives. */
    public synchronized Map<String, String> diagnostics() {
        Map<String, String> out = new TreeMap<>();
        for (Snapshot item : snapshot()) {
            String prefix = "feature." + item.id() + ".";
            out.put(prefix + "enabled", Boolean.toString(item.enabled()));
            out.put(prefix + "state", item.state().name());
            out.put(prefix + "calls", Long.toString(item.calls()));
            out.put(prefix + "errors", Long.toString(item.errors()));
            out.put(prefix + "last_duration_ms", Long.toString(item.lastDurationMs()));
            if (!item.detailCode().isEmpty()) out.put(prefix + "detail", item.detailCode());
        }
        out.put("feature.count", Integer.toString(entries.size()));
        return Collections.unmodifiableMap(out);
    }

    public synchronized int size() { return entries.size(); }

    public synchronized void clear() { entries.clear(); }

    private static long now() { return System.currentTimeMillis(); }
}
