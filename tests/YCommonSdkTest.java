package com.yagay.common.sdk;

import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class YCommonSdkTest {
    static void check(boolean value) { if (!value) throw new AssertionError(); }
    static YCommon.Module module(String name, Set<String> deps, List<String> trace, boolean failStart, boolean failUpdate) {
        return new YCommon.Module() {
            public String id() { return name; }
            public Set<String> dependencies() { return deps; }
            public AutoCloseable start(YCommon runtime) {
                trace.add("start:" + name);
                if (failStart) throw new IllegalStateException();
                return () -> trace.add("close:" + name);
            }
            public void configChanged(YCommon.Config config, Set<String> changed) {
                trace.add("update:" + name);
                check(changed.contains("enabled"));
                if (failUpdate) throw new IllegalStateException();
            }
        };
    }
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("sdk-test");
        try {
            List<String> trace = new ArrayList<>();
            var options = new YCommon.Options("test")
                .module(module("child", Set.of("parent"), trace, false, false))
                .module(module("parent", Set.of(), trace, false, true))
                .module(module("broken", Set.of(), trace, true, false))
                .module(module("blocked", Set.of("broken"), trace, false, false))
                .module(module("other", Set.of(), trace, false, false))
                .config(1, Map.of("enabled", true));
            var sdk1 = YCommon.init(dir.toFile(), "test", 1, options);
            try (var sdk = sdk1) {
                check(trace.indexOf("start:parent") < trace.indexOf("start:child"));
                check(sdk.diagnostics().modules().get("blocked").state() == YCommon.ModuleState.BLOCKED);
                check(!sdk.updateConfig(1, Map.of()));
                check(sdk.updateConfig(2, Map.of("enabled", false)));
                check(trace.indexOf("close:child") < trace.indexOf("close:parent"));
                check(!trace.contains("update:child") && trace.contains("update:other"));
                check(sdk.diagnostics().modules().get("parent").state() == YCommon.ModuleState.FAILED);
                check(sdk.diagnostics().modules().get("child").state() == YCommon.ModuleState.BLOCKED);
                check(!sdk.config().values().flag("enabled", true));
                sdk.log(4, "password=example-secret", null);
                check(sdk.flushLogs(5000));
                check(!sdk.collectLogTails().isEmpty());
                check(sdk.collectLogTails().values().stream().noneMatch(s -> s.contains("example-secret")));
            }
            check(sdk1.awaitLogClosed(5000));
            check(trace.contains("close:other"));
            try {
                YCommon.init(dir.toFile(), "test", 1, new YCommon.Options("test")
                    .module(module("cycle", Set.of("cycle"), trace, false, false)));
                throw new AssertionError("cycle accepted");
            } catch (IllegalArgumentException expected) {}
            var updates = new AtomicInteger();
            var sdk2 = YCommon.init(dir.toFile(),"test",2,new YCommon.Options("test"));
            try (var sdk = sdk2) {
                Thread a = new Thread(() -> { if (sdk.updateConfig(3, Map.of("x", 3))) updates.incrementAndGet(); });
                Thread b = new Thread(() -> { if (sdk.updateConfig(4, Map.of("x", 4))) updates.incrementAndGet(); });
                a.start(); b.start(); a.join(); b.join();
                check(sdk.config().revision() == 4 && updates.get() >= 1);
            }
            check(sdk2.awaitLogClosed(5000));
        } finally {
            try (var files = Files.walk(dir)) {
                for (var path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
        System.out.println("YCommon independent core SDK tests passed");
    }
}
