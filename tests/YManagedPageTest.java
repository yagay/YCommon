import com.yagay.common.sdk.plugin.YManagedPage;
import java.util.List;

public class YManagedPageTest {
    public static void main(String[] args) {
        var off = new YManagedPage.Choice("off", "Off");
        var on = new YManagedPage.Choice("on", "On");
        var row = new YManagedPage.Field("wifi", "Wi-Fi only", "off", List.of(off, on));
        var status = new YManagedPage.Field("state", "State", "Available", List.of());
        var page = new YManagedPage("settings", "Settings", List.of(row, status));
        check(page.permits("wifi", "off", "on"));
        check(!page.permits("wifi", "on", "off"));
        check(!page.permits("wifi", "off", "arbitrary"));
        check(!page.permits("state", "Available", "on"));
        rejects(() -> new YManagedPage("settings", "Settings", List.of(row, row)));
        rejects(() -> new YManagedPage.Field("wifi", "Wi-Fi", "old", List.of(off, on)));
        rejects(() -> new YManagedPage.Field("wifi", "Wi-Fi", "off", List.of(off, off)));
        rejects(() -> new YManagedPage.Field("wifi", "x".repeat(161), "", List.of()));
    }
    static void check(boolean value) { if (!value) throw new AssertionError(); }
    static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Malformed declaration accepted");
    }
}
