package com.yagay.common.services;

import android.content.ContentResolver;
import android.net.Uri;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** App-level durable download queue with Range resume, headers, checksum verification, bounded
 * auto-retry, pause/resume/cancel, progress callbacks, optional SAF finalization and TSV journal.
 * Callbacks and network work run on a dedicated daemon worker; never touch the main thread. */
public class YTransferQueue implements AutoCloseable {
    public enum State { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELED }

    public interface FinishListener { void onFinished(Task task, boolean success); }

    public interface Listener { void onChanged(Task task); }

    public static final int MAX_TASKS = 128;
    private static final long PERSIST_STEP = 1024 * 1024;
    private static final long MAX_RETRY_BACKOFF = 60_000;

    public static final class Task {
        private final String id;
        private final String url;
        private final String title;
        private final File destination;
        private final ContentResolver safResolver;
        private final Uri safDestination;
        private final Map<String, String> headers;
        private final String expectedSha256;
        private final int maxAttempts;
        private final long retryBackoffMillis;
        private final long maxBytes;
        private final int threadCount;
        private final long speedLimitBytesPerSecond;
        private final Consumer<File> onComplete;
        private final FinishListener onFinished;
        private volatile State state = State.QUEUED;
        private volatile long bytes;
        private volatile long totalBytes = -1;
        private volatile String error = "";
        private volatile String sha256 = "";
        private volatile int attempts;
        private volatile boolean stopRequested;
        private boolean finishNotified;
        private long persistedBytes;
        private long nextAttemptAt;

        private Task(String id, String url, String title, File destination, ContentResolver safResolver,
                     Uri safDestination, Map<String, String> headers, String expectedSha256, int maxAttempts,
                     long retryBackoffMillis, long maxBytes, int threadCount, long speedLimitBytesPerSecond,
                     Consumer<File> onComplete, FinishListener onFinished) {
            this.id = id;
            this.url = url;
            this.title = title;
            this.destination = destination;
            this.safResolver = safResolver;
            this.safDestination = safDestination;
            this.headers = headers == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
            this.expectedSha256 = expectedSha256 == null ? "" : expectedSha256;
            this.maxAttempts = Math.max(1, Math.min(10, maxAttempts));
            this.retryBackoffMillis = Math.max(0, Math.min(MAX_RETRY_BACKOFF, retryBackoffMillis));
            this.maxBytes = Math.max(0, maxBytes);
            this.threadCount = Math.max(1, Math.min(8, threadCount));
            this.speedLimitBytesPerSecond = Math.max(0L, speedLimitBytesPerSecond);
            this.onComplete = onComplete;
            this.onFinished = onFinished;
        }

        public String id() { return id; }
        public String url() { return url; }
        public String title() { return title; }
        public File destination() { return destination; }
        public Uri safUri() { return safDestination; }
        public Map<String, String> headers() { return headers; }
        public String expectedSha256() { return expectedSha256; }
        public String sha256() { return sha256; }
        public int maxAttempts() { return maxAttempts; }
        public long retryBackoffMillis() { return retryBackoffMillis; }
        public long maxBytes() { return maxBytes; }
        public int threadCount() { return threadCount; }
        public long speedLimitBytesPerSecond() { return speedLimitBytesPerSecond; }
        public State state() { return state; }
        public long bytes() { return bytes; }
        public long totalBytes() { return totalBytes; }
        public String error() { return error; }
        public int attempts() { return attempts; }
        public boolean safDestination() { return safDestination != null; }
        public int progressPercent() {
            long total = totalBytes;
            if (total <= 0) return -1;
            return (int) Math.max(0, Math.min(100, bytes * 100 / total));
        }
    }

    private final OkHttpClient client;
    private final boolean ownsClient;
    private final ScheduledExecutorService scheduler;
    private final BooleanSupplier gate;
    private final File journal;
    private final Map<String, Task> tasks = new LinkedHashMap<>();
    private final ArrayDeque<Task> queued = new ArrayDeque<>();
    private volatile Listener listener;
    private final List<Call> activeCalls = Collections.synchronizedList(new ArrayList<>());
    private final List<ResponseBody> activeBodies = Collections.synchronizedList(new ArrayList<>());
    private boolean scheduled;
    private boolean closed;

    public YTransferQueue() {
        this(new OkHttpClient.Builder().followSslRedirects(true).build(), () -> true, null, true);
    }

    public YTransferQueue(OkHttpClient client) {
        this(client, () -> true, null, false);
    }

    public YTransferQueue(OkHttpClient client, BooleanSupplier gate, File journal) {
        this(client, gate, journal, false);
    }

    private YTransferQueue(OkHttpClient client, BooleanSupplier gate, File journal, boolean ownsClient) {
        this.client = Objects.requireNonNull(client, "client");
        this.ownsClient = ownsClient;
        this.gate = gate == null ? () -> true : gate;
        this.journal = journal;
        AtomicInteger counter = new AtomicInteger();
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "ycommon-transfer-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        this.scheduler = Executors.newSingleThreadScheduledExecutor(factory);
        loadJournal();
        synchronized (this) {
            if (!queued.isEmpty()) scheduleLocked(0);
        }
    }

    private void ensureAllowed() {
        if (!gate.getAsBoolean()) throw new SecurityException("Internet access denied");
    }

    public void setListener(Listener listener) { this.listener = listener; }

    public String enqueue(String url, File destination, String title) {
        return enqueue(url, destination, title, null, null);
    }

    public String enqueue(String url, File destination, String title, Consumer<File> onComplete) {
        return enqueue(url, destination, title, onComplete, null);
    }

    public String enqueue(String url, File destination, String title, Consumer<File> onComplete,
                          FinishListener onFinished) {
        return enqueue(url, destination, title, null, "", 1, 0, 0, onComplete, onFinished);
    }

    public String enqueue(String url, File destination, String title, Map<String, String> headers,
                          String expectedSha256, int maxAttempts, long retryBackoffMillis, long maxBytes,
                          Consumer<File> onComplete, FinishListener onFinished) {
        return enqueue(url, destination, title, headers, expectedSha256, maxAttempts, retryBackoffMillis, maxBytes,
            1, 0, onComplete, onFinished);
    }

    /** Enqueue a file download with optional segmented range downloads and a shared speed limit. */
    public String enqueue(String url, File destination, String title, Map<String, String> headers,
                          String expectedSha256, int maxAttempts, long retryBackoffMillis, long maxBytes,
                          int threadCount, long speedLimitBytesPerSecond,
                          Consumer<File> onComplete, FinishListener onFinished) {
        ensureAllowed();
        validateUrl(url);
        if (destination == null) throw new IllegalArgumentException("destination");
        Map<String, String> safeHeaders = sanitizeHeaders(headers);
        Task task = new Task(UUID.randomUUID().toString(), url, title == null ? "" : title, destination, null,
            null, safeHeaders, expectedSha256, maxAttempts, retryBackoffMillis, maxBytes,
            threadCount, speedLimitBytesPerSecond, onComplete, onFinished);
        return enqueueTask(task);
    }

    /** Download to a caller-selected SAF document. Data is streamed to a private temp file first
     * so Range resume and checksum verification work before the destination is replaced. */
    public String enqueue(String url, ContentResolver resolver, Uri destination, String title,
                          Consumer<File> onComplete, FinishListener onFinished) {
        return enqueue(url, resolver, destination, title, Collections.emptyMap(), "", 1, 0, 0,
            1, 0, onComplete, onFinished);
    }

    /** Download to a caller-selected SAF document with headers, verification and optional segmentation. */
    public String enqueue(String url, ContentResolver resolver, Uri destination, String title,
                          Map<String, String> headers, String expectedSha256, int maxAttempts,
                          long retryBackoffMillis, long maxBytes, int threadCount,
                          long speedLimitBytesPerSecond, Consumer<File> onComplete,
                          FinishListener onFinished) {
        ensureAllowed();
        validateUrl(url);
        if (resolver == null || destination == null) throw new IllegalArgumentException("SAF destination");
        if (!"content".equals(destination.getScheme())) throw new IllegalArgumentException("SAF content URI required");
        Map<String, String> safeHeaders = sanitizeHeaders(headers);
        File temp;
        try {
            File parent = journal != null && journal.getParentFile() != null ? journal.getParentFile() : null;
            temp = File.createTempFile("ycommon-transfer-", ".part", parent);
        } catch (IOException error) {
            throw new IllegalStateException("transfer temp unavailable", error);
        }
        Task task = new Task(UUID.randomUUID().toString(), url, title == null ? "" : title, temp, resolver,
            destination, safeHeaders, expectedSha256, maxAttempts, retryBackoffMillis, maxBytes,
            threadCount, speedLimitBytesPerSecond, onComplete, onFinished);
        return enqueueTask(task);
    }

    private static void validateUrl(String url) {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))
            || url.chars().anyMatch(c -> c <= 32 || c == 127))
            throw new IllegalArgumentException("HTTP URL required");
    }

    private static Map<String, String> sanitizeHeaders(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) return Collections.emptyMap();
        if (headers.size() > 32) throw new IllegalArgumentException("header limit");
        Map<String, String> safe = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || !key.matches("[A-Za-z0-9!#$%&'*+.^_|~-]{1,128}") || value == null
                || value.length() > 4096 || value.chars().anyMatch(c -> c < 32 || c == 127))
                throw new IllegalArgumentException("invalid header");
            String lower = key.toLowerCase(Locale.ROOT);
            if (Arrays.asList("host", "connection", "content-length", "transfer-encoding", "range", "accept-encoding").contains(lower))
                throw new IllegalArgumentException("reserved header");
            safe.put(key, value);
        }
        return safe;
    }

    private String enqueueTask(Task task) {
        synchronized (this) {
            if (closed) throw new IllegalStateException("queue closed");
            if (tasks.size() >= MAX_TASKS) throw new IllegalStateException("queue limit");
            tasks.put(task.id(), task);
            queued.addLast(task);
            persistLocked();
            scheduleLocked(0);
        }
        notifyTask(task);
        return task.id();
    }

    public List<Task> tasks() {
        synchronized (this) { return Collections.unmodifiableList(new ArrayList<>(tasks.values())); }
    }

    public Task task(String id) {
        synchronized (this) { return tasks.get(id); }
    }

    public boolean pause(String id) {
        Task task;
        synchronized (this) {
            task = tasks.get(id);
            if (task == null || (task.state != State.QUEUED && task.state != State.RUNNING)) return false;
            queued.remove(task);
            task.stopRequested = true;
            task.nextAttemptAt = 0;
            task.state = State.PAUSED;
            persistLocked();
        }
        interruptActive();
        notifyTask(task);
        return true;
    }

    public boolean resume(String id) {
        ensureAllowed();
        Task task;
        synchronized (this) {
            task = tasks.get(id);
            if (task == null || task.state != State.PAUSED) return false;
            task.state = State.QUEUED;
            task.stopRequested = false;
            task.finishNotified = false;
            task.nextAttemptAt = 0;
            queued.addLast(task);
            persistLocked();
            scheduleLocked(0);
        }
        notifyTask(task);
        return true;
    }

    public boolean cancel(String id) {
        Task task;
        synchronized (this) {
            task = tasks.get(id);
            if (task == null) return false;
            if (task.state == State.COMPLETED || task.state == State.CANCELED) return false;
            queued.remove(task);
            task.stopRequested = true;
            task.nextAttemptAt = 0;
            task.state = State.CANCELED;
            persistLocked();
        }
        interruptActive();
        notifyTask(task);
        finishIfTerminal(task);
        return true;
    }

    public boolean retry(String id) {
        ensureAllowed();
        Task task;
        synchronized (this) {
            task = tasks.get(id);
            if (task == null || (task.state != State.FAILED && task.state != State.CANCELED)) return false;
            task.error = "";
            task.stopRequested = false;
            task.finishNotified = false;
            task.nextAttemptAt = 0;
            task.state = State.QUEUED;
            queued.addLast(task);
            persistLocked();
            scheduleLocked(0);
        }
        notifyTask(task);
        return true;
    }

    public boolean remove(String id) {
        Task task;
        synchronized (this) {
            task = tasks.get(id);
            if (task == null) return false;
            queued.remove(task);
            task.stopRequested = true;
            if (task.state != State.COMPLETED) task.state = State.CANCELED;
            tasks.remove(id);
            persistLocked();
        }
        interruptActive();
        cleanupTemp(task);
        notifyTask(task);
        finishIfTerminal(task);
        return true;
    }

    public synchronized void clearFinished() {
        tasks.entrySet().removeIf(entry -> {
            State state = entry.getValue().state;
            if (state == State.COMPLETED || state == State.CANCELED || state == State.FAILED) {
                cleanupTemp(entry.getValue());
                return true;
            }
            return false;
        });
        persistLocked();
    }

    private static void cleanupTemp(Task task) {
        if (task.safDestination != null && task.destination != null && task.destination.isFile()) {
            try { task.destination.delete(); } catch (RuntimeException ignored) {}
        }
    }

    private void interruptActive() {
        List<Call> calls;
        synchronized (activeCalls) { calls = new ArrayList<>(activeCalls); }
        for (Call call : calls) try { call.cancel(); } catch (RuntimeException ignored) {}
        List<ResponseBody> bodies;
        synchronized (activeBodies) { bodies = new ArrayList<>(activeBodies); }
        for (ResponseBody body : bodies) try { body.close(); } catch (RuntimeException ignored) {}
    }

    private void scheduleLocked(long delayMillis) {
        if (scheduled || closed) return;
        scheduled = true;
        try {
            scheduler.schedule(this::drain, Math.max(0, delayMillis), TimeUnit.MILLISECONDS);
        } catch (RuntimeException rejected) {
            scheduled = false;
        }
    }

    private void drain() {
        Task next;
        synchronized (this) {
            scheduled = false;
            next = queued.pollFirst();
            while (next != null && next.state != State.QUEUED) next = queued.pollFirst();
            if (next == null || closed) return;
            long waitUntil = next.nextAttemptAt - System.currentTimeMillis();
            if (waitUntil > 0) {
                queued.addFirst(next);
                scheduleLocked(waitUntil);
                return;
            }
            next.stopRequested = false;
            next.finishNotified = false;
            next.nextAttemptAt = 0;
            next.state = State.RUNNING;
            next.attempts++;
            persistLocked();
        }
        notifyTask(next);
        try {
            run(next);
        } finally {
            long delay = 0;
            synchronized (this) {
                if (next.state == State.QUEUED && next.nextAttemptAt > 0) {
                    delay = Math.max(0, next.nextAttemptAt - System.currentTimeMillis());
                }
                scheduleLocked(delay);
            }
        }
    }

    private void run(Task task) {
        File destination = task.destination;
        File parent = destination.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            fail(task, "cannot create destination directory");
            finishIfTerminal(task);
            return;
        }
        if (!gate.getAsBoolean()) {
            fail(task, "Internet access denied");
            finishIfTerminal(task);
            return;
        }
        long existing = destination.isFile() ? destination.length() : 0;
        if (existing == 0 && task.bytes != 0) {
            synchronized (this) {
                task.bytes = 0;
                task.persistedBytes = 0;
            }
        }
        if (task.maxBytes > 0 && existing > task.maxBytes) {
            fail(task, "transfer size limit");
            finishIfTerminal(task);
            return;
        }
        try {
            long rangeTotal = task.threadCount > 1 && existing == 0 ? probeRangeTotal(task) : -1;
            if (rangeTotal > 1) {
                if (task.maxBytes > 0 && rangeTotal > task.maxBytes) throw new IOException("transfer size limit");
                task.totalBytes = rangeTotal;
                notifyTask(task);
                if (!runSegmented(task, rangeTotal)) return;
            } else {
                if (!runSingle(task, destination, existing)) return;
            }
            finishSuccess(task);
        } catch (IOException error) {
            boolean retry = false;
            synchronized (this) {
                if (task.state == State.RUNNING && !task.stopRequested) {
                    if (!destination.isFile() || destination.length() == 0) {
                        task.bytes = 0;
                        task.persistedBytes = 0;
                    }
                    String message = error.getMessage() == null ? "download failed" : error.getMessage();
                    if (task.attempts < task.maxAttempts && gate.getAsBoolean()) {
                        task.state = State.QUEUED;
                        task.error = message;
                        task.nextAttemptAt = System.currentTimeMillis()
                            + Math.min(MAX_RETRY_BACKOFF, task.retryBackoffMillis * (1L << Math.min(5, task.attempts - 1)));
                        queued.addFirst(task);
                        retry = true;
                    } else {
                        task.state = State.FAILED;
                        task.error = message;
                    }
                    persistLocked();
                }
            }
            notifyTask(task);
            if (!retry) finishIfTerminal(task);
        } catch (RuntimeException error) {
            fail(task, error.getMessage() == null ? "download failed" : error.getMessage());
        } finally {
            if (task.state != State.QUEUED) finishIfTerminal(task);
        }
    }

    private Request.Builder baseRequest(Task task) {
        Request.Builder builder = new Request.Builder().url(task.url);
        for (Map.Entry<String, String> header : task.headers.entrySet()) {
            builder.header(header.getKey(), header.getValue());
        }
        return builder;
    }

    private long probeRangeTotal(Task task) {
        Call call = client.newCall(baseRequest(task).head().build());
        activeCalls.add(call);
        try (Response response = call.execute()) {
            if (!response.isSuccessful()) return -1;
            String accept = response.header("Accept-Ranges");
            if (accept == null || !accept.toLowerCase(Locale.ROOT).contains("bytes")) return -1;
            String raw = response.header("Content-Length");
            if (raw == null) return -1;
            long total = Long.parseLong(raw.trim());
            return total > 0 ? total : -1;
        } catch (IOException | RuntimeException error) {
            return -1;
        } finally {
            activeCalls.remove(call);
        }
    }

    private static long parseTotal(Response response, long existing, long length) {
        long total = -1;
        String contentRange = response.header("Content-Range");
        if (contentRange != null) {
            int slash = contentRange.lastIndexOf('/');
            if (slash >= 0) {
                String raw = contentRange.substring(slash + 1).trim();
                if (!"*".equals(raw)) {
                    try { total = Long.parseLong(raw); } catch (NumberFormatException ignored) {}
                }
            }
        }
        if (total < 0 && length >= 0) total = existing + length;
        return total;
    }

    private boolean runSingle(Task task, File destination, long existing) throws IOException {
        Request.Builder builder = baseRequest(task).get();
        if (existing > 0) builder.header("Range", "bytes=" + existing + "-");
        Call call = client.newCall(builder.build());
        activeCalls.add(call);
        Response response = null;
        try {
            response = call.execute();
            ResponseBody body = response.body();
            if (body != null) activeBodies.add(body);
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            boolean partial = response.code() == 206;
            if (existing > 0 && !partial) existing = 0;
            synchronized (this) {
                task.bytes = existing;
                task.persistedBytes = existing;
            }
            long length = body == null ? -1 : body.contentLength();
            long total = parseTotal(response, existing, length);
            if (task.maxBytes > 0 && total > task.maxBytes) throw new IOException("transfer size limit");
            task.totalBytes = total;
            notifyTask(task);
            long startNanos = System.nanoTime();
            long throttled = 0;
            try (InputStream in = bodyStream(response); OutputStream out = new FileOutputStream(destination, existing > 0)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    if (task.stopRequested) {
                        out.flush();
                        return false;
                    }
                    if (!gate.getAsBoolean()) throw new IOException("Internet access denied");
                    if (task.maxBytes > 0 && read > task.maxBytes - task.bytes) throw new IOException("transfer size limit");
                    out.write(buffer, 0, read);
                    addBytes(task, read);
                    throttled += read;
                    if (task.speedLimitBytesPerSecond > 0) {
                        throttle(task, startNanos, throttled, task.speedLimitBytesPerSecond);
                    }
                    if (task.bytes - task.persistedBytes >= PERSIST_STEP) {
                        synchronized (this) {
                            task.persistedBytes = task.bytes;
                            persistLocked();
                        }
                    }
                    notifyTask(task);
                }
            }
            return !task.stopRequested;
        } finally {
            ResponseBody body = response == null ? null : response.body();
            if (body != null) activeBodies.remove(body);
            activeCalls.remove(call);
            if (response != null) response.close();
        }
    }

    private long downloadSegment(Task task, long start, long end, File part, long speedLimit) throws IOException {
        long expected = end - start + 1;
        Call call = client.newCall(baseRequest(task).header("Range", "bytes=" + start + "-" + end).get().build());
        activeCalls.add(call);
        Response response = null;
        try {
            response = call.execute();
            ResponseBody body = response.body();
            if (body != null) activeBodies.add(body);
            if (response.code() != 206) throw new IOException("range unsupported");
            if (body == null) throw new IOException("empty response");
            try (InputStream in = body.byteStream(); OutputStream out = new FileOutputStream(part, false)) {
                byte[] buffer = new byte[65536];
                long written = 0;
                long startNanos = System.nanoTime();
                int read;
                while ((read = in.read(buffer)) != -1) {
                    if (task.stopRequested) throw new IOException("transfer stopped");
                    if (!gate.getAsBoolean()) throw new IOException("Internet access denied");
                    if (written + read > expected) throw new IOException("segment overflow");
                    if (task.maxBytes > 0 && task.bytes + read > task.maxBytes) throw new IOException("transfer size limit");
                    out.write(buffer, 0, read);
                    written += read;
                    addBytes(task, read);
                    if (speedLimit > 0) throttle(task, startNanos, written, speedLimit);
                    if (task.bytes - task.persistedBytes >= PERSIST_STEP) {
                        synchronized (this) {
                            task.persistedBytes = task.bytes;
                            persistLocked();
                        }
                    }
                    notifyTask(task);
                }
                if (written != expected) throw new IOException("segment incomplete");
                return written;
            }
        } finally {
            ResponseBody body = response == null ? null : response.body();
            if (body != null) activeBodies.remove(body);
            activeCalls.remove(call);
            if (response != null) response.close();
        }
    }

    private boolean runSegmented(Task task, long total) throws IOException {
        int count = (int) Math.min(8L, Math.min(task.threadCount, total));
        if (count < 2) return false;
        File parent = task.destination.getParentFile();
        if (parent == null) parent = new File(".");
        File[] parts = new File[count];
        ExecutorService executor = Executors.newFixedThreadPool(count, runnable -> {
            Thread thread = new Thread(runnable, "ycommon-transfer-segment");
            thread.setDaemon(true);
            return thread;
        });
        try {
            for (int index = 0; index < count; index++) {
                parts[index] = File.createTempFile("ycommon-part-", ".part", parent);
            }
            long segmentLimit = task.speedLimitBytesPerSecond > 0
                ? Math.max(1L, task.speedLimitBytesPerSecond / count) : 0;
            List<Future<Long>> futures = new ArrayList<>();
            for (int index = 0; index < count; index++) {
                long start = total * index / count;
                long end = total * (index + 1) / count - 1;
                File part = parts[index];
                futures.add(executor.submit(() -> downloadSegment(task, start, end, part, segmentLimit)));
            }
            long sum = 0;
            try {
                for (Future<Long> future : futures) {
                    try {
                        sum += future.get();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException("transfer interrupted", interrupted);
                    } catch (ExecutionException failed) {
                        Throwable cause = failed.getCause();
                        if (cause instanceof IOException) throw (IOException) cause;
                        throw new IOException("segment failed", cause);
                    }
                }
            } catch (IOException | RuntimeException failed) {
                interruptActive();
                throw failed;
            }
            if (task.stopRequested) return false;
            if (sum != total) throw new IOException("segment size mismatch");
            try (OutputStream out = new FileOutputStream(task.destination, false)) {
                byte[] buffer = new byte[65536];
                for (File part : parts) {
                    try (InputStream in = new FileInputStream(part)) {
                        int read;
                        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                    }
                }
            } catch (IOException mergeFailure) {
                try { task.destination.delete(); } catch (RuntimeException ignored) {}
                synchronized (this) {
                    task.bytes = 0;
                    task.persistedBytes = 0;
                    task.totalBytes = -1;
                }
                throw mergeFailure;
            }
            synchronized (this) {
                task.bytes = total;
                task.persistedBytes = total;
                persistLocked();
            }
            notifyTask(task);
            return true;
        } finally {
            executor.shutdownNow();
            for (File part : parts) {
                if (part != null) try { part.delete(); } catch (RuntimeException ignored) {}
            }
        }
    }

    private void addBytes(Task task, long delta) {
        synchronized (this) { task.bytes += delta; }
    }

    private static void throttle(Task task, long startNanos, long bytes, long limit) throws IOException {
        if (limit <= 0 || bytes <= 0) return;
        long targetNanos = (long) ((double) bytes * 1_000_000_000.0 / limit);
        while (true) {
            if (task.stopRequested) return;
            long remaining = targetNanos - (System.nanoTime() - startNanos);
            if (remaining <= 0) return;
            long sleepMillis = Math.max(1L, Math.min(100L, remaining / 1_000_000L));
            try {
                Thread.sleep(sleepMillis);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException("transfer interrupted", interrupted);
            }
        }
    }

    private void finishSuccess(Task task) throws IOException {
        task.totalBytes = Math.max(task.totalBytes, task.bytes);
        String digest = sha256(task.destination);
        task.sha256 = digest;
        if (!task.expectedSha256.isEmpty() && !task.expectedSha256.equalsIgnoreCase(digest)) {
            if (task.destination.isFile() && !task.destination.delete()) task.destination.deleteOnExit();
            synchronized (this) {
                task.bytes = 0;
                task.persistedBytes = 0;
            }
            throw new IOException("checksum mismatch");
        }
        if (task.safDestination != null) publishSaf(task);
        boolean completed;
        synchronized (this) {
            completed = task.state == State.RUNNING;
            if (completed) {
                task.state = State.COMPLETED;
                task.error = "";
                persistLocked();
            }
        }
        notifyTask(task);
        if (completed && task.onComplete != null) {
            try { task.onComplete.accept(task.destination); } catch (RuntimeException ignored) {}
        }
    }

    private static void publishSaf(Task task) throws IOException {
        if (task.safResolver == null || task.safDestination == null) throw new IOException("SAF destination unavailable");
        try (InputStream in = new FileInputStream(task.destination);
             OutputStream out = task.safResolver.openOutputStream(task.safDestination, "wt")) {
            if (out == null) throw new IOException("SAF destination unavailable");
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            out.flush();
        }
    }

    private static InputStream bodyStream(Response response) throws IOException {
        ResponseBody body = response.body();
        if (body == null) throw new IOException("empty response");
        return body.byteStream();
    }

    private static String sha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new FileInputStream(file)) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) hex.append(String.format(Locale.US, "%02x", b & 0xff));
            return hex.toString();
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException("SHA-256 unavailable", unavailable);
        }
    }

    private void fail(Task task, String message) {
        synchronized (this) {
            if (task.state == State.RUNNING) {
                task.state = State.FAILED;
                task.error = message;
                persistLocked();
            }
        }
        notifyTask(task);
    }

    private void finishIfTerminal(Task task) {
        boolean notify = false;
        synchronized (this) {
            State state = task.state;
            if ((state == State.COMPLETED || state == State.FAILED || state == State.CANCELED) && !task.finishNotified) {
                task.finishNotified = true;
                notify = true;
            }
        }
        if (notify && task.onFinished != null) {
            try { task.onFinished.onFinished(task, task.state == State.COMPLETED); } catch (RuntimeException ignored) {}
        }
    }

    private void notifyTask(Task task) {
        Listener current = listener;
        if (current == null) return;
        try { current.onChanged(task); } catch (RuntimeException ignored) {}
    }

    private void loadJournal() {
        if (journal == null || !journal.isFile()) return;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(journal), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\t", -1);
                if (parts.length < 9) continue;
                try {
                    String id = parts[0];
                    String url = decode(parts[1]);
                    String title = decode(parts[2]);
                    File destination = new File(decode(parts[3]));
                    State state = State.valueOf(parts[4]);
                    String expected = parts.length > 9 ? decode(parts[9]) : "";
                    int maxAttempts = parts.length > 10 ? Integer.parseInt(parts[10]) : 1;
                    long backoff = parts.length > 11 ? Long.parseLong(parts[11]) : 0;
                    long maxBytes = parts.length > 12 ? Long.parseLong(parts[12]) : 0;
                    int threadCount = parts.length > 13 ? Integer.parseInt(parts[13]) : 1;
                    long speedLimit = parts.length > 14 ? Long.parseLong(parts[14]) : 0L;
                    Task task = new Task(id, url, title, destination, null, null, Collections.emptyMap(), expected,
                        maxAttempts, backoff, maxBytes, threadCount, speedLimit, null, null);
                    task.bytes = Math.max(0, Long.parseLong(parts[5]));
                    task.totalBytes = Long.parseLong(parts[6]);
                    task.attempts = Math.max(0, Integer.parseInt(parts[7]));
                    task.error = decode(parts[8]);
                    if (state == State.RUNNING) state = State.QUEUED;
                    task.state = state;
                    if (tasks.containsKey(id)) continue;
                    if (tasks.size() >= MAX_TASKS) break;
                    if (state == State.QUEUED) queued.addLast(task);
                    tasks.put(id, task);
                } catch (RuntimeException ignored) {}
            }
        } catch (IOException ignored) {}
    }

    private void persistLocked() {
        if (journal == null) return;
        File parent = journal.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) return;
        File temp = new File(parent == null ? new File(".") : parent, journal.getName() + ".tmp");
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(temp), StandardCharsets.UTF_8))) {
            for (Task task : tasks.values()) {
                writer.write(task.id);
                writer.write('\t');
                writer.write(encode(task.url));
                writer.write('\t');
                writer.write(encode(task.title));
                writer.write('\t');
                writer.write(encode(task.destination.getPath()));
                writer.write('\t');
                writer.write(task.state.name());
                writer.write('\t');
                writer.write(Long.toString(task.bytes));
                writer.write('\t');
                writer.write(Long.toString(task.totalBytes));
                writer.write('\t');
                writer.write(Integer.toString(task.attempts));
                writer.write('\t');
                writer.write(encode(task.error == null ? "" : task.error));
                writer.write('\t');
                writer.write(encode(task.expectedSha256));
                writer.write('\t');
                writer.write(Integer.toString(task.maxAttempts));
                writer.write('\t');
                writer.write(Long.toString(task.retryBackoffMillis));
                writer.write('\t');
                writer.write(Long.toString(task.maxBytes));
                writer.write('\t');
                writer.write(Integer.toString(task.threadCount));
                writer.write('\t');
                writer.write(Long.toString(task.speedLimitBytesPerSecond));
                writer.write('\n');
            }
        } catch (IOException ignored) { return; }
        try {
            Files.move(temp.toPath(), journal.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException atomicUnsupported) {
            try {
                Files.move(temp.toPath(), journal.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException failed) {
                // Keep the previous journal intact when replacement fails.
            }
        } finally {
            try { Files.deleteIfExists(temp.toPath()); } catch (IOException ignored) {}
        }
    }

    private static String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String value) {
        try { return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8); }
        catch (IllegalArgumentException error) { return ""; }
    }

    @Override
    public void close() {
        List<Task> snapshot;
        synchronized (this) {
            if (closed) return;
            closed = true;
            for (Task task : tasks.values()) {
                if (task.state == State.RUNNING || task.state == State.QUEUED) {
                    task.stopRequested = true;
                    task.state = State.CANCELED;
                }
            }
            snapshot = new ArrayList<>(tasks.values());
            queued.clear();
            persistLocked();
        }
        interruptActive();
        scheduler.shutdownNow();
        for (Task task : snapshot) {
            cleanupTemp(task);
            finishIfTerminal(task);
        }
        if (ownsClient) {
            try { client.dispatcher().executorService().shutdown(); } catch (RuntimeException ignored) {}
            try { client.connectionPool().evictAll(); } catch (RuntimeException ignored) {}
        }
    }

    public static String humanBytes(long bytes) {
        if (bytes < 0) return "-";
        if (bytes < 1024) return bytes + " B";
        double value = bytes;
        String[] units = {"KB", "MB", "GB", "TB"};
        int index = -1;
        do { value /= 1024.0; index++; } while (value >= 1024 && index < units.length - 1);
        return String.format(Locale.US, "%.1f %s", value, units[index]);
    }
}
