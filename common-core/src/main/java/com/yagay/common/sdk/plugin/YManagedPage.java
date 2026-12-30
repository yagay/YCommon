package com.yagay.common.sdk.plugin;

import java.util.HashSet;
import java.util.List;

/** Bounded presentation data. It cannot describe code, URLs, Intents or privileged actions. */
public record YManagedPage(String id, String title, List<Field> fields) {
    public static final int VERSION = 1;
    public static final int MAX_FIELDS = 24;
    public static final int MAX_CHOICES = 12;
    public static final String SUFFIX = ".ycommon.managed-page";
    public static final String READ = "read_page_v1";
    public static final String WRITE = "write_choice_v1";

    public record Choice(String id, String label) {
        public Choice { key(id); YManagedPage.label(label, 96); }
    }
    public record Field(String id, String label, String value, List<Choice> choices) {
        public Field {
            key(id); YManagedPage.label(label, 160);
            if (value == null || value.length() > 256 || choices == null || choices.size() > MAX_CHOICES)
                throw new IllegalArgumentException("field size");
            choices = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(choices));
            var ids = new HashSet<String>();
            for (Choice choice : choices) if (!ids.add(choice.id())) throw new IllegalArgumentException("duplicate choice");
            if (!choices.isEmpty() && !ids.contains(value)) throw new IllegalArgumentException("unknown value");
        }
    }
    public YManagedPage {
        key(id); label(title, 120);
        if (fields == null || fields.size() > MAX_FIELDS) throw new IllegalArgumentException("page size");
        fields = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(fields));
        var ids = new HashSet<String>();
        for (Field f : fields) if (!ids.add(f.id())) throw new IllegalArgumentException("duplicate field");
    }
    public boolean permits(String id, String expected, String value) {
        for (Field f : fields) if (f.id().equals(id) && f.value().equals(expected))
            for (Choice c : f.choices()) if (c.id().equals(value)) return true;
        return false;
    }
    private static void key(String s) {
        if (!validKey(s)) throw new IllegalArgumentException("key");
    }
    public static boolean validKey(String s) {
        return s != null && s.length() <= 48 && s.matches("[a-z][a-z0-9_.-]*");
    }
    private static void label(String s, int limit) {
        if (s == null || s.trim().isEmpty() || s.length() > limit) throw new IllegalArgumentException("label");
    }
}
