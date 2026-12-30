#!/usr/bin/env python3
"""Static contract for the hosted UI component layer (no Android runtime needed)."""
from pathlib import Path
import re

root = Path(__file__).resolve().parent.parent
ui = root / "common-ui/src/main/kotlin/com/yagay/common/hosted"
files = {p.name for p in ui.glob("*.kt")}
required = {
    "YHostedUi.kt", "YHostedTone.kt", "YHostedModels.kt", "YHostedRows.kt",
    "YHostedList.kt", "YHostedStateHost.kt", "YHostedDataViews.kt",
    "YHostedPager.kt", "YHostedSegmented.kt", "YHostedScaffold.kt",
    "YHostedNavigator.kt", "YHostedFormDialog.kt",
    "YHostedNavigation.kt", "YHostedSheets.kt", "YHostedRichGrid.kt",
    "YHostedImages.kt", "YHostedPickers.kt", "YHostedCharts.kt",
    "YHostedPermissionCenter.kt", "YHostedTemplates.kt", "YHostedControls.kt",
    "YHostedV2Models.kt",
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
    "fun tabStrip(", "fun navigationShell(", "fun splitLayout(", "fun pageStack(", "fun drawer(",
    "fun sheet(", "fun actionSheet(", "fun anchorMenu(", "fun floatingPanel(", "fun resultPanel(", "fun draggablePanel(",
    "fun richGrid(", "fun searchBar(", "fun selectionBar(", "fun sectionedList(", "fun accordionList(",
    "fun lineChart(", "fun barChart(", "fun gauge(", "fun logcatView(", "fun jsonTree(", "fun evidenceView(", "fun diffView(",
    "fun imageView(", "fun previewImage(", "fun cropView(",
    "fun permissionCenter(", "fun fileExplorer(", "fun downloadCenter(", "fun diagnosticCenter(",
    "fun backupWizard(", "fun updateCenter(", "fun credentialsEditor(",
    "fun datePicker(", "fun timePicker(", "fun dateRangePicker(", "fun colorPicker(", "fun captureKey(",
    "fun appPicker(", "fun multiPicker(", "fun componentPicker(", "fun schemaForm(", "fun codeEditor(",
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

# Hosted UI must use the shared 10-language resource catalogs rather than hard-coded Chinese copy.
res = root / "common-ui/src/main/res"
hosted_strings = res / "values/ycommon_hosted_strings.xml"
assert hosted_strings.is_file(), "missing hosted UI default strings"
keys = set(re.findall(r'<string name="(yc_hosted_[a-z_]+)">', hosted_strings.read_text(encoding="utf-8")))
required_keys = {
    "yc_hosted_back", "yc_hosted_retry", "yc_hosted_confirm", "yc_hosted_cancel",
    "yc_hosted_save", "yc_hosted_search", "yc_hosted_empty", "yc_hosted_no_data", "yc_hosted_trend",
}
assert required_keys <= keys, f"missing hosted string keys: {sorted(required_keys - keys)}"
for locale in ("b+zh+Hans", "b+zh+Hant", "ja", "ko", "de", "fr", "es", "pt", "ru"):
    path = res / f"values-{locale}/ycommon_hosted_strings.xml"
    assert path.is_file(), f"missing hosted locale {locale}"
    locale_keys = set(re.findall(r'<string name="(yc_hosted_[a-z_]+)">', path.read_text(encoding="utf-8")))
    assert locale_keys == keys, f"{path}: key mismatch"
for path in ui.glob("*.kt"):
    assert not re.search(r'[\u4e00-\u9fff]', path.read_text(encoding="utf-8")), f"hard-coded Chinese text in {path.name}"

compose_dir = root / "common-compose/src/main/kotlin/com/yagay/common/compose"
compose = "\n".join(p.read_text(encoding="utf-8") for p in sorted(compose_dir.glob("YHostedCompose*.kt")))
for symbol in (
    "YHostedMetricGrid", "YHostedKeyValueRow", "YHostedBanner", "YHostedEmptyState",
    "YHostedSegmented", "YHostedLogView", "YHostedRichList",
    "YHostedScaffold", "YHostedPager", "YHostedSwitchRow", "YHostedActionRow",
    "YHostedValueRow", "YHostedSliderRow", "YHostedChoiceRow", "YHostedChoiceDialog",
    "YHostedMultiChoiceDialog", "YHostedStateHost", "YHostedLoadingState",
    "YHostedErrorState", "YHostedSparkline", "YHostedProgressRow",
    "YHostedConfirmDialog", "YHostedPromptDialog", "YHostedFormDialog",
):
    assert f"fun {symbol}(" in compose, f"Compose parity missing {symbol}"

compose_v2 = "\n".join(p.read_text(encoding="utf-8") for p in sorted(compose_dir.glob("YHostedComposeV2.kt")))
for symbol in (
    "YHostedNavigationShell", "YHostedSplitLayout", "YHostedActionSheet", "YHostedBottomSheet",
    "YHostedRichGrid", "YHostedSelectionBar", "YHostedSearchBar", "YHostedLineChart",
    "YHostedBarChart", "YHostedGauge", "YHostedLogcatView", "YHostedJsonTreeView",
    "YHostedEvidenceView", "YHostedDiffView", "YHostedPermissionCenter",
    "YHostedDatePickerDialog", "YHostedTimePickerDialog", "YHostedColorPickerDialog",
    "YHostedKeyCaptureDialog", "YHostedSchemaFormDialog", "YHostedCodeEditor",
    "YHostedFileExplorer", "YHostedDownloadCenter", "YHostedDiagnosticCenter",
    "YHostedBackupWizard", "YHostedUpdateCenter", "YHostedAppPickerDialog",
    "YHostedSearchableMultiPicker", "YHostedPageStack", "YHostedDrawer",
    "YHostedResultPanel", "YHostedDraggablePanel",
):
    assert f"fun {symbol}(" in compose_v2, f"Compose V2 parity missing {symbol}"

compose_parity = (compose_dir / "YCommonComposeParity.kt").read_text(encoding="utf-8")
for symbol in (
    "YCommonCatalogHost", "YCommonDetailDialog", "YCommonDetailConfirmDialog",
    "YCommonDetailChooseDialog", "YCommonDetailOrderDialog", "YCommonSettingsTextDialog",
    "YCommonSettingsChoiceDialog", "YCommonSettingsPercentDialog", "YCommonAppearancePanel",
    "YCommonModuleUpdaterPanel", "YCommonDiagnosticPanelContent", "YCommonBackupPanel",
):
    assert f"fun {symbol}(" in compose_parity, f"Common Compose parity missing {symbol}"

assert (root / "common-web/src/main/kotlin/com/yagay/common/web/YWebViewHost.kt").is_file()
assert (root / "common-web/src/main/kotlin/com/yagay/common/web/YWebBrowserView.kt").is_file()
assert (root / "common-web/src/main/kotlin/com/yagay/common/web/YWebViewCompose.kt").is_file()
assert (root / "docs/HOSTED-UI.md").is_file()
print("Hosted UI component contract passed")
