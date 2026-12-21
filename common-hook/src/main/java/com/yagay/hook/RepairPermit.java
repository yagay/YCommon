package com.yagay.hook;

/** One repair attempt for an installed logical registration. Caller owns handle release. */
public final class RepairPermit {
    private boolean attempted;
    private boolean queued;
    public synchronized boolean reserve() {
        if (attempted || queued) return false;
        attempted = true;
        queued = true;
        return true;
    }
    public synchronized boolean claim() {
        if (!queued) return false;
        queued = false;
        return true;
    }
    public synchronized void cancel() { queued = false; }
    public synchronized boolean attempted() { return attempted; }
    public synchronized boolean queued() { return queued; }
}
