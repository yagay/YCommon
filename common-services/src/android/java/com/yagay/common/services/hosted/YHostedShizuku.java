package com.yagay.common.services.hosted;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Reflective Shizuku process bridge. Execution only runs when Shizuku is installed and authorized. */
public final class YHostedShizuku {
    public record Result(int exitCode, String stdout, String stderr, boolean timedOut, boolean ok) {}

    private YHostedShizuku() {}

    public static boolean available(ClassLoader loader) {
        try {
            Class<?> api = Class.forName("rikka.shizuku.Shizuku", false, loader);
            return Boolean.TRUE.equals(api.getMethod("pingBinder").invoke(null));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** Public wrapper for app-level facades; the caller owns the class loader and authorization. */
    public static Result execute(ClassLoader loader, String command, int timeoutMillis, int maxOutputBytes) {
        return exec(loader, command, timeoutMillis, maxOutputBytes);
    }

    static Result exec(ClassLoader loader, String command, int timeoutMillis, int maxOutputBytes) {
        if (command == null || command.trim().isEmpty()) throw new IllegalArgumentException("command");
        int timeout = Math.max(100, Math.min(timeoutMillis <= 0 ? 10000 : timeoutMillis, 120000));
        int limit = Math.max(1024, Math.min(maxOutputBytes <= 0 ? 65536 : maxOutputBytes, 1024 * 1024));
        try {
            Class<?> api = Class.forName("rikka.shizuku.Shizuku", false, loader);
            Method newProcess = api.getMethod("newProcess", String[].class, String[].class, String.class);
            Process process = (Process) newProcess.invoke(null, new String[]{"/system/bin/sh", "-c", command}, null, null);
            if (process == null) return new Result(-1, "", "process unavailable", false, false);
            ByteArrayOutputStream stdout = new ByteArrayOutputStream();
            ByteArrayOutputStream stderr = new ByteArrayOutputStream();
            Thread outReader = streamReader(process.getInputStream(), stdout, limit);
            Thread errReader = streamReader(process.getErrorStream(), stderr, limit);
            outReader.start();
            errReader.start();
            boolean finished = process.waitFor(timeout, TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                outReader.join(500);
                errReader.join(500);
                return new Result(-1, new String(stdout.toByteArray(), StandardCharsets.UTF_8),
                        new String(stderr.toByteArray(), StandardCharsets.UTF_8), true, false);
            }
            outReader.join(1000);
            errReader.join(1000);
            int exit = process.exitValue();
            return new Result(exit, new String(stdout.toByteArray(), StandardCharsets.UTF_8),
                    new String(stderr.toByteArray(), StandardCharsets.UTF_8), false, exit == 0);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | InterruptedException error) {
            if (error instanceof InterruptedException) Thread.currentThread().interrupt();
            return new Result(-1, "", error.getMessage() == null ? "shizuku unavailable" : error.getMessage(), false, false);
        }
    }

    private static Thread streamReader(InputStream input, ByteArrayOutputStream output, int limit) {
        Thread thread = new Thread(() -> {
            byte[] buffer = new byte[8192];
            int total = 0;
            try (InputStream in = input) {
                int n;
                while ((n = in.read(buffer)) != -1) {
                    int allowed = Math.min(n, Math.max(0, limit - total));
                    if (allowed > 0) { output.write(buffer, 0, allowed); total += allowed; }
                    if (total >= limit) break;
                }
            } catch (java.io.IOException ignored) {}
        }, "ycommon-shizuku-stream");
        thread.setDaemon(true);
        return thread;
    }
}
