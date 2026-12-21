package com.yagay.common.sdk;

/** Opt-in crash logging, preserves the installed Android crash handler and its behavior. */
public final class AndroidCrashCapture implements YCommon.Module {
    @Override public String id() { return "android.crash"; }
    @Override public AutoCloseable start(YCommon runtime) {
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        if (previous == null) throw new IllegalStateException("no crash handler to delegate to");
        var active = new java.util.concurrent.atomic.AtomicReference<>(runtime);
        Thread.UncaughtExceptionHandler handler = (thread, failure) -> {
            try {
                YCommon owner = active.get();
                if (owner != null) {
                    owner.log(6, "sdk.uncaught_exception", failure);
                    owner.flushLogs(250);
                }
            } catch (RuntimeException | LinkageError ignored) {
                // Logging must never replace the app's crash handling.
            } finally { previous.uncaughtException(thread, failure); }
        };
        Thread.setDefaultUncaughtExceptionHandler(handler);
        return () -> {
            active.set(null);
            if (Thread.getDefaultUncaughtExceptionHandler() == handler)
                Thread.setDefaultUncaughtExceptionHandler(previous);
        };
    }
}
