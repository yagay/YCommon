package com.yagay.common.sdk;

/** Opt-in crash logging, preserves the installed Android crash handler and its behavior. */
public final class AndroidCrashCapture implements YCommon.Module {
    @Override public String id() { return "android.crash"; }
    @Override public AutoCloseable start(YCommon runtime) {
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        if (previous == null) throw new IllegalStateException("no crash handler to delegate to");
        Thread.UncaughtExceptionHandler handler = (thread, failure) -> {
            try {
                runtime.log(6, "sdk.uncaught_exception", failure);
                runtime.flushLogs(250);
            } catch (RuntimeException | LinkageError ignored) {
                // Logging must never replace the app's crash handling.
            } finally { previous.uncaughtException(thread, failure); }
        };
        Thread.setDefaultUncaughtExceptionHandler(handler);
        return () -> {
            if (Thread.getDefaultUncaughtExceptionHandler() == handler)
                Thread.setDefaultUncaughtExceptionHandler(previous);
        };
    }
}
