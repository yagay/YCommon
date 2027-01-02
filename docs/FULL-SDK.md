# YCommon 1.x 通用 SDK 接入

仅维护公共 SDK，插件以后独立重新接入。参见 [新版架构](SDK-V1.md) 和
[模块列表](../README.md)。Gradle 9.4.1/JDK 17/compileSdk 37/minSdk 29 为当前构建基线。

## Maven + BOM（推荐）

解压 CI 的 YCommon-sdk-maven.zip 到本地 Maven repository，在项目
settings 和 pluginManagement 添加该路径（不能静默使用不同版本）。
普通应用只需要：

    dependencies {
      implementation platform('com.yagay.ycommon:common-bom:1.0.0-rc.44')
      implementation 'com.yagay.ycommon:common-core'
      // 按需添加 common-services / common-web / common-ui / common-media 等。
    }

LSPosed 应用可额外选择 common-hook、common-hook-modern、common-dexkit；
Framework API 102 使用 compileOnly，规则实际作用、权限和生命周期由接入方提供。
不要为普通应用强制引入 JNI、LSPosed 或 Compose。

## 自动接入

参考 templates/managed-app，在 app Gradle 使用
id 'com.yagay.ycommon.android' version '1.0.0-rc.44'，项目声明：

    [project]
    id = "myplugin"
    profile = "hook-modern"

    [sdk]
    version = "1.0.0-rc.44"

可选 profile: minimal、standard、hook、hook-modern、automation、media、expo、host、files、sync、security、package、extended。
通过 [modules] 选择能力；hook-modern 与 dexkit 要求 hook，core 为基础。
app:ycommonDoctor 验证 resolved modules、版本一致性、Android SDK 与旧 source loader 冲突。
插件 Manifest 生成是可选的，未声明时独立运行，不默认寻找任何特定宿主。
如需要宿主，明确声明包名或 opt-in 自动发现；私有 IPC 仍需签名或相应授权验证。

## 源码与独立分支

templates/consumer/ycommon-runtime.gradle 只支持 1.x sourceLayout 2 的
精确 Git pin，直接加载 Core/Services 源码，不发布聚合 Hook AAR。
默认推荐 Maven。旧插件不会自动修改 pin；以后逐个迁移。

## 构建验证

    sh tests/run-common-tests.sh
    bash gradlew -p common-build publishSdk
    python3 common-build/check_sdk.py
    python3 common-build/check_modular_abi.py --baseline common-build/abi-v1-rc40
    python3 common-build/check_modular_abi.py --capture common-build/build/abi-candidate
    bash gradlew -p common-gradle check publishAllPublicationsToSdkLocalRepository

候选版本 API/ABI 不强制兼容 0.x；稳定版须审查实际产物的基线。

### Hosted-full contract
Use `profile = "hosted-full"` for YPlugs and the YPlugins compile-only SDK.
The profile includes all fourteen Android SDK modules including common-web, common-files, common-sync,
common-security, common-package and shared AndroidX, Compose, coroutines and Shizuku dependencies.
Disabling any module is a build error; optional modules remain opt-in for ordinary apps.
`ycommonExportHostedClasspath` exports the resolved runtime JARs with SHA-256,
module names and version. Payload compilers must use them as classpath, never
as program inputs to D8. The framework API remains compileOnly in the host.
Register `YHostedServices.module(context)` in the host and declare the hosted
accessibility/notification services if used. Android grants remain explicit.
These services are process-local; this does not by itself port business code
or provide arbitrary cross-process hook execution.

Hosted manifests built with the current SDK carry the signed minimum SDK
version. The host checks same major and a compatible minimum before loading.
The previous signed package is retained for explicit rollback. The host may
restore enabled plugins on a worker; repeated interrupted startup attempts
put the affected plugin in manual recovery. An interrupted start is evidence,
not proof of a crash; this does not detect arbitrary failures after startup.


## rc.40 应用接入层

- 新增应用级 `YTransferQueue`（Range 续传、分段并发、限速、headers、SHA-256 校验、自动重试、SAF 临时文件落盘、暂停/取消/重试、journal）与 `YForegroundTask`/`YForegroundTaskService`（dataSync/mediaPlayback/location/connectedDevice/mediaProjection/specialUse、进度通知、WakeLock）。
- `common-androidx`：`YWorkScheduler` 支持 periodic/flex、expedited、backoff、input Data、unique policy/tags/cancelAll 与 `foregroundInfo`；`YConfigStoreFlow` 轮询间隔可配置并运行在 `Dispatchers.IO`。
- 新增可选模块：
  - `common-files`：`YFileSystems` 统一文件抽象与本地/SAF/归档（ZIP/TAR/TAR.GZ/TAR.BZ2/TAR.XZ/7z/RAR）/Root/WebDAV/FTP/SFTP/SMB 适配器；`YStorageMigration`；`YStructuredBackup`（嵌套 JSON/NDJSON）；`YCsvCodec`；安全 `YXmlCodec`（禁用 DTD/外部实体）与 OPML/GPX/KML 辅助。
  - `common-sync`：`YSyncQueue` outbox（幂等 key、退避、冲突、journal）、`YSyncWorker`；`YReminder`/`YReminderScheduler`/`YReminderWorker`（一次性/重复/时区每日）。
  - `common-security`：平台 `YBiometricGate`、`YSecureWindow`、`YClipboardGuard`；`YAndroidSecretBox` 支持 auth-bound Keystore key。
  - `common-package`：`YAppCatalog`、`YApkVerifier`、`YPackageInstaller`/`YInstallStatusReceiver`、`YPrivilegeManager`（Root/Shizuku/None）。
- `common-media`：应用级 `YMediaTools`、`YMediaQueue`、`YMediaSleepTimer`、`YMediaAudioFocus`、Media3 `YMedia3Adapter`/`YMedia3Session`（Media3 1.11.1 仅 compileOnly）。
- `common-web`：`YWebRequestInterceptor`、`YWebContentBlocker`、`YWebSitePolicy`/`YWebSitePolicyStore`、`YWebViewHost.shouldInterceptRequest` 拦截链、站点权限/Cookie 策略与 `YWebDownload.enqueue(YTransferQueue, ...)`；仅 WebView 平台，不是 Chromium/headless 引擎。
- Hosted 修复：capability 并发按 plugin+code 串行化、OCR 能力（`ocr`）门控、OAuth 结构化错误、hosted store 逐项释放与 64MB target DEX 缓存、前台服务类型、pending `commit()` 与 TTL、`YModuleSettings`/`YBackupDocument`/`YAndroidStorage` 边界加固。
- 应用级门面与宿主运行时：`common-services` 提供 `YDeviceMonitor`、`YAccessibilityRuntime`、`YShizukuShell`、`YOAuthClient` / `YOAuthSecretStore`，以及 `YHostedCapabilityTransport` / `YHostedCapabilityClient` / `YHostedCapabilityBroker` 和 `hosted.host` 可选组件；`feature` 包提供 `YFeatureDescriptor`、`YFeatureHost`、`YFeature`、`YStandaloneFeatureHost` 壳契约；`common-hook-modern` 提供 `YModernModule`（libxposed API 102）独立模块脚手架。
- 接入方式、manifest 声明和边界说明见 [应用接入层](APP-INTEGRATION.md)。
- 当前候选 `1.0.0-rc.44`；ABI 保留已记录的 rc.40 基线 `common-build/abi-v1-rc40`，候选构建另行捕获。

## Hosted services 2.0

`YHostedServices` remains the single capability-gated entry point for hosted plugins. New
APIs are exposed through the same scoped instance returned by `YHostedServices.forPlugin`:

- Files/SAF: `YHostedDocumentTree` adds read/write/create/copy/move/stat; `files(tree)`
  returns `YHostedFileService` with SHA-256, hex/text preview, recursive search, ZIP
  list/extract/create and tree-local trash (`moveToTrash`, `restore`, `emptyTrash`).
- Transfers: `transfers()` returns `YHostedTransferQueue` with Range resume, pause/resume,
  cancel/retry, progress listeners and `YHostedFileService.downloadTo(...)` for SAF targets.
- Device: `device()` exposes app catalog/icons/launch intents, process list/kill background,
  clipboard read/write, network snapshot (transport/IP/DNS/SSID best effort), notification
  progress publishing, APK install intent/permission state. Each call is gated by
  `package_query`, `clipboard`, `network_state`, `post_notifications` or `install_packages`.
- Accessibility: `accessibility()` returns `YHostedAccessibilityBridge` with node snapshots,
  text/view-id search, click/setText/scroll actions, tap/swipe gestures and API 30+ screenshot.
  Node access requires the `accessibility` capability and a connected `YHostedAccessibilityService`.
- Privilege: `runShizuku(command, timeout, maxBytes)` runs only when Shizuku is installed and
  authorized; `runRoot`/`stopPackage` remain explicit root operations.
- Web/remote: `YHostedOAuth` provides PKCE, authorization URL, code exchange, refresh and device
  flow; `webdav(client, credentials)` returns `YHostedWebDav` (PROPFIND list, GET/PUT/MKCOL/
  DELETE/MOVE/COPY) and is gated by `internet`.
- Media: `common-media` adds `YHostedMediaTools` (decode/scale/crop/rotate/compress, MediaProjection
  one-shot capture, OCR engine registry and model download/checksum/delete helpers).

New hosted capabilities: `clipboard`, `accessibility`, `media_projection`, `post_notifications`,
`package_query`, `install_packages`, `network_state`, `host_events`. Hosts must declare the accessibility
service and request the corresponding Android runtime permissions explicitly; no permission is
requested automatically. `common-web` is an optional module for WebView hosts (Compose
`YWebBrowserScreen` / `YHostedBrowserChrome` + `YWebBrowserState`, platform `YWebViewHost`,
JS bridge, user scripts, profiles and download listener).


## rc.17 Compose 单一 UI 栈

- `common-compose` 成为唯一 UI 栈：`YCommonAppTheme` / `YCommonTheme`、`YCommonAppearance`、`YCommonUiTokens`、`YCommonTypography`、`YCommonShapes` 统一主题、token、尺寸/间距、图标（Compose `Canvas` + `PathParser`）、图片（`YHostedImage` + `YImageLoader.loadSync`）和全部页面/组件。
- `common-ui` 移除原生 View UI、Material/RecyclerView 依赖和主题/图标 Drawable 实现，只保留共享模型、外观偏好、`CommonIcons` 路径数据、`YImageLoader`/`YAppIconLoader`、目录/设置纯逻辑、`CommonDiagnosticExport` 与 `CommonModuleNotification`。
- `common-web` 移除原生 `YWebBrowserView` / `YWebChromeView` / `YHostedBrowserChrome` 视图类，改为 Compose `YWebBrowserScreen` / `YHostedBrowserChrome` + `YWebBrowserState`，仅 `YWebViewHost` 通过 `AndroidView` 挂载 WebView；`common-web` 依赖 `common-compose`。
- 移除 `YHostedUi`、`YHostedViews`、`UiTheme`、`CommonUiComponents`、`CommonCatalogHost`、`CommonModuleUpdater`、`CommonDiagnosticPanel` 等旧原生入口；`YCommonComposeParity.kt` 只保留纯 Compose 对话框/面板，日期/时间选择器改为 Compose 实现。
- 版本与 ABI 基线升级到 `1.0.0-rc.17` / `common-build/abi-v1-rc17`；其他接入方继续使用旧 pin，待 YCommon 稳定后按 Compose 重新接入。

## rc.28 恢复原有字体大小

- 恢复 rc.27 紧凑行中被误缩小的字体：列表标题恢复 `bodyLarge`，说明恢复 `bodyMedium`；仅保留 36–40 dp 紧凑行高、18 dp 紧凑单选/复选控件与收紧的留白。
- 版本与 ABI 基线：`1.0.0-rc.28` / `common-build/abi-v1-rc28`。

## rc.27 Common 列表与选择控件紧凑化

- 新增 `YCompactRadio` / `YCompactCheckbox`（18 dp），替换 Common 内的 Material3 单选/复选控件，去掉 48 dp 触控留白。
- 语言选择、外观设置（密度/主题/调色板/指标）、选择/多选对话框、文件选择器、应用选择器、设置目录、`YActionRow`、`YStatusLine`、`YSettingSwitch`、`YSettingAction`、`YHostedRichList` 与托管复选框行改用 36–40 dp 紧凑行。
- 默认 `RowHeight` 56→40 dp、`CompactRowHeight` 52→36 dp；外观设置行高范围 32–80 dp。
- 版本与 ABI 基线：`1.0.0-rc.27` / `common-build/abi-v1-rc27`。

## rc.26 Hosted Compose UI 修复

- `YSummary`、`YHostedMetricGrid`、`YHostedEvidenceView`、`YHostedJsonTreeView`、`YHostedLogView`、`YHostedLogcatView`、`YHostedDiffView` 补充卡片内边距，修复在 `YSection` 中贴边、被圆角裁剪与文字重叠。
- `YCompactSwitch` 收紧为 36×20 dp（滑块 14 dp），`YHostedSwitchRow` 最小行高收紧为 36 dp 并保持整行可点击；`YHostedPermissionCenter` 行内边距与选择对话框选项间距收紧。
- 版本与 ABI 基线：`1.0.0-rc.26` / `common-build/abi-v1-rc26`。

## rc.24 Hosted 目标进程 DEX 加载修复

- `YHostedTargetRuntime` 使用可写 `ByteBuffer.wrap(bytes)` 传入 `InMemoryDexClassLoader`，修复只读缓冲区触发 `ReadOnlyBufferException` 导致目标注册失败的问题。
- 版本与 ABI 基线：`1.0.0-rc.24` / `common-build/abi-v1-rc24`。

## rc.23 Hosted 目标注册诊断

- `YHostedTargetRuntime` 目标注册失败日志包含异常类型与截断后的异常消息。
- 版本与 ABI 基线：`1.0.0-rc.23` / `common-build/abi-v1-rc23`。

## rc.22 Hosted 目标配置键修复

- `YHostedTargetSpec` 配置键允许大小写字母、数字、点、连字符与下划线，修复 camelCase 目标配置导致 `YHostedHookService.publish()` 抛异常、规则与目标快照发布失败的问题；键数量、值长度限制保持不变。
- `YHostedHookService.publish()` 在框架 API/远程能力不满足或发布异常时写入 `YCommon.Hosted` 警告日志。
- 版本与 ABI 基线：`1.0.0-rc.22` / `common-build/abi-v1-rc22`。

## rc.21 Hosted 通知与界面事件增强

- `YHostedNotificationFeed.Entry` 新增副标题、摘要、操作标题、静音、前台服务、会话与进度字段；正文合并大文本、文本行、会话消息与基础正文，内容授权关闭或通知移除时保持脱敏。
- `YHostedAccessibilityService` 仅发布有界瞬态界面令牌（toast/dialog/popup/snackbar/heads_up/bubble/banner/system_ui/other_ui），按包名+类型去重，忽略普通点击、滚动与输入。
- 版本与 ABI 基线：`1.0.0-rc.21` / `common-build/abi-v1-rc21`。

## rc.20 Hosted 无障碍与作用域修复

- `YHostedAccessibilityService` 兼容应用/服务元数据与布尔/字符串值读取，读取失败回退 PackageManager；服务连接时保留 XML 事件类型，仅在启用事件发布时追加类型，不再清空 `eventTypes`。
- `YHostedHookService.desiredPackages()` 将 `android` / `system_server` 目标映射为 `system`，新增显式 `requestScope(Collection<String>)` 请求（校验、去重、上限 256）。
- 版本与 ABI 基线：`1.0.0-rc.20` / `common-build/abi-v1-rc20`。

## rc.19 Hosted 接口补全

- `YHostedServices` 的插件作用域现在委托宿主打开系统权限设置页、显式探测 Root 与请求 Shizuku 授权，并新增 `openSettings(Context, capability)` 辅助入口；这些操作仍受插件能力授权约束。
- `YHostedTargetContext` 新增目标进程 `Context` / 系统服务访问、`Call.proceedWith(receiver, args)` 接收者替换，以及签名原生库 `nativeLibrary(name)` / `loadLibrary(name)`。
- `YHostedTargetPayload`、`YHostedPluginStore`、`YHostedHookService` 与 `YHostedTargetRuntime` 支持把已签名插件 `lib/arm64-v8a/*.so` 随目标负载传输到目标进程，逐个校验 SHA-256 并写入目标可读目录；目标类加载器优先使用该目录作为库搜索路径。
- 版本与 ABI 基线：`1.0.0-rc.19` / `common-build/abi-v1-rc19`。

## rc.18 Compose 对等完善

- `common-ui` 新增无 View 控制器：`YCommonModuleUpdater`（发布清单/摘要与签名校验、6 小时自动检查、下载/取消、未知来源设置与 FileProvider 安装器）、`YCommonModuleEntry`（通知快捷入口、权限转发、启停/重启确认、launcher alias）、`YCommonPanelPreferences`（面板高度/模式/遮罩/拖动策略）及 `com.yagay.common.settings.YCommonSettingsCatalog`（设置描述、搜索、分类/分节）。
- `common-compose` 新增 `YCommonDiagnosticScreen`/`YCommonDiagnosticDialog`、`rememberYCommonModuleUpdater`/`YCommonUpdateScreen`/`YCommonUpdateDialog`、`YCommonSettingsPanel`/`YCommonPanelState`、`YCommonModuleEntryScreen`、`YCommonSettingsScreen`、`YCommonPaletteDialog`/`YCommonCustomColorDialog`、Compose 原语（pill/button/iconButton/divider/switch/choice/anchorMenu/floatingPanel/accordion）与 `YHostedNavigatorState`/`YHostedNavigator`。
- 外观增强：`YCommonAppearance` 增加 `fontScalePercent`、三档 `densityLevel` 与 9 项布局尺寸；`YCommonTheme`/`YCommonAppTheme` 注入 `YCommonMetrics`、缩放字体和动态形状；`YAppearanceSettings` 暴露密度/字号/布局尺寸编辑；`YAppearancePreferences` 增加尺寸/字号/密度设置、`reset`、`exportJson`、`importJson`（严格校验，失败保留原偏好）。
- 插件/受管页：`YHostedPlugin` 改为声明式 `YHostedPageSpec` + `YHostedPagePlugin` 事件，提供 `YHostedPluginCompose`；新增 `YManagedPage`/`YCapabilityProtocol`/`YCapabilityGrantPolicy`/`YCapabilityRoutePlan` 与 `YManagedPageProvider`/`YManagedPageWire`/`YManagedPageGrant`/`YManagedPageCompose`；Gradle `plugin.launcherIcons` 生成桌面图标并拒绝手动 launcher 冲突。
- 版本与 ABI 基线：`1.0.0-rc.18` / `common-build/abi-v1-rc18`；新增 UI 与 Compose 单元测试，静态契约脚本同步到新组件。

## rc.16 安全默认值与宿主责任

### Capability 矩阵

| Capability | 门控行为 | 宿主/插件注意 |
| --- | --- | --- |
| `documents` | `openTree` / `requestTree` / `files` 需要授权；SAF 仅允许用户持久授权的 tree | 文件操作在宿主 UID 执行；新增/删除/回收站仍需用户确认 |
| `internet` | `http`、`streamingHttp`、`webdav`、`transfers` 以及每个传输队列的 gate | 撤销后运行中的传输会中断，新请求被拒绝 |
| `host_events` | `events()` 需要显式授权 `host_events`；通知订阅仍需 `notification_listener` | 事件只含包名/类型等元数据，不含通知正文；插件通过自有事件总线桥接宿主事件 |
| `accessibility` | 节点/动作/手势/截图还需宿主显式开启节点访问 | 宿主 manifest 需声明 `com.yagay.common.hosted.ACCESSIBILITY_NODE_ACCESS=true`；如需事件发布再声明 `com.yagay.common.hosted.ACCESSIBILITY_EVENTS=true`；服务 XML 需 `canTakeScreenshot` |
| `media_projection` | `YHostedMediaTools.captureScreen` 使用宿主授权结果 | Android 14+ 必须由宿主先启动 `mediaProjection` 类型前台服务，使用带 `Runnable startForegroundService` 的重载；回调自动注册/注销 |
| `clipboard` | `readClipboard` / `writeClipboard` | Android 10+ 后台读取受系统限制 |
| `package_query` / `install_packages` | 应用/进程/图标、安装 Intent | 进程列表与 `killBackgroundProcess` 在现代 Android 通常只覆盖自身/受限；SSID 需定位权限；更广能力需 Shizuku/Root 扩展 |
| `network_state` | `network()` 优先使用 `NetworkCapabilities.getTransportInfo()` | 无定位权限时 SSID 为空 |
| `post_notifications` | 通知进度发布与设置页 | Android 13+ 需运行时通知权限 |
| `ocr` | `ocrEngine()` 需要显式授予 `ocr` | 宿主提供 `YHostedOcrEngine` 实现；插件不能自行创建宿主 OCR 引擎 |
| `overlay` / `root` / `shizuku` / `background_work` / `target_process` | 对应宿主操作 | 能力授予/撤销会重启插件，避免缓存旧权限；`target_process` 不触发重启 |

### WebView 安全默认值

- `YWebViewConfig.mixedContent` 默认 `MIXED_CONTENT_NEVER_ALLOW`；`allowFileAccess=false`；`javaBridge=false`（仅在 `javaBridge && javaScript` 时注入 `bridgeName`，默认 `YCommonBridge`）。
- 非 `http/https/about` 链接不会自动 `ACTION_VIEW`；仅当 `YWebViewListener.onExternalScheme(url)` 返回 true 表示宿主已自行处理，其余一律拦截。`file` 仅在允许文件访问时由 WebView 内部处理。
- `incognito` / `clearDataOnClose` 会在关闭标签时清理缓存、Cookie、WebStorage 和表单数据；也可调用 `YWebViewHost.clearBrowsingData()` 或 `YWebProfileStore.clearData(context)`。
- Android WebView 在同一进程共享 Cookie/WebStorage，因此 named profile 是偏好预设而非强隔离；需要强隔离时宿主应使用独立进程。
- Compose `YWebBrowserScreen` / `YHostedBrowserChrome` 提供地址栏、标签切换/关闭条和进度显示，`searchUrlTemplate` 可配置地址栏搜索模板（含 `%s`）；`YWebBrowserState` 管理多标签与每个标签的 `YWebViewHost`。原生 `YWebBrowserView` / `YWebChromeView` 已在 rc.17 移除。

### 传输队列与文件

- `YHostedTransferQueue` 支持取消活动 `Call`/`ResponseBody` 以中断阻塞读，`onFinished` 回调用于清理临时文件；可选 TSV journal 在宿主 files 目录恢复任务（运行中恢复为 QUEUED）。
- 插件作用域的 `transfers()` 拥有独立队列并持续检查 `internet` 能力；撤销能力会停止/重启插件并关闭队列。
- `createZip` 直接写入 SAF 文档流，不再整包缓存在内存；`openWrite(append=true)` 对不支持 `wa` 的 provider 回退为读取旧内容后写回。
