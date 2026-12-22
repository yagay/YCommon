package com.yagay.common.sdk.plugin;

import java.lang.reflect.Executable;
import java.util.Objects;

/** Optional bridge for framework-specific physical hook installers. Logical listeners should use shared dispatch.
 * Unknown installation failures deliberately retain the process lease until process exit. */
public final class YPhysicalHookRegistrar implements AutoCloseable {
    @FunctionalInterface public interface Installer { AutoCloseable install() throws Exception; }
    /** Use only if the adapter guarantees no physical hook was installed or all changes were rolled back. */
    public static final class NotInstalledException extends Exception {
        public NotInstalledException(String message, Throwable cause) { super(message, cause); }
    }
    private final YProcessHookLease lease;
    private final AutoCloseable unhook;
    private boolean closed;
    private YPhysicalHookRegistrar(YProcessHookLease lease, AutoCloseable unhook) {
        this.lease = lease; this.unhook = unhook;
    }
    public static YPhysicalHookRegistrar install(Executable target, String owner, Installer installer) throws Exception {
        Objects.requireNonNull(installer);
        YProcessHookLease lease = YProcessHookLease.acquire(target, owner);
        try { return new YPhysicalHookRegistrar(lease, Objects.requireNonNull(installer.install(), "unhook")); }
        catch (NotInstalledException safe) { lease.close(); throw safe; }
    }
    @Override public synchronized void close() throws Exception {
        if (closed) return;
        unhook.close(); // release only after confirmed teardown; failed unhooks can be retried
        lease.close();
        closed = true;
    }
}
