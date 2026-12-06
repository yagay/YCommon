package com.yagay.hook;

import java.util.HashSet;
import java.util.Set;

/** Process-owned reservation ledger. Callers own physical handles and release policy. */
public final class RegistrationGate<K> {
    public enum Result { RESERVED, ALREADY_INSTALLED, IN_FLIGHT }
    private final Set<K> pending = new HashSet<>();
    private final Set<K> installed = new HashSet<>();

    public synchronized Result begin(K key) {
        if (installed.contains(key)) return Result.ALREADY_INSTALLED;
        return pending.add(key) ? Result.RESERVED : Result.IN_FLIGHT;
    }
    public synchronized void commit(K key) {
        if (!pending.remove(key)) throw new IllegalStateException("No pending reservation");
        installed.add(key);
    }
    public synchronized void abort(K key) { pending.remove(key); }
    /** Call only after a confirmed physical release. */
    public synchronized void released(K key) { installed.remove(key); }
    public synchronized boolean installed(K key) { return installed.contains(key); }
}
