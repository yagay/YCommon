import com.yagay.common.sdk.plugin.hosted.YHostedPageSpec;
import java.util.List;

public class YHostedPageSpecTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }

    public static void main(String[] args) {
        YHostedPageSpec spec = YHostedPageSpec.builder("Settings")
            .subtitle("Plugin page")
            .section("General", section -> section
                .label("Title")
                .summary("Summary")
                .value("state", "State", "Ready", "Status")
                .action("refresh", "Refresh", "Reload", true)
                .switchRow("enabled", "Enabled", true, "Master switch")
                .checkbox("notify", "Notify", false, "Show notification")
                .choice("mode", "Mode", "b", List.of(new YHostedPageSpec.Option("a", "Alpha"), new YHostedPageSpec.Option("b", "Beta")), "Behavior")
                .slider("limit", "Limit", 20, 0, 100, 5, "Interval")
                .progress("progress", 40, "Progress")
                .divider())
            .section("Empty", section -> {})
            .build();
        check(spec.title.equals("Settings") && spec.subtitle.equals("Plugin page"));
        check(spec.sections.size() == 2);
        List<YHostedPageSpec.Row> rows = spec.sections.get(0).rows;
        check(rows.size() == 10);
        check(rows.get(0).type == YHostedPageSpec.RowType.LABEL && rows.get(0).label.equals("Title"));
        check(rows.get(1).type == YHostedPageSpec.RowType.SUMMARY);
        check(rows.get(2).type == YHostedPageSpec.RowType.VALUE && rows.get(2).value.equals("Ready"));
        check(rows.get(3).type == YHostedPageSpec.RowType.ACTION && rows.get(3).enabled);
        check(rows.get(4).type == YHostedPageSpec.RowType.SWITCH && rows.get(4).checked && rows.get(4).value.equals("true"));
        check(rows.get(5).type == YHostedPageSpec.RowType.CHECKBOX && !rows.get(5).checked);
        check(rows.get(6).type == YHostedPageSpec.RowType.CHOICE && rows.get(6).options.size() == 2 && rows.get(6).value.equals("b"));
        check(rows.get(7).type == YHostedPageSpec.RowType.SLIDER && rows.get(7).min == 0 && rows.get(7).max == 100 && rows.get(7).step == 5);
        check(rows.get(8).type == YHostedPageSpec.RowType.PROGRESS && rows.get(8).value.equals("40"));
        check(rows.get(9).type == YHostedPageSpec.RowType.DIVIDER);
        check(spec.sections.get(1).rows.isEmpty());

        rejects(() -> YHostedPageSpec.builder("x".repeat(161)));
        rejects(() -> YHostedPageSpec.builder("T").section("S", s -> s.label("x".repeat(241))));
        rejects(() -> YHostedPageSpec.builder("T").section("S", s -> s.action("Bad Id", "A", "", true)));
        rejects(() -> YHostedPageSpec.builder("T").section("S", s -> s.choice("c", "C", "z", List.of(new YHostedPageSpec.Option("a", "A")))));
        rejects(() -> YHostedPageSpec.builder("T").section("S", s -> s.slider("l", "L", 5, 10, 20, 1, "")));
        rejects(() -> YHostedPageSpec.builder("T").section("S", s -> s.slider("l", "L", 10, 0, 20, 0, "")));
        rejects(() -> new YHostedPageSpec.Option("", "label"));
        rejects(() -> new YHostedPageSpec.Option("id", " "));
        rejects(() -> new YHostedPageSpec.Option("id", "x".repeat(161)));
        rejects(() -> YHostedPageSpec.builder("T").subtitle("x".repeat(YHostedPageSpec.MAX_SUBTITLE + 1)));
        rejects(() -> YHostedPageSpec.builder("T")
            .section("A", s -> s.action("dup", "A", "", true))
            .section("B", s -> s.action("dup", "B", "", true)));
        rejects(() -> YHostedPageSpec.builder("T").section("S", s -> {
            for (int i = 0; i <= YHostedPageSpec.MAX_ROWS_PER_SECTION; i++) s.action("r" + i, "A", "", true);
        }));
        rejects(() -> {
            YHostedPageSpec.Builder builder = YHostedPageSpec.builder("T");
            for (int i = 0; i <= YHostedPageSpec.MAX_SECTIONS; i++) builder.section("S" + i, s -> {});
        });
        System.out.println("Hosted page spec builder: bounded rows, options and validation");
    }

    static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Malformed page declaration accepted");
    }
}
