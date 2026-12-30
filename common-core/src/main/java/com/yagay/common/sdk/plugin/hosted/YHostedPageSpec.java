package com.yagay.common.sdk.plugin.hosted;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Java-friendly declarative page model rendered by common-compose. No View or Compose types cross the plugin boundary. */
public final class YHostedPageSpec {
    public enum RowType { LABEL, SUMMARY, ACTION, SWITCH, VALUE, CHOICE, SLIDER, CHECKBOX, PROGRESS, DIVIDER }

    public static final int MAX_SECTIONS = 32;
    public static final int MAX_ROWS_PER_SECTION = 64;
    public static final int MAX_ROWS = 256;
    public static final int MAX_OPTIONS = 64;
    public static final int MAX_SUBTITLE = 500;

    public static final class Option {
        public final String id;
        public final String label;

        public Option(String id, String label) {
            if (id == null || id.isEmpty() || id.length() > 96 ||
                label == null || label.trim().isEmpty() || label.length() > 160)
                throw new IllegalArgumentException("option");
            this.id = id;
            this.label = label;
        }
    }

    public static final class Row {
        public final RowType type;
        public final String id;
        public final String label;
        public final String summary;
        public final String value;
        public final boolean checked;
        public final boolean enabled;
        public final List<Option> options;
        public final int min;
        public final int max;
        public final int step;

        private Row(RowType type, String id, String label, String summary, String value, boolean checked,
                    boolean enabled, List<Option> options, int min, int max, int step) {
            this.type = type;
            this.id = id == null ? "" : id;
            this.label = label == null ? "" : label;
            this.summary = summary == null ? "" : summary;
            this.value = value == null ? "" : value;
            this.checked = checked;
            this.enabled = enabled;
            this.options = Collections.unmodifiableList(new ArrayList<>(options));
            this.min = min;
            this.max = max;
            this.step = step;
        }
    }

    public static final class Section {
        public final String title;
        public final List<Row> rows;

        private Section(String title, List<Row> rows) {
            this.title = title == null ? "" : title;
            this.rows = Collections.unmodifiableList(new ArrayList<>(rows));
        }
    }

    public final String title;
    public final String subtitle;
    public final List<Section> sections;

    private YHostedPageSpec(String title, String subtitle, List<Section> sections) {
        this.title = title == null ? "" : title;
        this.subtitle = subtitle == null ? "" : subtitle;
        this.sections = Collections.unmodifiableList(new ArrayList<>(sections));
    }

    public static Builder builder(String title) { return new Builder(title); }

    public static final class Builder {
        private final String title;
        private String subtitle = "";
        private final List<Section> sections = new ArrayList<>();
        private final Set<String> rowIds = new HashSet<>();
        private int rowCount = 0;

        private Builder(String title) {
            if (title == null || title.length() > 160) throw new IllegalArgumentException("title");
            this.title = title;
        }

        public Builder subtitle(String value) {
            if (value != null && value.length() > MAX_SUBTITLE) throw new IllegalArgumentException("subtitle");
            subtitle = value == null ? "" : value;
            return this;
        }

        public Builder section(String title, Consumer<SectionBuilder> build) {
            if (sections.size() >= MAX_SECTIONS) throw new IllegalArgumentException("sections");
            SectionBuilder section = new SectionBuilder(title);
            build.accept(section);
            if (rowCount + section.rows.size() > MAX_ROWS) throw new IllegalArgumentException("rows");
            for (Row row : section.rows) {
                if (!row.id.isEmpty() && !rowIds.add(row.id)) throw new IllegalArgumentException("duplicate row id");
            }
            rowCount += section.rows.size();
            sections.add(new Section(section.title, section.rows));
            return this;
        }

        public YHostedPageSpec build() { return new YHostedPageSpec(title, subtitle, sections); }
    }

    public static final class SectionBuilder {
        private final String title;
        private final List<Row> rows = new ArrayList<>();

        private SectionBuilder(String title) {
            if (title == null || title.length() > 160) throw new IllegalArgumentException("section title");
            this.title = title;
        }

        private static String key(String id) {
            if (id == null || !id.matches("[a-z][a-z0-9_.-]{0,63}")) throw new IllegalArgumentException("row id");
            return id;
        }

        private static String text(String value, int max) {
            if (value == null || value.length() > max) throw new IllegalArgumentException("text");
            return value;
        }

        private void addRow(Row row) {
            if (rows.size() >= MAX_ROWS_PER_SECTION) throw new IllegalArgumentException("rows");
            rows.add(row);
        }

        public SectionBuilder label(String text) {
            addRow(new Row(RowType.LABEL, "", text(text, 240), "", "", false, true, Collections.emptyList(), 0, 0, 1));
            return this;
        }

        public SectionBuilder summary(String text) {
            addRow(new Row(RowType.SUMMARY, "", text(text, 500), "", "", false, true, Collections.emptyList(), 0, 0, 1));
            return this;
        }

        public SectionBuilder value(String id, String label, String value, String summary) {
            addRow(new Row(RowType.VALUE, key(id), text(label, 160), text(summary, 400), text(value, 240), false, true, Collections.emptyList(), 0, 0, 1));
            return this;
        }

        public SectionBuilder action(String id, String label, String summary, boolean enabled) {
            addRow(new Row(RowType.ACTION, key(id), text(label, 160), text(summary, 400), "", false, enabled, Collections.emptyList(), 0, 0, 1));
            return this;
        }

        public SectionBuilder action(String id, String label, String summary) {
            return action(id, label, summary, true);
        }

        public SectionBuilder switchRow(String id, String label, boolean checked, String summary) {
            addRow(new Row(RowType.SWITCH, key(id), text(label, 160), text(summary, 400), checked ? "true" : "false", checked, true, Collections.emptyList(), 0, 0, 1));
            return this;
        }

        public SectionBuilder switchRow(String id, String label, boolean checked) {
            return switchRow(id, label, checked, "");
        }

        public SectionBuilder checkbox(String id, String label, boolean checked, String summary) {
            addRow(new Row(RowType.CHECKBOX, key(id), text(label, 160), text(summary, 400), checked ? "true" : "false", checked, true, Collections.emptyList(), 0, 0, 1));
            return this;
        }

        public SectionBuilder choice(String id, String label, String value, List<Option> options, String summary) {
            if (options == null || options.isEmpty() || options.size() > MAX_OPTIONS) throw new IllegalArgumentException("options");
            boolean found = false;
            for (Option option : options) {
                if (option == null) throw new IllegalArgumentException("options");
                if (option.id.equals(value)) found = true;
            }
            if (!found) throw new IllegalArgumentException("choice value");
            addRow(new Row(RowType.CHOICE, key(id), text(label, 160), text(summary, 400), value, false, true, options, 0, 0, 1));
            return this;
        }

        public SectionBuilder choice(String id, String label, String value, List<Option> options) {
            return choice(id, label, value, options, "");
        }

        public SectionBuilder slider(String id, String label, int value, int min, int max, int step, String summary) {
            if (max <= min || step < 1 || value < min || value > max) throw new IllegalArgumentException("slider");
            addRow(new Row(RowType.SLIDER, key(id), text(label, 160), text(summary, 400), Integer.toString(value), false, true, Collections.emptyList(), min, max, step));
            return this;
        }

        public SectionBuilder progress(String label, int value, String summary) {
            addRow(new Row(RowType.PROGRESS, "", text(label, 160), text(summary, 400), Integer.toString(value), false, true, Collections.emptyList(), 0, 100, 1));
            return this;
        }

        public SectionBuilder divider() {
            addRow(new Row(RowType.DIVIDER, "", "", "", "", false, true, Collections.emptyList(), 0, 0, 1));
            return this;
        }
    }
}
