package com.yagay.common.sdk.privilege;

import com.yagay.hook.CommonRootCommand;
import java.util.Objects;

/**
 * Serialized, bounded root command runner for app-owned diagnostics and explicit system operations.
 * Each call starts an independent {@code su -c} process; the caller owns command allowlists and user
 * confirmation. This class does not grant Root or persist a privileged shell.
 */
public final class YRootShell implements AutoCloseable {
    public enum Status { SUCCESS, EXIT_ERROR, TIMEOUT, INTERRUPTED, UNAVAILABLE, INVALID, CLOSED }

    public record Result(Status status, int exitCode, String output, boolean truncated) {
        public boolean ok() { return status == Status.SUCCESS; }
    }

    @FunctionalInterface
    public interface Runner {
        CommonRootCommand.Result run(String suBinary, String command, int timeoutSeconds, int limit, boolean tail);
    }

    private static final int MAX_COMMAND_CHARS = 8192;
    private static final int MAX_LIMIT_BYTES = 2 * 1024 * 1024;
    private final String suBinary;
    private final Runner runner;
    private final Object lock = new Object();
    private volatile boolean closed;

    public YRootShell() {
        this("su");
    }

    public YRootShell(String suBinary) {
        this(suBinary, CommonRootCommand::run);
    }

    /** Injectable runner for tests or a host-owned privileged backend. */
    public YRootShell(String suBinary, Runner runner) {
        if (!CommonRootCommand.isSafeSuBinary(suBinary))
            throw new IllegalArgumentException("invalid su executable");
        this.suBinary = suBinary;
        this.runner = Objects.requireNonNull(runner);
    }

    public String suBinary() { return suBinary; }
    public boolean isClosed() { return closed; }

    public Result execute(String command) {
        return execute(command, 15, 64 * 1024, false);
    }

    public Result execute(String command, int timeoutSeconds, int limit, boolean tail) {
        if (closed) return result(Status.CLOSED, -1, "", false);
        if (command == null || command.trim().isEmpty() || command.length() > MAX_COMMAND_CHARS
                || timeoutSeconds < 1 || timeoutSeconds > 60 || limit < 1 || limit > MAX_LIMIT_BYTES) {
            return result(Status.INVALID, -1, "", false);
        }
        synchronized (lock) {
            if (closed) return result(Status.CLOSED, -1, "", false);
            try {
                CommonRootCommand.Result raw = runner.run(suBinary, command, timeoutSeconds, limit, tail);
                if (raw == null) return result(Status.UNAVAILABLE, -1, "", false);
                Status status = switch (raw.status()) {
                    case SUCCESS -> Status.SUCCESS;
                    case EXIT_ERROR -> Status.EXIT_ERROR;
                    case TIMEOUT -> Status.TIMEOUT;
                    case INTERRUPTED -> Status.INTERRUPTED;
                    case UNAVAILABLE -> Status.UNAVAILABLE;
                };
                return result(status, raw.exitCode(), raw.output() == null ? "" : raw.output(), raw.truncated());
            } catch (RuntimeException | LinkageError failure) {
                return result(Status.UNAVAILABLE, -1, "", false);
            }
        }
    }

    public boolean available() {
        Result result = execute("id -u", 10, 64, false);
        return result.ok() && result.output().trim().equals("0");
    }

    private static Result result(Status status, int exitCode, String output, boolean truncated) {
        return new Result(status, exitCode, output, truncated);
    }

    @Override
    public void close() {
        closed = true;
    }
}
