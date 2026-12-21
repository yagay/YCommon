package com.yagay.hook;

import java.util.Objects;

/** Restore a value only when it still equals this owner's last applied value.
 * The caller owns native setters and UI-thread confinement. */
public final class ReversibleValue {
    private ReversibleValue() {}
    public static <T> T baseline(T current,T original,T applied) {
        return Objects.equals(current,applied) ? original : current;
    }
    public static <T> boolean owns(T current,T applied) {
        return Objects.equals(current,applied);
    }
}
