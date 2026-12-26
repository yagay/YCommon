package com.yagay.hook;

import java.util.function.Consumer;

/** Isolate module-owned work only. Never wrap native invocation in this
 * boundary. VM errors, ThreadDeath and other non-recoverable errors propagate. */
public final class CallbackBoundary {
    private CallbackBoundary() {}
    public static boolean recoverable(Throwable error) {
        return error instanceof Exception || error instanceof LinkageError;
    }
    /** Report failures without allowing a recoverable diagnostic failure to
     * interrupt independent routes. The caller retains its retry/fuse policy. */
    public static boolean run(Runnable action, Consumer<Throwable> failed) {
        try { action.run(); return true; }
        catch (RuntimeException | LinkageError error) {
            try { failed.accept(error); }
            catch (RuntimeException | LinkageError ignored) {}
            return false;
        }
    }
    @FunctionalInterface public interface CheckedAction { void run() throws Exception; }
    public static boolean runChecked(CheckedAction action, Consumer<Throwable> failed) {
        try { action.run(); return true; }
        catch (Exception | LinkageError error) {
            try { failed.accept(error); }
            catch (RuntimeException | LinkageError ignored) {}
            return false;
        }
    }
}
