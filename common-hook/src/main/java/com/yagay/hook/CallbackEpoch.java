package com.yagay.hook;

import java.util.concurrent.atomic.AtomicLong;

/** Cancellation generation. A ticket is valid only for its originating instance. */
public final class CallbackEpoch {
    private final AtomicLong revision = new AtomicLong();
    public long current() { return revision.get(); }
    public long advance() { return revision.incrementAndGet(); }
    public boolean valid(long ticket) { return revision.get() == ticket; }
}
