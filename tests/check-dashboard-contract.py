#!/usr/bin/env python3
"""Compose-only shared design system and catalog logic contract."""
from pathlib import Path
import re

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
for symbol in ("LocalYCommonAppearance", "toYCommonColorScheme", "YCommonTypography", "YCommonShapes", "YCommonUiTokens", "YCommonMetrics", "LocalYCommonMetrics", "fun YCommonAppearance.metrics(", "scaledTypography", "toYCommonShapes"):
    assert symbol in theme, f"YCommonThemeTokens missing {symbol}"

pages = (compose / "YCommonPages.kt").read_text(encoding="utf-8")
for symbol in ("YCommonAppTheme", "YAppearancePreferences.appearance", "yCommonIconSize", "YIcon"):
    assert symbol in pages, f"YCommonPages missing {symbol}"
assert "YCommonUiTokens." not in pages, "YCommonPages must use runtime metrics"

common_ui = (compose / "YCommonUi.kt").read_text(encoding="utf-8")
assert "YCommonAppearance.from" in common_ui and ("YCommonTypography" in common_ui or "scaledTypography" in common_ui) and ("YCommonShapes" in common_ui or "toYCommonShapes" in common_ui)
assert "yCommonMetrics" in common_ui and "YCommonUiTokens." not in common_ui
assert "YCommonTheme(" in common_ui and "LocalYCommonMetrics" in common_ui and "LocalYCommonAppearance" in common_ui

parity = (compose / "YCommonComposeParity.kt").read_text(encoding="utf-8")
assert "YAppearanceSettings(" in parity and "yCommonAppearance()" in parity
assert "YCommonUiTokens." not in parity and "yCommonCardGap()" in parity, "parity must use runtime metrics"

runtime_metric = re.compile(
    r"yCommon(?:Metrics|PagePadding|CardGap|CardPaddingH|CardPaddingV|LabelGap|ControlGap|"
    r"SectionGap|SectionBottom|RowVertical|IconSize|SmallIconSize|CardRadius|ControlRadius|ChipHeight|TouchTarget)\("
)
for name in [p.name for p in sorted(compose.glob("YHostedCompose*.kt"))] + ["YHostedPluginCompose.kt", "YManagedPageCompose.kt"]:
    source = (compose / name).read_text(encoding="utf-8")
    assert runtime_metric.search(source), f"{name} does not use runtime metrics"
    assert "YCommonUiTokens." not in source, f"{name} still uses static tokens"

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
