#!/usr/bin/env python3
"""Compose-only shared design system and catalog logic contract."""
from pathlib import Path

root = Path(__file__).resolve().parent.parent
ui = root / "common-ui/src/main/kotlin/com/yagay/common"
compose = root / "common-compose/src/main/kotlin/com/yagay/common/compose"

tokens = (ui / "YCommonUiTokens.kt").read_text(encoding="utf-8")
for name in (
    "PagePadding", "CompactPagePadding", "CardPaddingH", "CardPaddingV", "CardGap",
    "CompactCardGap", "SectionGap", "TouchTarget", "RowHeight", "CardRadius",
    "ControlRadius", "PageTitleSize", "TitleSize", "BodySize", "CaptionSize",
    "ButtonTextSize", "TabTextSize", "InputTextSize",
):
    assert f"const val {name} =" in tokens, f"YCommonUiTokens missing {name}"

appearance = (ui / "YCommonAppearance.kt").read_text(encoding="utf-8")
for symbol in ("data class YCommonAppearance", "fun from(", "darkOverride", "accentSoft", "controlOutline", "paletteId"):
    assert symbol in appearance, f"YCommonAppearance missing {symbol}"

theme = (compose / "YCommonThemeTokens.kt").read_text(encoding="utf-8")
for symbol in ("LocalYCommonAppearance", "toYCommonColorScheme", "YCommonTypography", "YCommonShapes", "YCommonUiTokens"):
    assert symbol in theme, f"YCommonThemeTokens missing {symbol}"

pages = (compose / "YCommonPages.kt").read_text(encoding="utf-8")
for symbol in ("YCommonAppTheme", "YAppearancePreferences.appearance", "LocalYCommonAppearance", "YCommonUiTokens", "YIcon"):
    assert symbol in pages, f"YCommonPages missing {symbol}"

common_ui = (compose / "YCommonUi.kt").read_text(encoding="utf-8")
assert "YCommonAppearance.from" in common_ui and "YCommonTypography" in common_ui and "YCommonShapes" in common_ui
assert "YCommonUiTokens" in common_ui

parity = (compose / "YCommonComposeParity.kt").read_text(encoding="utf-8")
assert "YCommonUiTokens" in parity and "YAppearanceSettings(" in parity and "yCommonAppearance()" in parity

for path in sorted(compose.glob("YHostedCompose*.kt")):
    source = path.read_text(encoding="utf-8")
    assert "YCommonUiTokens" in source, f"{path.name} does not use shared tokens"

# Pure catalog presentation/state helpers remain in common-ui without any View dependency.
categories = (ui / "ui/CommonCategories.kt").read_text(encoding="utf-8")
for symbol in ("fun ordered(", "fun get(", "fun validate("):
    assert symbol in categories, f"CommonCategories missing {symbol}"
assert "CommonCatalogHost" not in categories
presentation = (ui / "ui/CommonCatalogPresentation.kt").read_text(encoding="utf-8")
for symbol in ("fun checkbox(", "fun detail(", "fun icon("):
    assert symbol in presentation, f"CommonCatalogPresentation missing {symbol}"
for name in ("CatalogStateHolder.kt", "CatalogSearchEngine.kt", "CatalogSearchIndex.kt"):
    assert (ui / "ui" / name).is_file(), f"missing catalog logic {name}"

for removed in (
    "common-ui/src/main/kotlin/com/yagay/common/ui/CommonDashboardCards.kt",
    "common-ui/src/main/kotlin/com/yagay/common/ui/CommonDashboardPages.kt",
    "common-ui/src/main/kotlin/com/yagay/common/ui/CommonUiComponents.kt",
    "common-ui/src/main/kotlin/com/yagay/common/ui/UiMetrics.kt",
):
    assert not (root / removed).exists(), f"native dashboard UI still present: {removed}"

print("Compose design-system tokens and catalog logic contract passed")
