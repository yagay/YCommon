package com.yagay.hook;

/** Consecutive recoverable module failures; open remains latched until a fresh instance. */
public final class FailureFuse {
    private final int threshold;
    private int failures;
    public FailureFuse(int threshold) {
        if (threshold < 1) throw new IllegalArgumentException("threshold");
        this.threshold = threshold;
    }
    public synchronized boolean open() { return failures >= threshold; }
    public synchronized boolean failure() {
        if (open()) return false;
        return ++failures == threshold;
    }
    public synchronized void success() { if (!open()) failures = 0; }
}
