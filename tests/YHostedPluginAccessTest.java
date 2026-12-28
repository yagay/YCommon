package com.yagay.common.sdk.plugin.hosted;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public final class YHostedPluginAccessTest {
    public static void main(String[] args) throws Exception {
        var first = new YHostedPluginAccess("first", Set.of("documents"));
        var second = new YHostedPluginAccess("second", Set.of("documents"));
        assert first.granted("documents");
        assert !first.granted("root");
        var closed = new AtomicInteger();
        AutoCloseable releasedByPlugin = first.own(closed::incrementAndGet);
        first.own(closed::incrementAndGet);
        releasedByPlugin.close();
        first.update(Set.of());
        assert !first.granted("documents");
        assert second.granted("documents");
        first.close();
        releasedByPlugin.close();
        assert closed.get() == 2;
        try {
            first.own(closed::incrementAndGet);
            throw new AssertionError("Stopped generation accepted a resource");
        } catch (IllegalStateException expected) {
            assert closed.get() == 3;
        }
    }
}
