package com.yagay.hook.internal;

import java.util.*;

/** Internal immutable collections and Unicode whitespace helpers for API 29. */
public final class Api29 {
    private Api29() {}

    public static boolean blank(String value) {
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            if (!Character.isWhitespace(cp)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    public static <T> List<T> copyList(Collection<? extends T> source) {
        var result = new ArrayList<T>(source.size());
        for (T value : source) result.add(Objects.requireNonNull(value));
        return Collections.unmodifiableList(result);
    }

    @SafeVarargs public static <T> List<T> list(T... values) {
        return copyList(Arrays.asList(values));
    }

    public static <T> Set<T> copySet(Collection<? extends T> source) {
        var result = new LinkedHashSet<T>();
        for (T value : source) result.add(Objects.requireNonNull(value));
        return Collections.unmodifiableSet(result);
    }

    @SafeVarargs public static <T> Set<T> set(T... values) {
        Set<T> result = copySet(Arrays.asList(values));
        if (result.size() != values.length) throw new IllegalArgumentException("duplicate element");
        return result;
    }

    public static <K,V> Map<K,V> copyMap(Map<? extends K,? extends V> source) {
        var result = new LinkedHashMap<K,V>();
        source.forEach((key,value) -> result.put(Objects.requireNonNull(key),Objects.requireNonNull(value)));
        return Collections.unmodifiableMap(result);
    }
}
