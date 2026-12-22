package com.yagay.common.sdk.concurrent;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Bounded, owner-scoped transient work. Close cancels queued/running tasks; tasks must honour interruption. */
public final class YTaskScope implements AutoCloseable {
    private final ThreadPoolExecutor executor;
    private final Set<FutureTask<?>> pending = new HashSet<>();
    private boolean closed;

    public YTaskScope(String name, int threads, int queueCapacity) {
        if (name == null || !name.matches("[A-Za-z0-9_.-]{1,80}") || threads < 1 || threads > 16
            || queueCapacity < 1 || queueCapacity > 1024) throw new IllegalArgumentException("scope limits");
        AtomicInteger serial = new AtomicInteger();
        executor = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(queueCapacity), task -> {
                Thread t = new Thread(task, name + "-" + serial.incrementAndGet());
                t.setDaemon(true);
                return t;
            });
        executor.allowCoreThreadTimeOut(true);
    }

    public synchronized <T> Future<T> submit(Callable<T> work) {
        if (closed) throw new RejectedExecutionException("scope closed");
        FutureTask<T> task = new FutureTask<T>(Objects.requireNonNull(work)) {
            @Override protected void done() {
                synchronized (YTaskScope.this) {
                    pending.remove(this);
                    executor.remove(this);
                }
            }
        };
        pending.add(task);
        try { executor.execute(task); }
        catch (RejectedExecutionException rejected) { task.cancel(false); throw rejected; }
        return task;
    }

    public synchronized int pendingCount() { return pending.size(); }

    @Override public void close() {
        List<FutureTask<?>> tasks;
        synchronized (this) {
            if (closed) return;
            closed = true;
            tasks = new ArrayList<>(pending);
        }
        executor.shutdownNow();
        for (FutureTask<?> task : tasks) task.cancel(true);
    }
}
