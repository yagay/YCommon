# Hosted UI 组件层

`com.yagay.common.hosted.YHostedUi` 是 hosted 插件页面的统一入口。它复用宿主 `UiTheme`、`CommonUiComponents`、图标和外观偏好，不创建独立 Activity，也不添加系统栏 padding；窗口 insets 仍由宿主 Activity 负责。

旧的 `com.yagay.common.YHostedViews` 保留为 `YHostedUi` 的薄别名，新页面应直接使用 `YHostedUi` 和 `com.yagay.common.hosted` 下的组件类。

## 页面结构

```kotlin
val ui = YHostedUi(context)
val scaffold = ui.scaffold(
    title = "任务",
    subtitle = "12 个任务",
    back = { navigator.pop() },
    actions = listOf(YHostedAction("刷新", icon = "refresh", onClick = Runnable { reload() }))
)
scaffold.setContent(ui.scroll(ui.page()))
```

- `scaffold(...)`：标题、副标题、返回按钮、操作按钮、banner、busy 进度条和加权 body。
- `toolbar(...)`：只要工具栏时使用。
- `page()` / `scroll(...)` / `card(parent)` / `section(parent, title)`：与原有页面和卡片间距一致。
- `pager(labels, pages, initialIndex, onChange)`：横向滚动分段页签，一次只显示一页。
- `lazyPager(labels, factories, ...)`：首次选中时才创建页面，适合重页面。
- `segmented(labels, selected, onSelect)`：单行分段筛选器，可独立使用。
- `navigator()`：页面栈；`push(title, content)` 自动生成带返回按钮的 scaffold，`pop()` / `onBackPressed()` 供宿主返回键调用（实现 `YHostedBackHandler`）。

## 设置与操作行

```kotlin
val card = ui.card(page)
val switch = ui.switchRow(card, "启用", checked = true) { value -> save(value) }
val action = ui.actionRow(card, "选择文件夹", "当前：未选择", "folder", "打开") { pick() }
val value = ui.valueRow(card, "版本", "2.0.5", tone = YHostedTone.SUCCESS)
val slider = ui.sliderRow(card, "不透明度", "40%–100%", 40, 100, 10, 80) { percent -> save(percent) }
val choice = ui.choiceRow(card, "排序", "任务列表顺序", listOf("名称", "时间", "大小"), 0) { index -> save(index) }
```

行对象提供 `setValue`、`setSummary`、`setRowEnabled`、`setChecked` 等方法，不需要重建卡片。

## 富列表

```kotlin
val list = ui.richList()
list.setEmptyText("暂无记录")
list.setItems(items.map {
    YHostedListItem.of(it.title)
        .summary(it.summary)
        .value(it.value)
        .badge(it.status, YHostedTone.SUCCESS)
        .icon("check")
        .chevron()
        .build()
})
list.setOnItemClick { position -> open(items[position]) }
list.setOnItemLongClick { position -> delete(items[position]); true }
```

`YHostedList` 自带空状态、分隔线、图标、徽标、右侧值和箭头；底层 `listView` 仍可访问。

## 状态、提示与反馈

- `ui.stateHost()`：`setContent(view)`、`showLoading(text)`、`showEmpty(title, summary, actionLabel, action)`、`showError(title, summary, retryLabel, retry)`。
- `ui.loadingView(text)` / `ui.emptyView(...)` / `ui.errorView(...)`：独立状态视图。
- `ui.banner(parent, text, tone, actionLabel, action)`：语义色提示条。
- `scaffold.showBanner(...)` / `scaffold.clearBanner()`：页面顶部提示条。
- `ui.toast(text)`：宿主进程内短提示。

## 数据展示

- `ui.metricGrid(parent, metrics, columns)`：两列/多列指标卡，窄屏和大字体自动单列。
- `ui.sparkline(values, maxValue)`：原生折线/面积趋势图。
- `ui.logView(text, maxHeightDp)`：等宽、可选中、可自动滚到底部的日志/代码/十六进制视图。
- `ui.progressRow(parent, title, value, max, showPercent)`：带标题和百分比的进度行。
- `YHostedFormat.humanBytes` / `humanDuration` / `percent` / `hexDump`：通用格式化。

## 对话框与表单

- `ui.confirm(title, message, onConfirm)` 或带确认/取消文案和 danger 色的重载。
- `ui.prompt(title, initial, hint, onSave)` / `ui.promptValidated(...)`：输入框与校验，校验失败保持打开并显示错误。
- `ui.choose(title, labels, selected, onSelect)`：单选列表。
- `ui.multiChoose(title, labels, selected, onDone)`：多选列表。
- `ui.searchChoose(title, labels, hint, onSelect)`：带搜索框的选择器。
- `ui.form(title).addField(...).show { values -> ... }`：多字段表单，支持多行、数字和密码输入，校验失败时保持打开。

## 主题与语义色

`YHostedTone` 提供 `NEUTRAL / ACCENT / SUCCESS / WARNING / DANGER / INFO`。`ui.toneColor(tone)`、`ui.statusPill(text, tone)` 以及行/徽标/提示/指标组件统一使用同一语义色。

## 本地化

`common-ui` 提供 10 个语言目录的 `yc_hosted_*` 字符串资源（默认英文，含简繁中文、日、韩、德、法、西、葡、俄），用于返回、重试、确认、取消、保存、搜索、空状态、无数据和趋势图的无障碍描述。调用方可以传入自己的文案覆盖默认值；Compose 组件使用同一套资源。

## Compose 组件

`common-compose` 提供与 native hosted 页面配套的 Compose 组件，复用 `com.yagay.common.hosted` 的模型、`YHostedTone` 和 `common-ui` 的 `yc_hosted_*` 资源：

- 页面与状态：`YHostedScaffold`、`YHostedPager`、`YHostedStateHost`、`YHostedLoadingState`、`YHostedErrorState`、`YHostedEmptyState`、`YHostedBanner`。
- 行与选择：`YHostedSwitchRow`、`YHostedActionRow`、`YHostedValueRow`、`YHostedKeyValueRow`、`YHostedSliderRow`、`YHostedChoiceRow`、`YHostedChoiceDialog`、`YHostedMultiChoiceDialog`。
- 数据展示：`YHostedMetricGrid`、`YHostedSparkline`、`YHostedLogView`、`YHostedProgressRow`、`YHostedSegmented`、`YHostedRichList`。
- 对话框与表单：`YHostedConfirmDialog`、`YHostedPromptDialog`、`YHostedFormDialog`。

Compose 侧不持有页面栈；导航与返回键由宿主的 Compose 导航或 `BackHandler` 负责，页面内部可用 `YHostedScaffold(onBack = ...)`。

## 设计约束

- 不依赖宿主资源 ID，不创建独立 Activity/Window，不自动申请权限。
- 不添加系统栏 padding；宿主负责 insets。
- 组件只负责展示、输入和交互状态；校验、持久化、权限与业务策略仍由插件负责。
- 行和列表通过回调报告变化，避免在组件内部隐式写配置。

## Hosted UI 2.0

`YHostedUi` 现在提供面向完整产品页面的第二层组件，全部复用同一主题、语义色与 10 语言 `yc_hosted_*` 资源：

- 导航与布局：`tabStrip`、`navigationShell`（窄屏底部栏/宽屏 Rail 自适应）、`splitLayout`（列表-详情双栏折叠）、`pageStack`（保留页面状态的页面栈）、`drawer`。
- 浮层：`sheet`、`actionSheet`、`anchorMenu`、`floatingPanel`、`resultPanel`、`draggablePanel`。
- 列表与网格：`richGrid`（多列媒体卡片、选择模式、全选/反选/批量栏、拖拽排序、滑动操作、加载更多）、`searchBar`（搜索 + 筛选 Chip + 排序）、`selectionBar`、`sectionedList`、`accordionList`。
- 图片：`imageView`、`YImageLoader`（内存/磁盘缓存、占位、淡入）、`YAppIconLoader`、`previewImage`（缩放预览）、`cropView`（裁剪选区）。
- 选择器与表单：`datePicker`、`timePicker`、`dateRangePicker`、`colorPicker`、`captureKey`、`appPicker`、`componentPicker`、`multiPicker`、`schemaForm`、`codeEditor`。
- 数据与诊断：`lineChart`、`barChart`、`gauge`、`logcatView`、`jsonTree`、`evidenceView`、`diffView`、`permissionCenter`。
- 产品模板：`fileExplorer`、`downloadCenter`、`diagnosticCenter`、`backupWizard`、`updateCenter`、`credentialsEditor`；WebView 浏览器 chrome 见 `common-web` 的 `YWebChromeView` / `YHostedBrowserChrome`。

Compose 对等组件位于 `common-compose` 的 `YHostedComposeV2.kt` 与 `YCommonComposeParity.kt`，覆盖同样的导航、弹层、网格、图表、选择器、表单、权限中心和产品模板，以及 `CommonCatalogHost` / `CommonDetailDialogs` / `CommonSettingsEditors` / `CommonAppearance` / `CommonModuleUpdater` / `CommonDiagnosticPanel` / `Backup` 的 Compose 入口。


## rc.16 优化说明

- 10 个语言目录的 `yc_hosted_*` 资源新增 24 个通用文案（文件夹、Logcat、服务器/凭据字段、校验提示、全部/清除、日期/时间/颜色/应用选择、检查/安装/恢复等），原生与 Compose 组件统一复用。
- 原生组件修复：logcat 单次过滤、JSON 树真实折叠、证据项按 tone 着色、差异视图仅显示变更、下载中心单行更新、BottomSheet 高度通过 `BottomSheetBehavior` 控制、按键捕获改用 `dispatchKeyEvent`；`YImageLoader` 增加 128MB 磁盘配额/30 天淘汰、同 URL 去重和按 View 尺寸采样。
- Compose 对等组件：富网格改用 `LazyVerticalGrid` 并支持长按回调；JSON 树递归折叠；文件浏览器增加搜索、多选和重命名/删除/新建/上传回调；schema 表单支持 DATE/TIME/COLOR；图表显示 labels；logcat 用 `remember` 缓存过滤结果；诊断中心可附加证据列表。
- WebView 标签页与 Profile 清理语义见 `docs/FULL-SDK.md` 的「rc.16 安全默认值与宿主责任」。
