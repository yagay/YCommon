#!/usr/bin/env python3
"""Static common window ownership contract; not an Android screenshot test."""
from pathlib import Path

root = Path(__file__).resolve().parent.parent
compose = root / "common-compose/src/main/kotlin/com/yagay/common/compose"
pages = (compose / "YCommonPages.kt").read_text(encoding="utf-8")
assert "WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS" in pages
assert "WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS" in pages
assert "setSystemBarsAppearance(if (dark) 0 else mask, mask)" in pages
assert "SYSTEM_UI_FLAG_LIGHT_STATUS_BAR" in pages
assert "SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR" in pages
assert "fun YCommonSystemBarsEffect(" in pages
assert "WindowInsets.safeDrawing" in pages
assert "YCommonAppTheme" in pages

ui = root / "common-ui/src/main/kotlin/com/yagay/common/ui"
for removed in ("CommonSystemBars.kt", "CommonCatalogHost.kt", "SharedNavigation.kt"):
    assert not (ui / removed).exists(), f"native system-bar owner still present: {removed}"

core = root / "common-core/src/android/java/com/yagay/common/sdk/window"
assert "YWindowInsets.bind(content)" in (core / "YSafeActivity.java").read_text()
assert "WindowInsets.Type.displayCutout()" in (core / "YWindowInsets.java").read_text()
assert "WindowInsets.Type.ime()" in (core / "YWindowInsets.java").read_text()
assert "binding.original" in (core / "YWindowInsets.java").read_text()
for template in ("managed-app", "android-app"):
    p = root / "templates" / template / "app/src/main/java/com/yagay/template/MainActivity.java"
    assert "extends YSafeActivity" in p.read_text(), template
print("Compose system bar ownership and default safe Activity template contract passed")
assert "import com.yagay.common.core.R;" not in (core / "YWindowInsets.java").read_text()
