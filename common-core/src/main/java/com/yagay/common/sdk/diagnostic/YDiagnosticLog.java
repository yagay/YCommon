package com.yagay.common.sdk.diagnostic;

import com.yagay.hook.CommonDiagnosticText;
import com.yagay.hook.CommonProcessLog;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * App-level structured rolling log that does not require the hook module. Events and sections are
 * code-defined identifiers only; raw user content, URLs and secrets are redacted before export.
 */
public final class YDiagnosticLog implements AutoCloseable {
    public enum Level { DEBUG, INFO, WARN, ERROR }
    public enum Category { APP, LIFECYCLE, CRASH, HOOK, DEX, PRIVILEGE, NETWORK, TASK, SETTINGS, CUSTOM }
    public enum Outcome { START, SUCCESS, FAILURE, CANCELLED, PROGRESS, OBSERVED }

    private static final int MAX_SECTIONS = 16;
    private static final int MAX_SECTION_CHARS = 128 * 1024;
    private static final int MAX_SNAPSHOT_FILES = 32;
    private static final int MAX_TAIL_CHARS = 128 * 1024;

    private final File directory;
    private final String project;
    private final String process;
    private final int pid;
    private final CommonProcessLog writer;
    private final long retentionMillis;
    private final Map<String, Supplier<String>> sections = new LinkedHashMap<>();
    private final ThreadLocal<Boolean> crashing = new ThreadLocal<>();
    private volatile boolean debug;
    private volatile boolean network;
    private volatile boolean closed;
    private Thread.UncaughtExceptionHandler crashHandler;
    private Thread.UncaughtExceptionHandler previousHandler;

    public YDiagnosticLog(File privateRoot, String project, String process, int pid) {
        this(privateRoot, project, process, pid, 8, 86_400_000L, 2 * 1024 * 1024L);
    }

    public YDiagnosticLog(File privateRoot, String project, String process, int pid,
            int parts, long retentionMillis, long partBytes) {
        Objects.requireNonNull(privateRoot);
        this.project = id(project);
        this.process = id(process);
        if (pid < 0) throw new IllegalArgumentException("invalid pid");
        if (parts < 2 || parts > 32) throw new IllegalArgumentException("invalid log parts");
        if (retentionMillis < 60_000L || retentionMillis > 7L * 86_400_000L)
            throw new IllegalArgumentException("invalid retention");
        this.pid = pid;
        this.retentionMillis = retentionMillis;
        this.directory = new File(privateRoot, "ycommon-log-v1");
        this.writer = new CommonProcessLog(directory, process, pid, parts, retentionMillis, partBytes);
        event(Level.INFO, Category.APP, "process.start", Outcome.START, 0, 0, null);
    }

    private static String id(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_.:-]{1,100}"))
            throw new IllegalArgumentException("code-defined identifier required");
        return value;
    }

    public void configure(boolean debug, boolean network) {
        this.debug = debug;
        this.network = network;
        event(Level.INFO, Category.SETTINGS, "logging.config", Outcome.OBSERVED,
                (debug ? 1 : 0) | (network ? 2 : 0), 0, null);
    }

    public boolean isDebugEnabled() { return debug; }
    public boolean isNetworkEnabled() { return network; }
    public File directory() { return directory; }

    public void event(Level level, Category category, String event, Outcome outcome,
            long value, long durationMs, Throwable error) {
        Objects.requireNonNull(level);
        Objects.requireNonNull(category);
        Objects.requireNonNull(outcome);
        String safeEvent = id(event);
        if (closed || (level == Level.DEBUG && !debug) || (category == Category.NETWORK && !network)) return;
        writer.record(level.ordinal(),
                "level=" + level + " category=" + category + " project=" + project + " process=" + process
                        + " pid=" + pid + " event=" + safeEvent + " outcome=" + outcome
                        + " value=" + value + " duration_ms=" + Math.max(0, durationMs), error);
    }

    public <T> T measure(Category category, String operation, Callable<T> work) throws Exception {
        Objects.requireNonNull(category);
        String safeOperation = id(operation);
        Objects.requireNonNull(work);
        long start = System.nanoTime();
        Outcome outcome = Outcome.FAILURE;
        event(Level.INFO, category, safeOperation, Outcome.START, 0, 0, null);
        try {
            T value = work.call();
            outcome = Outcome.SUCCESS;
            return value;
        } catch (InterruptedException interrupted) {
            outcome = Outcome.CANCELLED;
            Thread.currentThread().interrupt();
            throw interrupted;
        } finally {
            event(outcome == Outcome.FAILURE ? Level.WARN : Level.INFO, category, safeOperation,
                    outcome, 0, Math.max(0, (System.nanoTime() - start) / 1_000_000L), null);
        }
    }

    public void lifecycle(String event) {
        event(Level.INFO, Category.LIFECYCLE, event, Outcome.OBSERVED, 0, 0, null);
    }

    public void setting(String key) {
        event(Level.INFO, Category.SETTINGS, key, Outcome.OBSERVED, 0, 0, null);
    }

    public void privilege(String operation, boolean success, long durationMs) {
        event(success ? Level.INFO : Level.WARN, Category.PRIVILEGE, operation,
                success ? Outcome.SUCCESS : Outcome.FAILURE, 0, durationMs, null);
    }

    public void task(String operation, Outcome outcome, long progress, long durationMs, Throwable error) {
        event(error == null && outcome != Outcome.FAILURE ? Level.INFO : Level.ERROR, Category.TASK,
                operation, outcome, progress, durationMs, error);
    }

    public void network(String operation, int status, long durationMs) {
        event(status >= 200 && status < 400 ? Level.INFO : Level.WARN, Category.NETWORK,
                operation, status >= 200 && status < 400 ? Outcome.SUCCESS : Outcome.FAILURE,
                status, durationMs, null);
    }

    /** Register content-free runtime metadata; values are redacted and bounded on export. */
    public synchronized void registerSection(String name, Supplier<String> source) {
        id(name);
        if (closed || name.length() > 96 || name.contains(":") || name.equals(".") || name.equals("..")
                || (!sections.containsKey(name) && sections.size() >= MAX_SECTIONS))
            throw new IllegalArgumentException("invalid section");
        sections.put(name, Objects.requireNonNull(source));
    }

    public synchronized boolean unregisterSection(String name) {
        return sections.remove(name) != null;
    }

    public synchronized AutoCloseable ownSection(String name, Supplier<String> source) {
        registerSection(name, source);
        return () -> {
            synchronized (this) {
                sections.remove(name, source);
            }
        };
    }

    /** Optional process-local crash handler chaining; never replaces another owner's handler. */
    public synchronized void installCrashCapture() {
        if (closed || crashHandler != null) return;
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        if (previousHandler == null) return;
        crashHandler = (thread, error) -> {
            try {
                if (!closed && !Boolean.TRUE.equals(crashing.get())) {
                    crashing.set(true);
                    writeCrash(error);
                }
            } catch (Exception | LinkageError ignored) {
            } finally {
                crashing.remove();
                previousHandler.uncaughtException(thread, error);
            }
        };
        Thread.setDefaultUncaughtExceptionHandler(crashHandler);
    }

    private void writeCrash(Throwable error) {
        if (!directory.isDirectory() && !directory.mkdirs()) return;
        StringBuilder out = new StringBuilder(Instant.now()
                + " [3] level=ERROR category=CRASH project=" + project + " process=" + process
                + " pid=" + pid + " event=uncaught outcome=FAILURE\n");
        for (int depth = 0; error != null && depth < 4; depth++, error = error.getCause()) {
            out.append(error.getClass().getName()).append('\n');
            int frames = 0;
            for (StackTraceElement frame : error.getStackTrace()) {
                if (frames++ >= 64) break;
                out.append(" at ").append(frame.getClassName()).append('.').append(frame.getMethodName())
                        .append(':').append(frame.getLineNumber()).append('\n');
            }
        }
        String safe = CommonDiagnosticText.redact(out.substring(0, Math.min(out.length(), 16384)));
        File target = new File(directory, "crash_" + pid + "_" + UUID.randomUUID() + ".log");
        File temp = null;
        try {
            temp = File.createTempFile("crash_", ".tmp", directory);
            try (FileOutputStream stream = new FileOutputStream(temp)) {
                stream.write(safe.getBytes(StandardCharsets.UTF_8));
                stream.getFD().sync();
            }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | RuntimeException ignored) {
            if (temp != null) temp.delete();
        }
    }

    /** Bounded snapshot for a worker thread; never blocks the UI or exports unbounded history. */
    public Map<String, String> snapshot() {
        boolean flushed = writer.flush(1500);
        Map<String, String> result = new LinkedHashMap<>();
        Map<String, Supplier<String>> providers;
        synchronized (this) {
            providers = new LinkedHashMap<>(sections);
        }
        File[] files = directory.listFiles();
        List<File> eligible = new ArrayList<>();
        if (files != null) {
            long now = System.currentTimeMillis();
            for (File file : files) {
                if (!file.isFile() || Files.isSymbolicLink(file.toPath())
                        || !file.getName().matches("[A-Za-z0-9._-]{1,100}\\.log")
                        || now - file.lastModified() > retentionMillis) continue;
                eligible.add(file);
            }
            eligible.sort(Comparator.comparingLong(File::lastModified).reversed()
                    .thenComparing(File::getName));
        }
        int included = 0;
        int omitted = 0;
        int unreadable = 0;
        int limited = 0;
        List<String> timeline = new ArrayList<>();
        for (File file : eligible) {
            if (included >= MAX_SNAPSHOT_FILES) {
                omitted++;
                continue;
            }
            try {
                boolean truncated = file.length() > MAX_TAIL_CHARS;
                String content = CommonDiagnosticText.redact(
                        CommonDiagnosticText.fileTail(file, MAX_TAIL_CHARS));
                result.put("logs/" + file.getName(), content);
                included++;
                if (truncated) limited++;
                for (String line : content.split("\\R")) {
                    if (line.matches("^\\d{4}-\\d{2}-\\d{2}T.*\\[[0-9]+\\].*level=.*")) timeline.add(line);
                }
            } catch (IOException | RuntimeException ignored) {
                unreadable++;
            }
        }
        int omittedLines = Math.max(0, timeline.size() - 4000);
        String merged = String.join("\n", timeline.subList(omittedLines, timeline.size()));
        int trimmed = Math.max(0, merged.length() - 256 * 1024);
        if (trimmed > 0 && Character.isLowSurrogate(merged.charAt(trimmed))) trimmed++;
        result.put("timeline.txt", merged.substring(trimmed));
        int reportErrors = 0;
        int reportsTruncated = 0;
        for (Map.Entry<String, Supplier<String>> entry : providers.entrySet()) {
            try {
                String raw = Objects.requireNonNull(entry.getValue().get());
                int take = Math.min(raw.length(), MAX_SECTION_CHARS);
                if (raw.length() > take) {
                    reportsTruncated++;
                    if (Character.isHighSurrogate(raw.charAt(take - 1))) take--;
                }
                result.put("reports/" + entry.getKey() + ".txt",
                        CommonDiagnosticText.redact(raw.substring(0, take)));
            } catch (Exception | LinkageError error) {
                reportErrors++;
                result.put("reports/" + entry.getKey() + ".txt",
                        "Unavailable: " + error.getClass().getSimpleName());
            }
        }
        String manifest = "YDiagnosticLog v1"
                + "\nproject=" + project
                + "\nprocess=" + process
                + "\npid=" + pid
                + "\ncreated=" + Instant.now()
                + "\nlocal_flush=" + flushed
                + "\nwriter_state=" + writer.state()
                + "\nwriter_failure=" + writer.failureType()
                + "\nqueue_rejected=" + writer.queueRejectedCount()
                + "\nwrite_unconfirmed=" + writer.writeUnconfirmedCount()
                + "\nlog_files_eligible=" + eligible.size()
                + "\nlog_files_included=" + included
                + "\nlog_files_omitted_limit=" + omitted
                + "\nlog_files_unreadable=" + unreadable
                + "\nlog_files_tail_limited=" + limited
                + "\ntimeline_lines_omitted_limit=" + omittedLines
                + "\ntimeline_chars_trimmed=" + trimmed
                + "\nreport_errors=" + reportErrors
                + "\nreports_truncated=" + reportsTruncated
                + "\nnetwork_enabled=" + network
                + "\ndebug_enabled=" + debug
                + "\nLogs are bounded tails; other processes may still have pending writes.\n";
        Map<String, String> ordered = new LinkedHashMap<>();
        ordered.put("manifest.txt", manifest);
        ordered.putAll(result);
        return Collections.unmodifiableMap(ordered);
    }

    /** Full retained history export, bounded by explicit input/output budgets. Worker only. */
    public void exportZip(OutputStream output, long maxBytes) throws IOException {
        Objects.requireNonNull(output);
        if (maxBytes < 1024 || maxBytes > 64L * 1024 * 1024)
            throw new IllegalArgumentException("export budget");
        Map<String, String> quick = snapshot();
        long remaining = maxBytes;
        int copied = 0;
        int omitted = 0;
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            for (Map.Entry<String, String> entry : quick.entrySet()) {
                if (entry.getKey().startsWith("logs/")) continue;
                byte[] data = entry.getValue().getBytes(StandardCharsets.UTF_8);
                if (data.length > remaining) {
                    omitted++;
                    continue;
                }
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(data);
                zip.closeEntry();
                remaining -= data.length;
            }
            File[] files = directory.listFiles();
            if (files != null) {
                Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed()
                        .thenComparing(File::getName));
                for (File file : files) {
                    if (!file.isFile() || Files.isSymbolicLink(file.toPath())
                            || !file.getName().matches("[A-Za-z0-9._-]{1,100}\\.log")
                            || System.currentTimeMillis() - file.lastModified() > retentionMillis) continue;
                    if (file.length() > remaining || remaining < 1024 || copied >= 512) {
                        omitted++;
                        continue;
                    }
                    zip.putNextEntry(new ZipEntry("full/" + file.getName()));
                    copied++;
                    try (InputStreamReader reader = new InputStreamReader(
                            new FileInputStream(file), StandardCharsets.UTF_8)) {
                        StringBuilder line = new StringBuilder();
                        boolean oversized = false;
                        long budget = remaining;
                        for (int c; budget-- > 0 && (c = reader.read()) != -1; ) {
                            if (c == '\n') {
                                byte[] data = (oversized ? "[oversized line omitted]\n"
                                        : CommonDiagnosticText.redact(line.toString()) + "\n")
                                        .getBytes(StandardCharsets.UTF_8);
                                if (data.length > remaining) {
                                    omitted++;
                                    break;
                                }
                                zip.write(data);
                                remaining -= data.length;
                                line.setLength(0);
                                oversized = false;
                            } else if (line.length() < 16384) {
                                line.append((char) c);
                            } else {
                                oversized = true;
                            }
                        }
                        if (line.length() > 0 || oversized) omitted++;
                    }
                    zip.closeEntry();
                }
            }
            zip.putNextEntry(new ZipEntry("coverage.txt"));
            zip.write(("files_included=" + copied + "\nomissions=" + omitted
                    + "\nremaining_budget=" + remaining + "\n").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    public boolean clearHistory() {
        if (!writer.flush(1500)) return false;
        boolean ok = true;
        File[] files = directory.listFiles();
        if (files == null) return !directory.exists();
        for (File file : files) {
            if (file.isFile() && !Files.isSymbolicLink(file.toPath())
                    && file.getName().matches("[A-Za-z0-9._-]{1,100}\\.log")) {
                ok = file.delete() && ok;
            }
        }
        return ok;
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        event(Level.INFO, Category.APP, "process.stop", Outcome.OBSERVED, 0, 0, null);
        closed = true;
        if (crashHandler != null && Thread.getDefaultUncaughtExceptionHandler() == crashHandler) {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler);
        }
        sections.clear();
        writer.close();
    }

    public boolean awaitClosed(long timeoutMillis) {
        return writer.awaitClosed(timeoutMillis);
    }
}
