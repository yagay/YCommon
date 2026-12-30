# Compose UI 组件层

YCommon 1.0.0-rc.18 起使用 **Compose 单一 UI 栈**。`common-compose` 提供主题、token、尺寸/间距、图标、图片加载和全部通用页面/组件；`common-ui` 只保留与 View 无关的共享模型、外观偏好、图标路径、图片缓存、目录/设置纯逻辑、更新/入口控制器与通知/导出工具，不再包含原生 View UI。`common-web` 只保留 `YWebViewHost` 平台宿主与 Compose 浏览器界面。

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

- `YCommonAppTheme` 监听 `YAppearancePreferences`（`ycommon.appearance` SharedPreferences），解析为 `YCommonAppearance`，并通过 `LocalYCommonAppearance`、`LocalYCommonMetrics` 提供给所有子组件；同时设置 Material 3 `colorScheme`、缩放后的 `typography`、动态 `shapes` 以及系统栏明暗外观（API 30+ 使用 `WindowInsetsController`，API 29 使用 legacy light-bar flags）。
- `YCommonTheme(dark = ...)` 与 `YCommonAppTheme` 共用同一个主题宿主：传入 `appearance` 或 `dark` 时按参数解析，否则委托给 `YCommonAppTheme` 监听持久化外观，不再出现两套主题行为。
- `YCommonUiTokens` 定义页面/卡片/行间距、触控高度、圆角、图标尺寸与字号的默认值；`YCommonAppearance.metrics()` / `YCommonMetrics` 暴露运行时尺寸（`pagePadding`、`cardGap`、`cardPaddingH/V`、`rowHeight`、`buttonHeight`、`iconSize`、`cardRadius`、`controlRadius`、`fontScalePercent`、`densityLevel`），并派生 `labelGap`、`controlGap`、`sectionGap`、`sectionBottom`、`rowVertical`、`smallIconSize`、`chipHeight`、`touchTarget`。Compose 组件统一通过 `yCommonMetrics()` 及 `yCommonPagePadding()` / `yCommonCardGap()` / `yCommonCardPaddingH()` 等运行时 helper 取值，密度和布局设置会覆盖全部页面、hosted 组件、插件声明页与受管页。
- `YAppearancePreferences.appearance(context)` 返回纯数据 `YCommonAppearance`；`setMode`、`setDensityLevel`、`setFontScale`、`setPalette`、`setCustomColor`、`setPagePadding`、`setCardGap`、`setCardPadding`、`setRowHeight`、`setButtonHeight`、`setIconSize`、`setCardRadius`、`setControlRadius`、`reset`、`exportJson`、`importJson` 是唯一写入/导入入口。`importJson` 严格校验所有 YCommon 外观键，非法输入不会修改现有偏好。`YAppearanceSettings` / `YCommonAppearancePanel` 是内置的 Compose 外观设置界面（主题、三档密度、强调色/自定义 HEX、字体缩放、9 项布局尺寸与恢复默认）。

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

## 诊断、更新、设置面板与模块入口（rc.18）

- **诊断日志**：`YCommonDiagnosticScreen(snapshot, onClear, onExport, onClose, title)` 提供来源/级别/搜索过滤、末尾 600 行与 96 KB 上限、后台刷新、确认清理与导出回调；`YCommonDiagnosticFilter` 按 token 边界匹配 `level=...`（支持行尾/Tab），`select()` 流式保留有界尾部并返回总匹配数，`display()` 负责字符上限截断；`YCommonDiagnosticDialog` 只保留日志区域内部滚动，不再嵌套外层滚动；刷新按钮通过 `rememberUpdatedState` 使用最新 `snapshot` 回调。宿主继续用 `CommonDiagnosticExport.createExportIntent()` 启动 SAF，并在用户选择目标后于工作线程调用 `CommonDiagnosticExport.writeExport(context, uri, snapshot)`。旧的 `YCommonDiagnosticPanelContent` 仍保留作为简单快照面板。
- **模块更新**：`YCommonModuleUpdater(context, repository, apkName, manifestName, listener)` 是 View-free 控制器：读取公开 GitHub release manifest（32 KB 上限），校验包名、release 通道、版本名/tag、大小、SHA-256 与安装签名；repository/资源名通过 `CommonReleaseValidation.validRepository` / `validAssetName` 校验（拒绝 `.`/`..` 段、路径分隔符与前导点）；自动检查最多每 6 小时一次并持久化到 `ycommon_module_updater` 偏好（失败也占用间隔，交互式检查可立即重试）；下载写入 `cache/module-update/<apkName>`，校验摘要与 APK 归档后通过 `${applicationId}.update_files` FileProvider 启动系统安装器。宿主需声明 `FileProvider` 且 `cache-path` 覆盖 `module-update/`。`State.error` 只保存 `YCommonUpdateError` 稳定错误码；`State.actionError` 记录安装器/系统设置/发布页等非致命动作错误，不覆盖当前 phase 或更新卡片。Compose 侧使用 `rememberYCommonModuleUpdater(...)` + `YCommonUpdateScreen` / `YCommonUpdateDialog`（默认 `autoCheck = true`，可关闭）；`Phase` 覆盖空闲、检查中、已是最新、可更新、无清单、错误、下载中、待安装与待授权未知来源。
- **设置面板**：`YCommonSettingsPanel(modulePrefs, localPrefs, onDismiss, keys, state, scrollable, content)` 支持底部/居中/全高模式、30–100% 高度、拖动标题条调整高度、记忆高度、遮罩透明度、外部点击关闭与 IME 全高；Dialog 内部获取 `LocalView` 查找 `DialogWindowProvider` 清除系统 dim，内容应用 `WindowInsets.safeDrawing` 与 `imePadding()` 避免系统栏/键盘遮挡；`rememberYCommonPanelState` 只对 `YCommonPanelKeys.matches` 命中的偏好变化调用 `reload()`。宿主提供模块/本地 `SharedPreferences` 与 `YCommonPanelKeys`。
- **模块入口**：`YCommonModuleEntry(activity, prefs, name, noticeId, permissionRequest, settingsIntent, connected, enabled, toggle, restart)` 处理可选通知快捷入口（设置/启停/重启）、POST_NOTIFICATIONS 请求转发（`permissionResult`）、`handle(intent)` 动作分发、`confirmToggle` 确认校验与 launcher alias 显示/隐藏（隐藏需要框架已连接）。权限请求通过待处理状态保护，迟到的授权结果不会重新开启用户已关闭的入口；提供 `addListener`/`removeListener` 通知偏好与 alias 变更。Compose 侧 `YCommonModuleEntryScreen` 结合生命周期 `ON_RESUME` 与监听器刷新开关/alias 状态，仅在真实拒绝后显示权限提示，并将通知不可用原因映射到 10 语言资源；`CommonModuleNotification` 继续提供底层通知投递。
- **设置目录**：`com.yagay.common.settings.YSettingsCatalog` / `YSettingsCategory` / `YSettingsSection` / `YSettingDescriptor`（SWITCH/CHOICE/SLIDER/TEXT/ACTION/INFO、依赖、状态/冲突、收藏/置顶、模块覆盖、notice、choices、slider 范围/步长/单位、搜索含 choice 文案）与 `YCommonSettingsScreen` 配套；设置页支持搜索、分类/收藏 chip、批量模式（仅对可编辑且依赖满足/非 unavailable 的行生效，全选复用同一判定）、依赖与不可用态、保存失败重试、响应式 `writeGuard`（`derivedStateOf`）、默认只读提示（`yc_settings_read_only`）、`valueFormatter`、choice/text 对话框与 slider 行。
- **原语与导航**：`YLabel`、`YSummary`、`YPill`、`YStatusPill`、`YButton`、`YSecondaryButton`、`YIconButton`、`YDivider`、`YSwitchControl`、`YChoiceField`、`YAnchorMenu`、`YCommonFloatingPanel`、`YHostedAccordion`、`YCollapsibleSection`、`YCommonPaletteDialog`、`YCommonCustomColorDialog`、`YCommonPaletteEditor`；`YSwitchControl` 使用 `toggleable` + `Role.Switch`，`YPill` 可点击时提供最小触控目标与按钮语义，`YSearchField` 清除按钮带本地化 contentDescription，`YCommonFloatingPanel(fullScreen = true)` 真正填充窗口并处理安全区/IME，`YHostedAccordion` 按 section ID 保持展开状态；`YHostedNavigatorState` / `rememberYHostedNavigatorState` / `YHostedNavigator` 提供 push/pop/replace/clearToRoot 路由栈与逐路由 saveable 状态；`YHostedDraggablePanel` 支持拖动。
- **插件页与受管页**：`YHostedPlugin` 的页面契约改为声明式 `YHostedPageSpec`（Java Builder：label/summary/value/action/switch/checkbox/choice/slider/progress/divider）与 `YHostedPagePlugin.pageSpec(Context)` / `onPageEvent(rowId, value)`；PageSpec 限制 sections（32）、每节/总行数（64/256）、subtitle 长度（500）与 options 数量（64），并要求跨 section 行 ID 唯一及 option label 非空。`YHostedPluginStore.plugin(id)` / `access(id)` 暴露已校验插件，并通过 `addListener`/`removeListener` 通知 install/start/stop/grant/uninstall/rollback 变更；`YHostedPluginCompose.kt` 提供 `YHostedPluginPage`、`YHostedPageSpecContent`，声明式页面的 `pageSpec` / `onPageEvent` 在串行化的 IO worker 上执行，避免阻塞主线程。复杂插件可实现 `YHostedComposePlugin` 直接渲染 Compose；该 composable 运行在宿主组合内，Compose 无法捕获插件组合异常，因此插件必须同签名可信且自行防御。受管页面协议见 [MANAGED_PAGES.md](MANAGED_PAGES.md)，Compose 渲染使用 `YManagedPageContent`（可选 `showTitle`）/ `YManagedPageDialog`（不重复显示标题）。
- **旧原生入口对照**：旧 `CommonDiagnosticPanel`、`CommonModuleUpdater`、`CommonSettingsPanel`、`CommonModuleEntry`、`CommonCatalogHost` 的通用能力已分别由上述 Compose 组件/控制器覆盖；原生 View 类仍保持删除状态。业务专属校验、持久化、权限与导航仍由接入方负责。

## WebView（`common-web`）

- `YWebView(url, ...)`：Compose 平台桥接，内部 `AndroidView` 只承载 `YWebViewHost`（WebView 本身），生命周期在 dispose 时释放。
- `YWebBrowserScreen(initialUrl, ...)`：Compose 地址栏、前进/后退、刷新、多标签条、进度条和标题栏，内容区通过 `key(activeId) { AndroidView(factory = { host }) }` 挂载当前标签的 `YWebViewHost`。
- `YWebBrowserState` / `rememberYWebBrowserState`：Compose 状态化的多标签控制器，持有每个标签的 `YWebViewHost`、转发监听并同步 `YWebTab` 状态；`YHostedBrowserChrome` 是浏览器界面的别名。
- `YWebBrowserModels.kt`：`YWebTab`、`YWebProfile`、`YWebProfileStore` 与 `YWebDownload.enqueue`。`common-web` 不再包含原生 `YWebBrowserView`/`YWebChromeView`。

## 从旧版迁移

1.0.0-rc.17 有意移除原生 View UI 和双栈对等层：`YHostedUi`、`YHostedViews`、`UiTheme`、`CommonUiComponents`、`CommonCatalogHost`、`CommonModuleUpdater`、`CommonDiagnosticPanel`、`CommonSystemBars`、`SharedNavigation`、原生 `YWebBrowserView`/`YWebChromeView` 等。1.0.0-rc.18 已在 Compose 单栈中补齐这些通用能力（见上节），不恢复原生 View 类；YPlugs/YPlugins/Xhongguo 等接入方继续使用各自旧的 YCommon pin，待 YCommon 稳定后再按 Compose 组件重新接入。

## 设计约束

- 不依赖宿主资源 ID，不创建独立 Activity/Window，不自动申请权限。
- 常规页面不强制添加系统栏 padding，由宿主负责（`YSafeScreen` 或宿主 Scaffold 的 content padding）；模态设置面板与全屏浮动面板会在内部应用 `safeDrawing`/`imePadding` 以避免系统栏与键盘遮挡。
- 组件只负责展示、输入和交互状态；校验、持久化、权限与业务策略仍由接入方负责。
- 文案复用 `common-ui` 的 10 个语言目录 `yc_hosted_*` 资源（默认英文，含简繁中文、日、韩、德、法、西、葡、俄）。
