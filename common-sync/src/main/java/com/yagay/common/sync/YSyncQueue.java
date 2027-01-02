package com.yagay.common.sync;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Persistent outbox/sync queue with idempotency keys, exponential retry backoff, conflict state,
 * bounded journal and atomic file replacement. Processing is caller-driven on a worker thread. */
public final class YSyncQueue implements AutoCloseable {
    public enum State { PENDING, IN_FLIGHT, DONE, FAILED, CONFLICT }
    public enum OutcomeType { SUCCESS, RETRY, CONFLICT, FAILURE }

    public record Outcome(OutcomeType type, String detail) {
        public Outcome {
            if (type == null) throw new IllegalArgumentException("outcome type");
            if (detail == null) detail = "";
            if (detail.length() > 2000) detail = detail.substring(0, 2000);
        }

        public static Outcome success() { return new Outcome(OutcomeType.SUCCESS, ""); }
        public static Outcome retry(String detail) { return new Outcome(OutcomeType.RETRY, detail); }
        public static Outcome conflict(String detail) { return new Outcome(OutcomeType.CONFLICT, detail); }
        public static Outcome failure(String detail) { return new Outcome(OutcomeType.FAILURE, detail); }
    }

    @FunctionalInterface
    public interface Handler {
        Outcome execute(Operation operation) throws Exception;
    }

    public record Operation(String id, String kind, String payload, String idempotencyKey, State state,
                            int attempts, long nextAttemptAt, long createdAt, long updatedAt,
                            String error, String conflictDetail) {
        public Operation withState(State next, int nextAttempts, long nextAt, long now, String nextError, String nextConflict) {
            return new Operation(id, kind, payload, idempotencyKey, next, nextAttempts, nextAt, createdAt, now,
                nextError == null ? "" : nextError, nextConflict == null ? "" : nextConflict);
        }
    }

    public record DrainReport(int processed, int succeeded, int retried, int conflicts, int failed, int skipped) {}

    public static final int MAX_OPERATIONS = 2000;
    public static final int MAX_PAYLOAD_CHARS = 256 * 1024;
    public static final long MAX_BACKOFF_MILLIS = 60 * 60 * 1000L;
    private static final int MAX_FILE_BYTES = 8 * 1024 * 1024;

    private final File journal;
    private final long maxBackoffMillis;
    private final LongSupplier clock;
    private final Map<String, Operation> operations = new LinkedHashMap<>();
    private boolean closed;

    public YSyncQueue(File journal) throws IOException {
        this(journal, MAX_BACKOFF_MILLIS, System::currentTimeMillis);
    }

    public YSyncQueue(File journal, long maxBackoffMillis, LongSupplier clock) throws IOException {
        if (journal == null) throw new IllegalArgumentException("journal");
        if (maxBackoffMillis < 1000 || maxBackoffMillis > MAX_BACKOFF_MILLIS) throw new IllegalArgumentException("backoff");
        this.journal = journal;
        this.maxBackoffMillis = maxBackoffMillis;
        this.clock = clock == null ? System::currentTimeMillis : clock;
        load();
    }

    public synchronized String enqueue(String kind, String payload, String idempotencyKey) throws IOException {
        ensureOpen();
        if (kind == null || !kind.matches("[A-Za-z0-9_.-]{1,80}")) throw new IllegalArgumentException("kind");
        if (payload == null) throw new IllegalArgumentException("payload");
        if (payload.length() > MAX_PAYLOAD_CHARS) throw new IllegalArgumentException("payload limit");
        String key = idempotencyKey == null ? "" : idempotencyKey.trim();
        if (key.length() > 128) throw new IllegalArgumentException("idempotency key limit");
        if (!key.isEmpty()) {
            for (Operation existing : operations.values()) {
                if (key.equals(existing.idempotencyKey())) return existing.id();
            }
        }
        if (operations.size() >= MAX_OPERATIONS) throw new IOException("queue limit");
        long now = clock.getAsLong();
        Operation operation = new Operation(UUID.randomUUID().toString(), kind, payload, key, State.PENDING,
            0, now, now, now, "", "");
        operations.put(operation.id(), operation);
        try { persist(); }
        catch (IOException | RuntimeException failure) {
            operations.remove(operation.id(), operation);
            throw failure;
        }
        return operation.id();
    }

    public synchronized Operation operation(String id) { return id == null ? null : operations.get(id); }

    public synchronized List<Operation> list() {
        return Collections.unmodifiableList(new ArrayList<>(operations.values()));
    }

    public synchronized List<Operation> list(State state) {
        List<Operation> out = new ArrayList<>();
        for (Operation operation : operations.values()) if (operation.state() == state) out.add(operation);
        return Collections.unmodifiableList(out);
    }

    public synchronized int pendingCount() {
        int count = 0;
        for (Operation operation : operations.values()) if (operation.state() == State.PENDING) count++;
        return count;
    }

    public synchronized int size() { return operations.size(); }

    /** Process due PENDING operations in insertion order. Never holds the queue lock while calling handler. */
    public DrainReport drain(Handler handler, int maxOperations) throws IOException {
        if (handler == null) throw new IllegalArgumentException("handler");
        int limit = Math.max(1, Math.min(maxOperations <= 0 ? 16 : maxOperations, 128));
        int processed = 0, succeeded = 0, retried = 0, conflicts = 0, failed = 0, skipped = 0;
        while (processed < limit) {
            Operation candidate;
            synchronized (this) {
                ensureOpen();
                candidate = nextDueLocked();
                if (candidate == null) break;
                long now = clock.getAsLong();
                Operation previous = candidate;
                candidate = candidate.withState(State.IN_FLIGHT, candidate.attempts() + 1, 0, now, "", "");
                operations.put(candidate.id(), candidate);
                try { persist(); }
                catch (IOException | RuntimeException failure) {
                    operations.put(previous.id(), previous);
                    throw failure;
                }
            }
            processed++;
            Outcome outcome;
            try {
                outcome = handler.execute(candidate);
                if (outcome == null) outcome = Outcome.failure("handler returned null");
            } catch (Exception error) {
                outcome = Outcome.retry(error.getClass().getSimpleName());
            }
            synchronized (this) {
                if (closed) { skipped++; break; }
                long now = clock.getAsLong();
                Operation current = operations.get(candidate.id());
                if (current == null) { skipped++; continue; }
                Operation next;
                switch (outcome.type()) {
                    case SUCCESS -> next = current.withState(State.DONE, current.attempts(), 0, now, "", "");
                    case CONFLICT -> next = current.withState(State.CONFLICT, current.attempts(), 0, now,
                        "", outcome.detail());
                    case FAILURE -> next = current.withState(State.FAILED, current.attempts(), 0, now,
                        outcome.detail(), "");
                    case RETRY -> next = current.withState(State.PENDING, current.attempts(),
                        now + backoff(current.attempts()), now, outcome.detail(), "");
                    default -> throw new IllegalStateException("unsupported outcome");
                }
                operations.put(current.id(), next);
                try { persist(); }
                catch (IOException | RuntimeException failure) {
                    operations.put(current.id(), current);
                    throw failure;
                }
                switch (outcome.type()) {
                    case SUCCESS -> succeeded++;
                    case CONFLICT -> conflicts++;
                    case FAILURE -> failed++;
                    case RETRY -> retried++;
                }
            }
        }
        return new DrainReport(processed, succeeded, retried, conflicts, failed, skipped);
    }

    private Operation nextDueLocked() {
        long now = clock.getAsLong();
        for (Operation operation : operations.values()) {
            if (operation.state() == State.PENDING && operation.nextAttemptAt() <= now) return operation;
        }
        return null;
    }

    private long backoff(int attempts) {
        int shift = Math.max(0, Math.min(12, attempts - 1));
        long value = 1000L * (1L << shift);
        return Math.min(maxBackoffMillis, value);
    }

    public synchronized boolean retry(String id) throws IOException {
        ensureOpen();
        Operation operation = operations.get(id);
        if (operation == null || (operation.state() != State.FAILED && operation.state() != State.CONFLICT)) return false;
        long now = clock.getAsLong();
        Operation updated = operation.withState(State.PENDING, operation.attempts(), now, now, "", "");
        operations.put(id, updated);
        try { persist(); }
        catch (IOException | RuntimeException failure) {
            operations.put(id, operation);
            throw failure;
        }
        return true;
    }

    public synchronized boolean resolveConflict(String id, boolean retry) throws IOException {
        ensureOpen();
        Operation operation = operations.get(id);
        if (operation == null || operation.state() != State.CONFLICT) return false;
        long now = clock.getAsLong();
        Operation updated = retry
            ? operation.withState(State.PENDING, operation.attempts(), now, now, "", "")
            : operation.withState(State.DONE, operation.attempts(), 0, now, "", "");
        operations.put(id, updated);
        try { persist(); }
        catch (IOException | RuntimeException failure) {
            operations.put(id, operation);
            throw failure;
        }
        return true;
    }

    public synchronized boolean acknowledge(String id) throws IOException {
        ensureOpen();
        Operation operation = operations.get(id);
        if (operation == null) return false;
        long now = clock.getAsLong();
        Operation updated = operation.withState(State.DONE, operation.attempts(), 0, now, "", "");
        operations.put(id, updated);
        try { persist(); }
        catch (IOException | RuntimeException failure) {
            operations.put(id, operation);
            throw failure;
        }
        return true;
    }

    public synchronized boolean remove(String id) throws IOException {
        ensureOpen();
        Operation removed = operations.remove(id);
        if (removed == null) return false;
        try { persist(); }
        catch (IOException | RuntimeException failure) {
            operations.put(id, removed);
            throw failure;
        }
        return true;
    }

    public synchronized void clearDone() throws IOException {
        ensureOpen();
        Map<String, Operation> previous = new LinkedHashMap<>(operations);
        operations.values().removeIf(operation -> operation.state() == State.DONE);
        try { persist(); }
        catch (IOException | RuntimeException failure) {
            operations.clear();
            operations.putAll(previous);
            throw failure;
        }
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("sync queue closed");
    }

    private void load() throws IOException {
        if (!journal.isFile()) return;
        if (journal.length() > MAX_FILE_BYTES) throw new IOException("sync journal too large");
        byte[] bytes = Files.readAllBytes(journal.toPath());
        if (bytes.length == 0) return;
        try {
            JSONArray array = new JSONArray(new String(bytes, StandardCharsets.UTF_8));
            if (array.length() > MAX_OPERATIONS) throw new IOException("sync journal operation limit");
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                String id = item.getString("id");
                String kind = item.getString("kind");
                String payload = item.getString("payload");
                String key = item.optString("idempotencyKey", "");
                State state = State.valueOf(item.getString("state"));
                if (state == State.IN_FLIGHT) state = State.PENDING;
                int attempts = Math.max(0, item.optInt("attempts", 0));
                long next = item.optLong("nextAttemptAt", 0);
                long created = item.optLong("createdAt", 0);
                long updated = item.optLong("updatedAt", 0);
                String error = item.optString("error", "");
                String conflict = item.optString("conflictDetail", "");
                Operation operation = new Operation(id, kind, payload, key, state, attempts, next, created, updated, error, conflict);
                if (operations.put(id, operation) != null) throw new IOException("duplicate sync operation");
            }
        } catch (JSONException | IllegalArgumentException invalid) {
            throw new IOException("invalid sync journal", invalid);
        }
    }

    private void persist() throws IOException {
        if (closed) throw new IOException("sync queue closed");
        JSONArray array = new JSONArray();
        for (Operation operation : operations.values()) {
            try {
                JSONObject item = new JSONObject();
                item.put("id", operation.id());
                item.put("kind", operation.kind());
                item.put("payload", operation.payload());
                item.put("idempotencyKey", operation.idempotencyKey());
                item.put("state", operation.state().name());
                item.put("attempts", operation.attempts());
                item.put("nextAttemptAt", operation.nextAttemptAt());
                item.put("createdAt", operation.createdAt());
                item.put("updatedAt", operation.updatedAt());
                item.put("error", operation.error());
                item.put("conflictDetail", operation.conflictDetail());
                array.put(item);
            } catch (JSONException impossible) {
                throw new IOException("cannot encode sync journal", impossible);
            }
        }
        byte[] bytes = array.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_FILE_BYTES) throw new IOException("sync journal too large");
        File parent = journal.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("journal directory unavailable");
        File temp = new File(parent == null ? new File(".") : parent, journal.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) { out.write(bytes); out.getFD().sync(); }
        try {
            Files.move(temp.toPath(), journal.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException atomicUnsupported) {
            Files.move(temp.toPath(), journal.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp.toPath());
        }
    }

    @Override public synchronized void close() { closed = true; }
}
