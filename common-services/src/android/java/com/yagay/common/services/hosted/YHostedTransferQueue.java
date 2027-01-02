package com.yagay.common.services.hosted;

import com.yagay.common.services.YTransferQueue;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import okhttp3.OkHttpClient;

/** Hosted-plugin transfer facade backed by the shared app-level download engine. */
public final class YHostedTransferQueue implements AutoCloseable {
    public enum State { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELED }

    public interface FinishListener { void onFinished(Task task, boolean success); }

    public static final class Task {
        private final String id;
        private final String url;
        private final String title;
        private final File destination;
        private final State state;
        private final long bytes;
        private final long totalBytes;
        private final String error;
        private final int attempts;
        private final int threadCount;
        private final long speedLimitBytesPerSecond;

        private Task(String id, String url, String title, File destination, State state,
                     long bytes, long totalBytes, String error, int attempts,
                     int threadCount, long speedLimitBytesPerSecond) {
            this.id = id;
            this.url = url;
            this.title = title;
            this.destination = destination;
            this.state = state;
            this.bytes = bytes;
            this.totalBytes = totalBytes;
            this.error = error;
            this.attempts = attempts;
            this.threadCount = threadCount;
            this.speedLimitBytesPerSecond = speedLimitBytesPerSecond;
        }

        private static Task from(YTransferQueue.Task task) {
            return new Task(task.id(), task.url(), task.title(), task.destination(),
                State.valueOf(task.state().name()), task.bytes(), task.totalBytes(), task.error(), task.attempts(),
                task.threadCount(), task.speedLimitBytesPerSecond());
        }

        public String id() { return id; }
        public String url() { return url; }
        public String title() { return title; }
        public File destination() { return destination; }
        public State state() { return state; }
        public long bytes() { return bytes; }
        public long totalBytes() { return totalBytes; }
        public String error() { return error; }
        public int attempts() { return attempts; }
        public int threadCount() { return threadCount; }
        public long speedLimitBytesPerSecond() { return speedLimitBytesPerSecond; }
        public int progressPercent() {
            if (totalBytes <= 0) return -1;
            return (int) Math.max(0, Math.min(100, bytes * 100 / totalBytes));
        }
    }

    public interface Listener { void onChanged(Task task); }

    private final OkHttpClient client;
    private final boolean ownsClient;
    private final YTransferQueue delegate;
    private volatile Listener listener;

    YHostedTransferQueue() {
        this(new OkHttpClient.Builder().followSslRedirects(true).build(), () -> true, null, true);
    }

    YHostedTransferQueue(OkHttpClient client) {
        this(client, () -> true, null, false);
    }

    YHostedTransferQueue(OkHttpClient client, BooleanSupplier gate, File journal) {
        this(client, gate, journal, false);
    }

    private YHostedTransferQueue(OkHttpClient client, BooleanSupplier gate, File journal, boolean ownsClient) {
        this.client = client;
        this.ownsClient = ownsClient;
        this.delegate = new YTransferQueue(client, gate, journal);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
        delegate.setListener(task -> {
            Listener current = this.listener;
            if (current != null) current.onChanged(Task.from(task));
        });
    }

    public String enqueue(String url, File destination, String title) {
        return enqueue(url, destination, title, null, null);
    }

    public String enqueue(String url, File destination, String title, Consumer<File> onComplete) {
        return enqueue(url, destination, title, onComplete, null);
    }

    public String enqueue(String url, File destination, String title, Consumer<File> onComplete,
                          FinishListener onFinished) {
        return delegate.enqueue(url, destination, title, onComplete,
            onFinished == null ? null : (task, success) -> onFinished.onFinished(Task.from(task), success));
    }

    public String enqueue(String url, File destination, String title, Map<String, String> headers,
                          String expectedSha256, int maxAttempts, long retryBackoffMillis, long maxBytes,
                          Consumer<File> onComplete, FinishListener onFinished) {
        return delegate.enqueue(url, destination, title, headers, expectedSha256, maxAttempts,
            retryBackoffMillis, maxBytes, onComplete,
            onFinished == null ? null : (task, success) -> onFinished.onFinished(Task.from(task), success));
    }

    public String enqueue(String url, File destination, String title, Map<String, String> headers,
                          String expectedSha256, int maxAttempts, long retryBackoffMillis, long maxBytes,
                          int threadCount, long speedLimitBytesPerSecond,
                          Consumer<File> onComplete, FinishListener onFinished) {
        return delegate.enqueue(url, destination, title, headers, expectedSha256, maxAttempts,
            retryBackoffMillis, maxBytes, threadCount, speedLimitBytesPerSecond, onComplete,
            onFinished == null ? null : (task, success) -> onFinished.onFinished(Task.from(task), success));
    }

    public List<Task> tasks() {
        List<Task> out = new ArrayList<>();
        for (YTransferQueue.Task task : delegate.tasks()) out.add(Task.from(task));
        return Collections.unmodifiableList(out);
    }

    public Task task(String id) {
        YTransferQueue.Task task = delegate.task(id);
        return task == null ? null : Task.from(task);
    }

    public boolean pause(String id) { return delegate.pause(id); }
    public boolean resume(String id) { return delegate.resume(id); }
    public boolean cancel(String id) { return delegate.cancel(id); }
    public boolean retry(String id) { return delegate.retry(id); }
    public boolean remove(String id) { return delegate.remove(id); }
    public void clearFinished() { delegate.clearFinished(); }

    @Override
    public void close() {
        delegate.close();
        if (ownsClient) {
            try { client.dispatcher().executorService().shutdown(); } catch (RuntimeException ignored) {}
            try { client.connectionPool().evictAll(); } catch (RuntimeException ignored) {}
        }
    }
}
