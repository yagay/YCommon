package com.yagay.common.sdk.plugin.hosted;

import com.yagay.common.sdk.plugin.YPluginProtocol;
import java.util.*;

/** Bounded, token-only structured event log for hosted target plugins.
 * Process-local by design: LSPosed API 102 target processes have no authenticated write IPC back
 * to the host manager. Never store URLs, credentials, notification text or user content here. */
public final class YHostedTargetEventLog {
    public record Entry(long sequence, String pluginId, String targetPackage, String code, long observedAt) {}
    public record Batch(List<Entry> entries, long newest, boolean gap) {}

    private final int capacity;
    private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private long sequence;

    public YHostedTargetEventLog() { this(256); }

    public YHostedTargetEventLog(int capacity) {
        if (capacity < 1 || capacity > 4096) throw new IllegalArgumentException("capacity");
        this.capacity = capacity;
    }

    public synchronized Entry record(String pluginId, String targetPackage, String code) {
        if (!YPluginProtocol.validId(pluginId)) throw new IllegalArgumentException("plugin id");
        if (!"android".equals(targetPackage) && !YPluginProtocol.validPackage(targetPackage))
            throw new IllegalArgumentException("target package");
        if (!YPluginProtocol.validId(code)) throw new IllegalArgumentException("event code");
        if (sequence == Long.MAX_VALUE) throw new IllegalStateException("sequence exhausted");
        Entry entry = new Entry(++sequence, pluginId, targetPackage, code, System.currentTimeMillis());
        entries.addLast(entry);
        while (entries.size() > capacity) entries.removeFirst();
        return entry;
    }

    public synchronized Batch since(long cursor) {
        if (cursor < 0) throw new IllegalArgumentException("cursor");
        List<Entry> out = new ArrayList<>();
        for (Entry entry : entries) if (entry.sequence() > cursor) out.add(entry);
        boolean gap = cursor > sequence || (!entries.isEmpty() && cursor < entries.getFirst().sequence() - 1);
        return new Batch(Collections.unmodifiableList(out), sequence, gap);
    }

    public synchronized List<Entry> snapshot() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public synchronized void clear() {
        entries.clear();
    }
}
