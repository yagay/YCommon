package com.yagay.common.services.hosted;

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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Download queue with Range resume, pause/cancel interruption, progress callbacks and optional TSV journal. */
public final class YHostedTransferQueue implements AutoCloseable {
    public enum State { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELED }

    public interface FinishListener { void onFinished(Task task, boolean success); }

    public static final class Task {
        private final String id;
        private final String url;
        private final String title;
        private final File destination;
        private final java.util.function.Consumer<File> onComplete;
        private final FinishListener onFinished;
        private volatile State state = State.QUEUED;
        private volatile long bytes;
        private volatile long totalBytes = -1;
        private volatile String error = "";
        private volatile int attempts;
        private volatile boolean stopRequested;
        private boolean finishNotified;
        private long persistedBytes;

        private Task(String id, String url, String title, File destination,
                     java.util.function.Consumer<File> onComplete, FinishListener onFinished) {
            this.id = id;
            this.url = url;
            this.title = title;
            this.destination = destination;
            this.onComplete = onComplete;
            this.onFinished = onFinished;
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
        public int progressPercent() {
            long total = totalBytes;
            if (total <= 0) return -1;
            return (int) Math.max(0, Math.min(100, bytes * 100 / total));
        }
    }

    public interface Listener { void onChanged(Task task); }

    private final OkHttpClient client;
    private final ExecutorService executor;
    private final Map<String, Task> tasks = new LinkedHashMap<>();
    private final ArrayDeque<Task> queued = new ArrayDeque<>();
    private final java.util.function.BooleanSupplier gate;
    private final File journal;
    private volatile Listener listener;
    private volatile okhttp3.Call activeCall;
    private volatile ResponseBody activeBody;
    private boolean scheduled;
    private boolean closed;

    YHostedTransferQueue() {
        this(new OkHttpClient.Builder().followSslRedirects(true).build(), () -> true, null);
    }

    YHostedTransferQueue(OkHttpClient client) {
        this(client, () -> true, null);
    }

    YHostedTransferQueue(OkHttpClient client, java.util.function.BooleanSupplier gate, File journal) {
        this.client = client;
        this.gate = gate == null ? () -> true : gate;
        this.journal = journal;
        AtomicInteger counter = new AtomicInteger();
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "ycommon-transfer-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        this.executor = Executors.newSingleThreadExecutor(factory);
        loadJournal();
        synchronized (this) {
            if (!queued.isEmpty()) scheduleLocked();
        }
    }

    private void ensureAllowed() {
        if (!gate.getAsBoolean()) throw new SecurityException("Plugin Internet access denied");
    }

    public void setListener(Listener listener) { this.listener = listener; }

    public String enqueue(String url, File destination, String title) {
        return enqueue(url, destination, title, null, null);
    }

    public String enqueue(String url, File destination, String title, java.util.function.Consumer<File> onComplete) {
        return enqueue(url, destination, title, onComplete, null);
    }

    public String enqueue(String url, File destination, String title, java.util.function.Consumer<File> onComplete,
                          FinishListener onFinished) {
        ensureAllowed();
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://")))
            throw new IllegalArgumentException("HTTP URL required");
        if (destination == null) throw new IllegalArgumentException("destination");
        Task task = new Task(UUID.randomUUID().toString(), url, title == null ? "" : title, destination, onComplete, onFinished);
        synchronized (this) {
            if (closed) throw new IllegalStateException("queue closed");
            if (tasks.size() >= 128) throw new IllegalStateException("queue limit");
            tasks.put(task.id(), task);
            queued.addLast(task);
            persistLocked();
            notifyTask(task);
            scheduleLocked();
        }
        return task.id();
    }

    public synchronized List<Task> tasks() {
        return Collections.unmodifiableList(new ArrayList<>(tasks.values()));
    }

    public synchronized Task task(String id) { return tasks.get(id); }

    public synchronized boolean pause(String id) {
        Task task = tasks.get(id);
        if (task == null || (task.state != State.QUEUED && task.state != State.RUNNING)) return false;
        queued.remove(task);
        task.stopRequested = true;
        task.state = State.PAUSED;
        interruptActive();
        persistLocked();
        notifyTask(task);
        return true;
    }

    public synchronized boolean resume(String id) {
        ensureAllowed();
        Task task = tasks.get(id);
        if (task == null || task.state != State.PAUSED) return false;
        task.state = State.QUEUED;
        task.stopRequested = false;
        task.finishNotified = false;
        queued.addLast(task);
        persistLocked();
        notifyTask(task);
        scheduleLocked();
        return true;
    }

    public synchronized boolean cancel(String id) {
        Task task = tasks.get(id);
        if (task == null) return false;
        if (task.state == State.COMPLETED || task.state == State.CANCELED) return false;
        queued.remove(task);
        task.stopRequested = true;
        task.state = State.CANCELED;
        interruptActive();
        persistLocked();
        notifyTask(task);
        finishIfTerminal(task);
        return true;
    }

    public synchronized boolean retry(String id) {
        ensureAllowed();
        Task task = tasks.get(id);
        if (task == null || (task.state != State.FAILED && task.state != State.CANCELED)) return false;
        task.error = "";
        task.stopRequested = false;
        task.finishNotified = false;
        task.state = State.QUEUED;
        queued.addLast(task);
        persistLocked();
        notifyTask(task);
        scheduleLocked();
        return true;
    }

    public synchronized boolean remove(String id) {
        Task task = tasks.get(id);
        if (task == null) return false;
        queued.remove(task);
        task.stopRequested = true;
        if (task.state != State.COMPLETED) task.state = State.CANCELED;
        interruptActive();
        tasks.remove(id);
        persistLocked();
        notifyTask(task);
        finishIfTerminal(task);
        return true;
    }

    public synchronized void clearFinished() {
        tasks.entrySet().removeIf(entry -> {
            State state = entry.getValue().state;
            return state == State.COMPLETED || state == State.CANCELED || state == State.FAILED;
        });
        persistLocked();
    }

    private void interruptActive() {
        okhttp3.Call call = activeCall;
        if (call != null) try { call.cancel(); } catch (RuntimeException ignored) {}
        ResponseBody body = activeBody;
        if (body != null) try { body.close(); } catch (RuntimeException ignored) {}
    }

    private void scheduleLocked() {
        if (scheduled || closed) return;
        scheduled = true;
        executor.execute(this::drain);
    }

    private void drain() {
        Task next;
        synchronized (this) {
            scheduled = false;
            next = queued.pollFirst();
            while (next != null && next.state != State.QUEUED) next = queued.pollFirst();
            if (next == null || closed) return;
            next.stopRequested = false;
            next.finishNotified = false;
            next.state = State.RUNNING;
            next.attempts++;
            persistLocked();
            notifyTask(next);
        }
        try { run(next); }
        finally {
            synchronized (this) { scheduleLocked(); }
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
        Request.Builder builder = new Request.Builder().url(task.url).get();
        if (existing > 0) builder.header("Range", "bytes=" + existing + "-");
        okhttp3.Call call = client.newCall(builder.build());
        activeCall = call;
        try (Response response = call.execute()) {
            activeBody = response.body();
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            boolean partial = response.code() == 206;
            if (existing > 0 && !partial) existing = 0;
            task.bytes = existing;
            task.persistedBytes = existing;
            long length = response.body() == null ? -1 : response.body().contentLength();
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
            task.totalBytes = total;
            notifyTask(task);
            try (InputStream in = bodyStream(response); OutputStream out = new FileOutputStream(destination, existing > 0)) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (task.stopRequested || !gate.getAsBoolean()) {
                        out.flush();
                        return;
                    }
                    out.write(buffer, 0, n);
                    task.bytes += n;
                    if (task.bytes - task.persistedBytes >= 1024 * 1024) {
                        synchronized (this) {
                            task.persistedBytes = task.bytes;
                            persistLocked();
                        }
                    }
                    notifyTask(task);
                }
            }
            task.totalBytes = Math.max(task.totalBytes, task.bytes);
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
                try { task.onComplete.accept(destination); } catch (RuntimeException ignored) {}
            }
        } catch (IOException error) {
            synchronized (this) {
                if (task.state == State.RUNNING && !task.stopRequested) {
                    task.state = State.FAILED;
                    task.error = error.getMessage() == null ? "download failed" : error.getMessage();
                    persistLocked();
                }
            }
            notifyTask(task);
        } catch (RuntimeException error) {
            fail(task, error.getMessage() == null ? "download failed" : error.getMessage());
        } finally {
            activeCall = null;
            activeBody = null;
            finishIfTerminal(task);
        }
    }

    private static InputStream bodyStream(Response response) throws IOException {
        ResponseBody body = response.body();
        if (body == null) throw new IOException("empty response");
        return body.byteStream();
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
                    Task task = new Task(id, url, title, destination, null, null);
                    task.bytes = Math.max(0, Long.parseLong(parts[5]));
                    task.totalBytes = Long.parseLong(parts[6]);
                    task.attempts = Math.max(0, Integer.parseInt(parts[7]));
                    task.error = decode(parts[8]);
                    if (state == State.RUNNING) state = State.QUEUED;
                    task.state = state;
                    if (state == State.QUEUED) queued.addLast(task);
                    if (tasks.size() < 128) tasks.put(id, task);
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
                writer.write('\n');
            }
        } catch (IOException ignored) { return; }
        if (journal.exists() && !journal.delete()) return;
        if (!temp.renameTo(journal)) temp.delete();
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
        executor.shutdownNow();
        for (Task task : snapshot) finishIfTerminal(task);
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
