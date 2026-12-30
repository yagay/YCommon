#!/usr/bin/env python3
"""Static contract for the hosted UI component layer (no Android runtime needed)."""
from pathlib import Path

root = Path(__file__).resolve().parent.parent
ui = root / "common-ui/src/main/kotlin/com/yagay/common/hosted"
files = {p.name for p in ui.glob("*.kt")}
required = {
    "YHostedUi.kt", "YHostedTone.kt", "YHostedModels.kt", "YHostedRows.kt",
    "YHostedList.kt", "YHostedStateHost.kt", "YHostedDataViews.kt",
    "YHostedPager.kt", "YHostedSegmented.kt", "YHostedScaffold.kt",
    "YHostedNavigator.kt", "YHostedFormDialog.kt",
}
missing = required - files
assert not missing, f"missing hosted UI files: {sorted(missing)}"

ui_source = (ui / "YHostedUi.kt").read_text(encoding="utf-8")
for symbol in (
    "fun page(", "fun card(", "fun scroll(", "fun toolbar(", "fun scaffold(",
    "fun pager(", "fun lazyPager(", "fun segmented(", "fun navigator(",
    "fun switchRow(", "fun actionRow(", "fun valueRow(", "fun sliderRow(", "fun choiceRow(",
    "fun richList(", "fun stateHost(", "fun loadingView(", "fun emptyView(", "fun errorView(",
    "fun banner(", "fun metricGrid(", "fun sparkline(", "fun logView(", "fun progressRow(",
    "fun confirm(", "fun prompt(", "fun promptValidated(", "fun choose(", "fun multiChoose(",
    "fun searchChoose(", "fun form(", "fun toast(",
):
    assert symbol in ui_source, f"YHostedUi missing {symbol}"

for symbol in ("setItems(", "setEmptyText(", "setOnItemClick(", "setOnItemLongClick(", "class YHostedList"):
    assert symbol in (ui / "YHostedList.kt").read_text(encoding="utf-8"), f"YHostedList missing {symbol}"
for symbol in ("showLoading(", "showEmpty(", "showError(", "setContent(", "class YHostedStateHost", "class YHostedBanner"):
    assert symbol in (ui / "YHostedStateHost.kt").read_text(encoding="utf-8"), f"YHostedStateHost missing {symbol}"
for symbol in ("class YHostedPager", "fun select(", "fun setLabel("):
    assert symbol in (ui / "YHostedPager.kt").read_text(encoding="utf-8"), f"YHostedPager missing {symbol}"
for symbol in ("class YHostedScaffold", "fun setContent(", "fun setBusy(", "fun showBanner(", "fun clearBanner("):
    assert symbol in (ui / "YHostedScaffold.kt").read_text(encoding="utf-8"), f"YHostedScaffold missing {symbol}"
for symbol in ("interface YHostedBackHandler", "fun push(", "fun pop(", "fun onBackPressed("):
    assert symbol in (ui / "YHostedNavigator.kt").read_text(encoding="utf-8"), f"YHostedNavigator missing {symbol}"
for symbol in ("fun hexDump(", "fun humanBytes(", "fun humanDuration(", "class YHostedListItem", "object YHostedFormat"):
    assert symbol in (ui / "YHostedModels.kt").read_text(encoding="utf-8"), f"YHostedModels missing {symbol}"
assert "class YHostedViews" in (root / "common-ui/src/main/kotlin/com/yagay/common/YHostedViews.kt").read_text(encoding="utf-8")
assert (root / "docs/HOSTED-UI.md").is_file()
compose = (root / "common-compose/src/main/kotlin/com/yagay/common/compose/YHostedCompose.kt").read_text(encoding="utf-8")
for symbol in ("YHostedMetricGrid", "YHostedKeyValueRow", "YHostedBanner", "YHostedEmptyState", "YHostedSegmented", "YHostedLogView", "YHostedRichList"):
    assert f"fun {symbol}(" in compose, f"Compose parity missing {symbol}"
print("Hosted UI component contract passed")
