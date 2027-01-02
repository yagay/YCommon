package com.yagay.common.packages;

import com.yagay.common.services.YShizukuShell;
import com.yagay.common.sdk.privilege.YRootShell;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Explicit privilege backend selector (Root / Shizuku / none) with injectable shell for tests.
 * Never requests authorization, elevates silently or logs command output. Callers own command
 * allowlists, user confirmation and result handling; none mode fails closed. */
public final class YPrivilegeManager {
    public enum Mode { NONE, ROOT, SHIZUKU }

    public record Result(boolean ok, int exitCode, String stdout, String stderr, boolean timedOut, String error) {
        public Result {
            stdout = stdout == null ? "" : stdout;
            stderr = stderr == null ? "" : stderr;
            error = error == null ? "" : error;
        }
    }

    public interface Shell {
        boolean available();
        Result execute(String command, int timeoutMillis, int maxOutputBytes);
    }

    private final Mode mode;
    private final Shell shell;

    public YPrivilegeManager(Mode mode, Shell shell) {
        if (mode == null) throw new IllegalArgumentException("mode");
        if (mode != Mode.NONE && shell == null) throw new IllegalArgumentException("shell");
        this.mode = mode;
        this.shell = shell;
    }

    public Mode mode() { return mode; }
    public boolean available() { return mode != Mode.NONE && shell != null && shell.available(); }

    public Result execute(String command, int timeoutMillis, int maxOutputBytes) {
        if (command == null || command.trim().isEmpty() || command.length() > 8192)
            throw new IllegalArgumentException("command");
        if (timeoutMillis < 1 || timeoutMillis > 120_000) throw new IllegalArgumentException("timeout");
        if (maxOutputBytes < 1 || maxOutputBytes > 1024 * 1024) throw new IllegalArgumentException("output limit");
        if (mode == Mode.NONE || shell == null)
            return new Result(false, -1, "", "", false, "privilege mode none");
        try {
            return shell.execute(command, timeoutMillis, maxOutputBytes);
        } catch (RuntimeException | LinkageError failure) {
            return new Result(false, -1, "", "", false, "privilege backend unavailable");
        }
    }

    public static YPrivilegeManager none() {
        return new YPrivilegeManager(Mode.NONE, null);
    }

    public static YPrivilegeManager root() {
        return root(new YRootShell());
    }

    public static YPrivilegeManager root(final YRootShell rootShell) {
        Objects.requireNonNull(rootShell, "rootShell");
        return new YPrivilegeManager(Mode.ROOT, new Shell() {
            @Override public boolean available() { return !rootShell.isClosed() && rootShell.available(); }
            @Override public Result execute(String command, int timeoutMillis, int maxOutputBytes) {
                int seconds = Math.max(1, Math.min(60, (timeoutMillis + 999) / 1000));
                int limit = Math.max(1, Math.min(maxOutputBytes, 2 * 1024 * 1024));
                YRootShell.Result result = rootShell.execute(command, seconds, limit, false);
                return new Result(result.ok(), result.exitCode(), result.output(), "", result.status() == YRootShell.Status.TIMEOUT,
                    result.ok() ? "" : result.status().name());
            }
        });
    }

    public static YPrivilegeManager shizuku(ClassLoader loader) {
        return shizuku(new YShizukuShell(loader));
    }

    public static YPrivilegeManager shizuku(final YShizukuShell shizuku) {
        Objects.requireNonNull(shizuku, "shizuku");
        return new YPrivilegeManager(Mode.SHIZUKU, new Shell() {
            @Override public boolean available() { return shizuku.available(); }
            @Override public Result execute(String command, int timeoutMillis, int maxOutputBytes) {
                com.yagay.common.services.hosted.YHostedShizuku.Result result =
                    shizuku.execute(command, timeoutMillis, maxOutputBytes);
                return new Result(result.ok(), result.exitCode(), result.stdout(), result.stderr(), result.timedOut(),
                    result.ok() ? "" : "shizuku failed");
            }
        });
    }

    /** Optional long-lived serial executor for repeated privileged commands. It owns one daemon
     * worker and a bounded queue; callers must still confirm destructive operations. */
    public static final class SerialExecutor implements AutoCloseable {
        private final YPrivilegeManager manager;
        private final ThreadPoolExecutor executor;
        private final Set<CompletableFuture<Result>> pending = ConcurrentHashMap.newKeySet();
        private final Object stateLock = new Object();
        private boolean closed;

        public SerialExecutor(YPrivilegeManager manager) {
            if (manager == null) throw new IllegalArgumentException("manager");
            this.manager = manager;
            this.executor = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(32), runnable -> {
                    Thread thread = new Thread(runnable, "ycommon-privileged");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        }

        public CompletableFuture<Result> submit(String command, int timeoutMillis, int maxOutputBytes) {
            if (!manager.available()) return CompletableFuture.completedFuture(
                new Result(false, -1, "", "", false, "privilege unavailable"));
            CompletableFuture<Result> future = new CompletableFuture<>();
            synchronized (stateLock) {
                if (closed) return CompletableFuture.completedFuture(
                    new Result(false, -1, "", "", false, "privilege executor closed"));
                pending.add(future);
            }
            try {
                executor.execute(() -> {
                    try {
                        if (!future.isCancelled()) future.complete(manager.execute(command, timeoutMillis, maxOutputBytes));
                    } catch (RuntimeException | LinkageError failure) {
                        future.complete(new Result(false, -1, "", "", false, "privilege backend unavailable"));
                    } finally {
                        pending.remove(future);
                    }
                });
            } catch (RejectedExecutionException full) {
                pending.remove(future);
                return CompletableFuture.completedFuture(
                    new Result(false, -1, "", "", false, "privilege queue full"));
            }
            return future;
        }

        public boolean isShutdown() { return executor.isShutdown(); }

        @Override public void close() {
            List<CompletableFuture<Result>> snapshot;
            synchronized (stateLock) {
                closed = true;
                snapshot = new ArrayList<>(pending);
                pending.clear();
            }
            for (CompletableFuture<Result> future : snapshot) {
                future.complete(new Result(false, -1, "", "", false, "privilege executor closed"));
            }
            executor.shutdownNow();
        }
    }
}
