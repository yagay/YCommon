#!/usr/bin/env python3
"""Static contract for the Compose-only hosted UI component layer."""
from pathlib import Path
import re

root = Path(__file__).resolve().parent.parent
ui = root / "common-ui/src/main/kotlin/com/yagay/common/hosted"
files = {p.name for p in ui.glob("*.kt")}
assert files == {"YHostedModels.kt", "YHostedTone.kt", "YHostedV2Models.kt", "YHostedImages.kt"}, f"unexpected hosted files: {sorted(files)}"

for relative in (
    "common-ui/src/main/kotlin/com/yagay/common/YHostedViews.kt",
    "common-ui/src/main/kotlin/com/yagay/common/CommonDiagnosticPanel.kt",
    "common-ui/src/main/kotlin/com/yagay/common/ui/UiTheme.kt",
    "common-ui/src/main/kotlin/com/yagay/common/ui/CommonCatalogHost.kt",
    "common-ui/src/main/kotlin/com/yagay/common/ui/CommonSystemBars.kt",
    "common-ui/src/main/kotlin/com/yagay/common/ui/SharedNavigation.kt",
    "common-ui/src/main/kotlin/com/yagay/common/ui/CommonDashboardCards.kt",
    "common-web/src/main/kotlin/com/yagay/common/web/YWebBrowserView.kt",
    "common-build/compat-smoke/src/main/kotlin/com/yagay/common/smoke/HostedUiInstrumentation.kt",
):
    assert not (root / relative).exists(), f"native View UI file still present: {relative}"

ui_gradle = (root / "common-build/ui/build.gradle").read_text(encoding="utf-8")
assert "com.google.android.material" not in ui_gradle
assert "androidx.recyclerview" not in ui_gradle

ui_source = "\n".join(p.read_text(encoding="utf-8") for p in (root / "common-ui/src/main/kotlin").rglob("*.kt"))
for forbidden in ("android.view.View", "android.widget.", "android.app.AlertDialog", "androidx.recyclerview", "com.google.android.material"):
    assert forbidden not in ui_source, f"native UI dependency leaked into common-ui: {forbidden}"

hosted_source = "\n".join(p.read_text(encoding="utf-8") for p in ui.glob("*.kt"))
assert not re.search(r"[\u4e00-\u9fff]", hosted_source), "hard-coded Chinese text in hosted shared sources"

for symbol in ("YHostedMetric", "YHostedKeyValue", "YHostedAction", "class YHostedListItem", "YHostedFormField", "YHostedPickerOption", "object YHostedFormat", "fun hexDump(", "fun humanBytes(", "fun humanDuration("):
    assert symbol in (ui / "YHostedModels.kt").read_text(encoding="utf-8"), f"YHostedModels missing {symbol}"
for symbol in ("YHostedNavItem", "YHostedMediaItem", "YHostedSchemaField", "YHostedPermissionGroup", "YHostedChartSeries", "YHostedLogEntry", "YHostedDiffItem", "YHostedEvidenceItem", "YHostedBackupStep", "YHostedUpdateInfo"):
    assert symbol in (ui / "YHostedV2Models.kt").read_text(encoding="utf-8"), f"YHostedV2Models missing {symbol}"

images = (ui / "YHostedImages.kt").read_text(encoding="utf-8")
for symbol in ("object YImageLoader", "fun loadSync(", "fun fetchBytes(", "fun clearMemory(", "fun clearDisk(", "fun cachedCount(", "object YAppIconLoader", "fun loadBitmap("):
    assert symbol in images, f"YHostedImages missing {symbol}"
for symbol in ("ImageView", "YHostedImageView", "YHostedCropView", "YHostedImagePreview"):
    assert symbol not in images, f"native image view still present: {symbol}"

icons = (root / "common-ui/src/main/kotlin/com/yagay/common/ui/CommonIcons.kt").read_text(encoding="utf-8")
for symbol in ("object CommonIcons", "fun ids(", "fun supports(", "fun pathData(", "fun resolvedPath(", "fun notificationIcon("):
    assert symbol in icons, f"CommonIcons missing {symbol}"
assert "PathParser" not in icons and "Drawable" not in icons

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

compose_dir = root / "common-compose/src/main/kotlin/com/yagay/common/compose"
compose_files = sorted(compose_dir.glob("*.kt"))
compose_all = "\n".join(p.read_text(encoding="utf-8") for p in compose_files)
assert "androidx.compose.ui.viewinterop.AndroidView" not in compose_all, "common-compose must not bridge native Views"
assert "android.widget." not in compose_all, "common-compose must not use native widgets"
assert "UiTheme" not in compose_all, "common-compose still references removed UiTheme"
assert not re.search(r"\bCommonDiagnosticPanel\b", compose_all), "common-compose still references removed native diagnostic panel"

theme_tokens = (compose_dir / "YCommonThemeTokens.kt").read_text(encoding="utf-8")
for symbol in ("LocalYCommonAppearance", "fun yCommonAppearance(", "fun YCommonAppearance.toYCommonColorScheme(", "val YCommonTypography", "val YCommonShapes"):
    assert symbol in theme_tokens, f"YCommonThemeTokens missing {symbol}"

pages = (compose_dir / "YCommonPages.kt").read_text(encoding="utf-8")
for symbol in ("fun YCommonAppTheme(", "fun YIcon(", "fun YDashboardScaffold(", "fun YPage(", "fun YSection(", "fun YActionRow(", "fun YAppearanceSettings(", "fun YHostLanguagePicker("):
    assert symbol in pages, f"YCommonPages missing {symbol}"
for symbol in ("LocalYCommonAppearance", "YAppearancePreferences.appearance", "YCommonUiTokens", "PathParser", "CommonIcons.resolvedPath", "Canvas", "Stroke(width = 1.8f"):
    assert symbol in pages, f"YCommonPages missing Compose icon/theme contract: {symbol}"
assert "YEmbeddedPage" not in pages

common_ui = (compose_dir / "YCommonUi.kt").read_text(encoding="utf-8")
for symbol in ("fun YCommonTheme(", "fun YSettingsGroup(", "fun YSettingSwitch(", "fun YSettingAction(", "fun YConfirmationDialog(", "fun YLanguagePicker(", "fun YProgress(", "fun YCard(", "fun YDashboardHero(", "fun YPageSummary(", "fun YSafeScreen("):
    assert symbol in common_ui, f"YCommonUi missing {symbol}"
assert "LocalContentColor provides MaterialTheme.colorScheme.onBackground" in common_ui

for symbol in (
    "YHostedMetricGrid", "YHostedKeyValueRow", "YHostedBanner", "YHostedEmptyState",
    "YHostedSegmented", "YHostedLogView", "YHostedRichList",
    "YHostedScaffold", "YHostedPager", "YHostedSwitchRow", "YHostedActionRow",
    "YHostedValueRow", "YHostedSliderRow", "YHostedChoiceRow", "YHostedChoiceDialog",
    "YHostedMultiChoiceDialog", "YHostedStateHost", "YHostedLoadingState",
    "YHostedErrorState", "YHostedSparkline", "YHostedProgressRow",
    "YHostedConfirmDialog", "YHostedPromptDialog", "YHostedFormDialog",
):
    assert f"fun {symbol}(" in compose_all, f"Compose parity missing {symbol}"

v2 = (compose_dir / "YHostedComposeV2.kt").read_text(encoding="utf-8")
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
    "YHostedResultPanel", "YHostedDraggablePanel", "YHostedImage",
):
    assert f"fun {symbol}(" in v2, f"Compose V2 parity missing {symbol}"
image_fn = v2[v2.index("fun YHostedImage("):][:1400]
assert "produceState" in image_fn and "YImageLoader.loadSync" in image_fn and "Image(" in image_fn
assert "ImageView" not in image_fn

parity = (compose_dir / "YCommonComposeParity.kt").read_text(encoding="utf-8")
for symbol in (
    "YCommonDetailDialog", "YCommonDetailConfirmDialog", "YCommonDetailChooseDialog",
    "YCommonDetailOrderDialog", "YCommonSettingsTextDialog", "YCommonSettingsChoiceDialog",
    "YCommonSettingsPercentDialog", "YCommonAppearancePanel", "YCommonDiagnosticPanelContent",
    "YCommonBackupPanel",
):
    assert f"fun {symbol}(" in parity, f"Common Compose parity missing {symbol}"
for removed in ("fun YCommonCatalogHost(", "fun YCommonModuleUpdaterPanel(", "fun YCommonDiagnosticDialogLauncher("):
    assert removed not in parity, f"native bridge wrapper still present: {removed}"
assert "YAppearanceSettings(" in parity and "yCommonAppearance()" in parity

web = root / "common-web/src/main/kotlin/com/yagay/common/web"
for name in ("YWebViewHost.kt", "YWebViewCompose.kt", "YWebBrowserModels.kt"):
    assert (web / name).is_file(), f"missing common-web file {name}"
web_compose = (web / "YWebViewCompose.kt").read_text(encoding="utf-8")
for symbol in ("fun YWebView(", "class YWebBrowserState", "fun rememberYWebBrowserState(", "fun YWebBrowserScreen(", "fun YHostedBrowserChrome("):
    assert symbol in web_compose, f"YWebViewCompose missing {symbol}"
web_models = (web / "YWebBrowserModels.kt").read_text(encoding="utf-8")
for symbol in ("data class YWebTab", "data class YWebProfile", "class YWebProfileStore", "fun YWebDownload.enqueue"):
    assert symbol in web_models, f"YWebBrowserModels missing {symbol}"
web_all = "\n".join(p.read_text(encoding="utf-8") for p in web.glob("*.kt"))
for removed in ("UiTheme", "UiIcon", "YAppearancePreferences"):
    assert removed not in web_all, f"common-web still references removed native UI: {removed}"

compat = root / "common-build/compat-smoke"
assert (compat / "src/main/kotlin/com/yagay/common/smoke/ComposeUiInstrumentation.kt").is_file()
assert "ComposeUiInstrumentation" in (compat / "src/main/AndroidManifest.xml").read_text(encoding="utf-8")
assert "implementation project(':compose')" in (compat / "build.gradle").read_text(encoding="utf-8")
assert (root / "docs/HOSTED-UI.md").is_file()
print("Compose-only hosted UI component contract passed")
