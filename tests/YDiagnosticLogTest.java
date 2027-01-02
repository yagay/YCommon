package com.yagay.common.sdk.diagnostic;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipInputStream;

public final class YDiagnosticLogTest {
    static void check(boolean value) {
        if (!value) throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("ydiagnostic-log-test");
        Thread.UncaughtExceptionHandler initial = Thread.getDefaultUncaughtExceptionHandler();
        AtomicInteger delegated = new AtomicInteger();
        Thread.UncaughtExceptionHandler sentinel = (thread, error) -> delegated.incrementAndGet();
        Thread.setDefaultUncaughtExceptionHandler(sentinel);
        try {
            YDiagnosticLog log = new YDiagnosticLog(root.toFile(), "sample", "app", 123);
            try {
                log.configure(true, true);
                log.lifecycle("activity.created");
                check(log.measure(YDiagnosticLog.Category.TASK, "test.measure", () -> 42) == 42);
                try {
                    log.measure(YDiagnosticLog.Category.TASK, "test.failure", () -> {
                        throw new java.io.IOException("test");
                    });
                    throw new AssertionError();
                } catch (java.io.IOException expected) {
                }
                log.network("request", 200, 12);
                log.privilege("root.check", false, 8);
                log.setting("show_controls");
                log.registerSection("feature-status",
                        () -> "password=hidden-secret\nstate=ok\nhttps://private.invalid/path");
                log.registerSection("broken", () -> {
                    throw new IllegalStateException("hidden-user-content");
                });
                log.installCrashCapture();
                Thread.getDefaultUncaughtExceptionHandler()
                        .uncaughtException(Thread.currentThread(), new IllegalStateException("hidden-crash-message"));
                check(delegated.get() == 1);
                var report = log.snapshot();
                String all = String.join("\n", report.values());
                check(all.contains("activity.created"));
                check(all.contains("test.measure"));
                check(all.contains("category=CRASH"));
                check(all.contains("local_flush=true"));
                check(report.containsKey("reports/feature-status.txt"));
                check(report.containsKey("reports/broken.txt"));
                check(all.contains("Unavailable: IllegalStateException"));
                check(!all.contains("hidden-secret"));
                check(!all.contains("private.invalid"));
                check(!all.contains("hidden-crash-message"));
                check(!all.contains("hidden-user-content"));
                ByteArrayOutputStream exported = new ByteArrayOutputStream();
                log.exportZip(exported, 1024 * 1024);
                int entries = 0;
                try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(exported.toByteArray()))) {
                    while (zip.getNextEntry() != null) entries++;
                }
                check(entries > 2);
                check(log.clearHistory());
                check(!log.snapshot().get("timeline.txt").contains("activity.created"));
            } finally {
                log.close();
                check(log.awaitClosed(3000));
            }
            check(Thread.getDefaultUncaughtExceptionHandler() == sentinel);
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(initial);
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
        System.out.println("YDiagnosticLogTest passed");
    }
}
