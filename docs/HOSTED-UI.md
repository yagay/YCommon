# Compose UI 组件层

YCommon 1.0.0-rc.17 起收敛为 **Compose 单一 UI 栈**。`common-compose` 提供主题、token、尺寸/间距、图标、图片加载和全部通用页面/组件；`common-ui` 只保留与 View 无关的共享模型、外观偏好、图标路径、图片缓存、目录/设置纯逻辑与通知/导出工具，不再包含原生 View UI。`common-web` 只保留 `YWebViewHost` 平台宿主与 Compose 浏览器界面。

## 主题与设计 token

宿主页面最外层使用 `YCommonAppTheme { ... }`。承载 ComposeView 的 Activity 需要是 `ComponentActivity` / `AppCompatActivity`（或自行提供 `ViewTreeLifecycleOwner` 与 `SavedStateRegistryOwner`）：

```kotlin
YCommonAppTheme {
    YDashboardScaffold(
        title = "设置",
        destinations = listOf(YDestination("home", "主页", "home")),
        selected = "home",
        onSelect = { /* navigate */ }
    ) {
        YPage {
            YSection("外观") { /* rows */ }
        }
    }
}
```

- `YCommonAppTheme` 监听 `YAppearancePreferences`（`ycommon.appearance` SharedPreferences），解析为 `YCommonAppearance`，并通过 `LocalYCommonAppearance` 提供给所有子组件；同时设置 Material 3 `colorScheme`、`YCommonTypography`、`YCommonShapes` 以及系统栏明暗外观。
- `YCommonTheme(dark = ...)` 用于预览、测试或宿主自行管理主题时，使用同一套颜色/字体/形状 token。
- `YCommonUiTokens` 定义页面/卡片/行间距、触控高度、圆角、图标尺寸与字号；`YCommonTypography` 与 `YCommonShapes` 将 token 映射到 Material 3。`yCommonAppearance()`、`yCommonPagePadding()`、`yCommonCardGap()` 可在组件内读取当前外观。
- `YAppearancePreferences.appearance(context)` 返回纯数据 `YCommonAppearance`；`setMode`、`setCompact`、`setPalette`、`setCustomColor`、`reset` 是唯一写入入口。`YAppearanceSettings` / `YCommonAppearancePanel` 是内置的 Compose 外观设置界面。

## 图标

`CommonIcons` 保存共享的 24 单位、1.8 描边路径数据，提供 `ids()`、`supports(name)`、`pathData(name)`、`resolvedPath(name)` 和 `notificationIcon(context, name, fallback)`。别名仍由 `CommonCatalogPresentation.icon(name)` 归一化。

Compose 侧 `YIcon(name, modifier, tint)` 使用 Compose `PathParser` + `Canvas` 绘制路径，不再通过 `AndroidView` 包装 `ImageView` 或原生 `Drawable`。所有导航栏、按钮、空状态和表单图标共享同一套几何与主题色。

## 图片

- `YHostedImage(url, modifier, contentDescription)`：Compose `Image` + `produceState`，在 `Dispatchers.IO` 调用 `YImageLoader.loadSync(context, url)`；加载中/失败时显示主题表面占位。
- `YImageLoader`（`common-ui/hosted`）只负责纯 Bitmap/磁盘缓存：`loadSync`、`fetchBytes`、`clearMemory`、`clearDisk`、`cachedCount`；内存 LRU + 128 MiB/30 天磁盘配额 + 同 URL 去重 + 按尺寸采样。
- `YAppIconLoader.loadBitmap(context, packageName, sizePx)` 返回应用图标 Bitmap，供 Compose 组件直接显示。

## 页面与通用组件

`common-compose` 中的通用组件不持有业务状态、页面栈或持久化逻辑：

- 页面与主题：`YCommonAppTheme`、`YCommonTheme`、`YPage`、`YSection`、`YCard`、`YDashboardScaffold`、`YSafeScreen`、`YProgress`、`YNotice`、`YEmptyState`、`YPageSummary`、`YDashboardHero`、`YSearchField`、`YPluginEntry`、`YHostLanguagePicker`。
- 行与操作：`YActionRow`、`YStatusLine`、`YSettingAction`、`YSettingSwitch`、`YSettingsGroup`、`YConfirmationDialog`、`YLanguagePicker`。
- 外观与语言：`YAppearanceSettings`、`YAppearancePreferences`、`YLocalePolicy` 驱动的语言选择。
- Hosted 基础：`YHostedScaffold`、`YHostedPager`、`YHostedTabStrip`、`YHostedNavigationShell`、`YHostedSplitLayout`、`YHostedStateHost`、`YHostedLoadingState`、`YHostedErrorState`、`YHostedEmptyState`、`YHostedBanner`、`YHostedPageStack`、`YHostedDrawer`、`YHostedBottomSheet`、`YHostedActionSheet`、`YHostedResultPanel`、`YHostedDraggablePanel`。
- Hosted 行与选择：`YHostedSwitchRow`、`YHostedActionRow`、`YHostedValueRow`、`YHostedKeyValueRow`、`YHostedSliderRow`、`YHostedChoiceRow`、`YHostedChoiceDialog`、`YHostedMultiChoiceDialog`、`YHostedSegmented`、`YHostedSearchBar`、`YHostedSelectionBar`。
- Hosted 数据展示：`YHostedMetricGrid`、`YHostedSparkline`、`YHostedLineChart`、`YHostedBarChart`、`YHostedGauge`、`YHostedLogView`、`YHostedLogcatView`、`YHostedJsonTreeView`、`YHostedEvidenceView`、`YHostedDiffView`、`YHostedProgressRow`、`YHostedRichList`、`YHostedRichGrid`。
- Hosted 表单与选择器：`YHostedConfirmDialog`、`YHostedPromptDialog`、`YHostedFormDialog`、`YHostedSchemaFormDialog`、`YHostedCodeEditor`、`YHostedDatePickerDialog`、`YHostedTimePickerDialog`、`YHostedColorPickerDialog`、`YHostedKeyCaptureDialog`、`YHostedAppPickerDialog`、`YHostedSearchableMultiPicker`。
- Hosted 产品模板：`YHostedPermissionCenter`、`YHostedFileExplorer`、`YHostedDownloadCenter`、`YHostedDiagnosticCenter`、`YHostedBackupWizard`、`YHostedUpdateCenter`。
- 通用弹层：`YCommonDetailDialog`、`YCommonDetailConfirmDialog`、`YCommonDetailChooseDialog`、`YCommonDetailOrderDialog`、`YCommonSettingsTextDialog`、`YCommonSettingsChoiceDialog`、`YCommonSettingsPercentDialog`、`YCommonDiagnosticPanelContent`、`YCommonBackupPanel`、`YCommonAppearancePanel`。

所有日期/时间/颜色/表单组件均为 Compose 实现，`common-compose` 源码不包含 `AndroidView` 或原生 `android.widget`。

## 共享模型与逻辑（`common-ui`，无 View UI）

`common-ui` 保留以下与 UI 框架无关的公共能力：

- `com.yagay.common.hosted`：`YHostedTone`、`YHostedModels`、`YHostedV2Models`（含 `YHostedFormField`、`YHostedPickerOption`）、`YImageLoader`、`YAppIconLoader`。
- `com.yagay.common.ui`：`CommonIcons`、`UiPalette`、`CommonCatalogPresentation`、`CommonCategories`、`CatalogStateHolder`、`CatalogSearchEngine`、`CatalogSearchIndex`、`CommonDetailDialogs`（仅 `Detail`/`Option` 数据模型）。
- `com.yagay.common`：`YCommonAppearance`、`YAppearancePreferences`、`YCommonUiTokens`、`CommonDiagnosticExport`（`createExportIntent`/`writeExport`/`writeFullExport`）、`CommonModuleNotification`、配置/备份/日志/设置事务等纯逻辑。

`CommonDiagnosticExport` 替代原 `CommonDiagnosticPanel` 中的 SAF 导出部分；Compose 侧使用 `YCommonDiagnosticPanelContent` 展示快照并触发导出回调。`CommonModuleNotification` 继续提供可选通知入口；原 `CommonModuleEntry` 的原生对话框已删除，由宿主以后用 Compose 重新实现。

## WebView（`common-web`）

- `YWebView(url, ...)`：Compose 平台桥接，内部 `AndroidView` 只承载 `YWebViewHost`（WebView 本身），生命周期在 dispose 时释放。
- `YWebBrowserScreen(initialUrl, ...)`：Compose 地址栏、前进/后退、刷新、多标签条、进度条和标题栏，内容区通过 `key(activeId) { AndroidView(factory = { host }) }` 挂载当前标签的 `YWebViewHost`。
- `YWebBrowserState` / `rememberYWebBrowserState`：Compose 状态化的多标签控制器，持有每个标签的 `YWebViewHost`、转发监听并同步 `YWebTab` 状态；`YHostedBrowserChrome` 是浏览器界面的别名。
- `YWebBrowserModels.kt`：`YWebTab`、`YWebProfile`、`YWebProfileStore` 与 `YWebDownload.enqueue`。`common-web` 不再包含原生 `YWebBrowserView`/`YWebChromeView`。

## 从旧版迁移

1.0.0-rc.17 有意移除原生 View UI 和双栈对等层：`YHostedUi`、`YHostedViews`、`UiTheme`、`CommonUiComponents`、`CommonCatalogHost`、`CommonModuleUpdater`、`CommonDiagnosticPanel`、`CommonSystemBars`、`SharedNavigation`、原生 `YWebBrowserView`/`YWebChromeView` 等。YPlugs/YPlugins/Xhongguo 等接入方继续使用各自旧的 YCommon pin，待 YCommon 稳定后再按 Compose 组件重新接入。

## 设计约束

- 不依赖宿主资源 ID，不创建独立 Activity/Window，不自动申请权限。
- 不添加系统栏 padding；宿主负责 insets（`YSafeScreen` 或宿主 Scaffold 的 content padding）。
- 组件只负责展示、输入和交互状态；校验、持久化、权限与业务策略仍由接入方负责。
- 文案复用 `common-ui` 的 10 个语言目录 `yc_hosted_*` 资源（默认英文，含简繁中文、日、韩、德、法、西、葡、俄）。
