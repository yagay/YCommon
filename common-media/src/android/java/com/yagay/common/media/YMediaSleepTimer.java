package com.yagay.common.media;

import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Cancellable sleep timer for media playback. Expiry callbacks run on the timer's single daemon
 * worker; the caller typically pauses the player there and updates UI on the main thread. */
public final class YMediaSleepTimer implements AutoCloseable {
    public static final long MAX_DURATION_MILLIS = 24L * 60 * 60 * 1000;
    private final ScheduledExecutorService scheduler;
    private final LongSupplier clock;
    private final boolean ownsScheduler;
    private ScheduledFuture<?> future;
    private long deadlineMillis;
    private boolean closed;

    public YMediaSleepTimer() {
        this(Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ycommon-sleep-timer");
            thread.setDaemon(true);
            return thread;
        }), System::currentTimeMillis, true);
    }

    public YMediaSleepTimer(ScheduledExecutorService scheduler, LongSupplier clock, boolean ownsScheduler) {
        this.scheduler = Objects.requireNonNull(scheduler);
        this.clock = clock == null ? System::currentTimeMillis : clock;
        this.ownsScheduler = ownsScheduler;
    }

    public synchronized void start(long durationMillis, Runnable onExpire) {
        if (durationMillis < 1 || durationMillis > MAX_DURATION_MILLIS) throw new IllegalArgumentException("duration");
        if (onExpire == null) throw new IllegalArgumentException("callback");
        startAt(clock.getAsLong() + durationMillis, onExpire);
    }

    public synchronized void startAt(long deadlineAtMillis, Runnable onExpire) {
        if (closed) throw new IllegalStateException("sleep timer closed");
        if (onExpire == null) throw new IllegalArgumentException("callback");
        long now = clock.getAsLong();
        if (deadlineAtMillis <= now) throw new IllegalArgumentException("deadline must be in the future");
        cancelInternal();
        deadlineMillis = deadlineAtMillis;
        final long target = deadlineAtMillis;
        future = scheduler.schedule(() -> fire(target, onExpire), deadlineAtMillis - now, TimeUnit.MILLISECONDS);
    }

    private void fire(long target, Runnable onExpire) {
        synchronized (this) {
            if (closed || deadlineMillis != target) return;
            deadlineMillis = 0;
            future = null;
        }
        try { onExpire.run(); } catch (RuntimeException ignored) {}
    }

    public synchronized boolean cancel() {
        boolean active = deadlineMillis > 0;
        cancelInternal();
        return active;
    }

    private void cancelInternal() {
        if (future != null) {
            future.cancel(false);
            future = null;
        }
        deadlineMillis = 0;
    }

    public synchronized boolean active() { return deadlineMillis > 0; }

    public synchronized long remainingMillis() {
        if (deadlineMillis <= 0) return 0;
        return Math.max(0, deadlineMillis - clock.getAsLong());
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        cancelInternal();
        if (ownsScheduler) scheduler.shutdownNow();
    }
}
