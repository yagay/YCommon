package com.yagay.common.sdk.plugin.hosted;

import java.lang.reflect.Executable;
import java.util.List;
import java.util.Map;

/** Framework-neutral target SDK. Hook calls are valid only during their callback. */
public interface YHostedTargetContext {
    /** Host-local YEventBus topic; plugin publishes after committing non-secret target settings. */
    String REFRESH_TOPIC="hosted.target.refresh";
    /** Rate-limited structured target event; no actual notification, URL or file contents. */
    void event(String code);
    String targetPackage();
    String process();
    ClassLoader targetLoader();
    /** Target process Context when available; null for early or isolated targets. */
    default Object context() { return null; }
    /** Resolve a named Android system service from the target Context, or null. */
    default Object systemService(String name) {
        if (name == null || name.isEmpty() || name.length() > 64) return null;
        Object ctx = context();
        if (ctx == null) return null;
        try {
            return Class.forName("android.content.Context").getMethod("getSystemService", String.class).invoke(ctx, name);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return null;
        }
    }
    /** Materialize a signed native library from this plugin generation and return its absolute path. */
    default String nativeLibrary(String name) {
        throw new UnsupportedOperationException("target native libraries unavailable");
    }
    /** Load a signed native library from this plugin generation into the target process. */
    default void loadLibrary(String name) { System.load(nativeLibrary(name)); }
    /** Small non-secret settings from the manager; never transfer passwords or private history. */
    Map<String,String> config();
    /** Register during attach only; Common owns the physical framework registration. */
    void hook(Executable target,int priority,Hook hook);
    @FunctionalInterface interface Hook { Object intercept(Call call) throws Throwable; }
    interface Call {
        Object receiver();
        List<Object> arguments();
        Object proceed() throws Throwable;
        Object proceed(Object[] replacement) throws Throwable;
        /** Replace the receiver for the remaining chain; unsupported by non-Java targets. */
        default Object proceedWith(Object receiver) throws Throwable {
            throw new UnsupportedOperationException("receiver replacement unavailable");
        }
        /** Replace both receiver and arguments for the remaining chain. */
        default Object proceedWith(Object receiver, Object[] replacement) throws Throwable {
            throw new UnsupportedOperationException("receiver replacement unavailable");
        }
    }
}
