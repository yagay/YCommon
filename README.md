# YCommon 1.0.0-rc.46

独立 Android / LSPosed SDK，按需引入公共能力。YCommon 不依赖 YSuite
或其他业务插件，不依赖维护一个应用包名清单；宿主、规则、权限和实际操作由接入方明确提供。

**1.x 是新的接入架构。** 旧版聚合 Hook AAR、旧源码镜像与 0.x ABI 保证退出新版构建。
原有插件保留其旧 pin，直到各自完成全新的接入。现在不自动更新任何其他仓库。

## rc.46 版本化配置与统一 SDK 接入合同

YConfigStore 和 YAndroidConfig 增加独立版本化 journal、Schema 迁移链、预览、
一次提交、代际隔离、精确备份回滚与版本化 replica；旧格式入口不变。
Gradle 插件和迁移审计读取同一 SDK 模块合同，Doctor 验证真实编译及运行时 classpath，
拒绝 libxposed 框架误打包与 SDK 模块版本漂移。迁移工具生成只读描述符建议。

## rc.45 合同缓存与后台竞态修复候选

DexRoleDiscovery 复用有界指纹缓存，按 APK、后端、scope、合同 revision 和角色策略隔离；
每次命中仍验证完整结构关系及运行时方法，失效/强制歧义结果不保留旧组。
重复 GAIN 和重复前台快照不再撤销刚取得的过渡令牌；真焦点丢失、真实回前台和显式取消仍立即撤销。

## rc.44 多角色发现、树清理、播放保护及配置导入候选

- DexCore 共享 APK 扫描会话，DexRoleResolver 有界联合评分、关联验证及整组反射验证；不可在多解、超限或未加载时猜测安装；API 102 直接接收角色动作表，一成员熔断整组停用。
- CommonTreeCleanup 对不可变宿主模型计算整棵树清理计划，保留未知和保护分支，验证清空容器及重建类型。
- PlaybackProtection 与 MediaSessionCoordinator 联动：只拦截持有有效前置过渡令牌的已验证生命周期暂停；支持跨线程票据、用户/焦点/会话代更新和热停用。
- YConfigStore 提供显式键映射、类型预检、脱敏预览和 CAS 一次性旧配置导入；不读取或删除业务数据。
- 接入示例与安全边界见 [安全接入指南](docs/SAFE-HOOK-INTEGRATION.md)。

## rc.43 扫描预算与配置投递候选

DexCore/YDexEngine 支持可设置 worker 扫描时间预算，JNI 超时结果不会授权新 Hook；
YConfigDelivery 支持同一持久 revision 的显式重试与独立尝试身份，过期确认被拒绝。
旧只读/版本回调依然受支持，但不能与带尝试身份的回调混用。

## rc.42 动态合同组与接入审计候选

新增有界黑白名单选择计划、整个合同组验证后才开放逻辑 Hook、失败时逆序撤销并保留不确定租约；
迁移工具检查 SDK 版本与 API 102/模块组合，修正 hosted-full 模块建议。
历史 CRLF 行尾规范化以通过严格制品来源门禁，保留历史 ABI 内容与门禁。

## rc.41 安全接入候选

修复精简构建与 Compose smoke 模块图冲突，明确受限文件系统虚拟路径/真实 URI 语义；
动态合同增加延迟验证及歧义诊断、可重试的关闭失败；新增类型安全的 HookMutation 合同，
生成代隔离的功能证据以及媒体焦点恢复保护。旧消费方不会被自动升级。
完整 CI 和真机证据仍是发布门禁。详见 [安全接入指南](docs/SAFE-HOOK-INTEGRATION.md)。

## 应用接入层补齐（rc.40）

rc.40 不改业务项目，只补齐 YCommon 的应用级接入层，方便普通 App、独立模块和插件共用同一套配置/备份/日志/状态/权限原语：

- **应用级设置绑定**：`YModuleSettings` + `YSettingsStorage` + `SharedPreferencesSettingsStorage` 把 `CommonSettingSchema`、类型解析、保存/重试、重置、批量操作、备份/恢复和 `YCommonSettingsScreen` 串起来；Compose 侧新增 `YCommonSettingsHost` 直接连接控制器和设置页。
- **文档级备份**：`YBackupDocument` / `YBackupCodec` 提供带 format/owner/schema/version/checksum 的 JSON envelope、allowlist、类型校验、版本迁移、预览和篡改检测；`YAndroidStorage.writeUtf8` / `readUtf8` 提供有界 SAF 文本读写。大型二进制/数据库仍使用 `BackupCoordinator`。
- **应用级日志与功能状态**：`YDiagnosticLog` 提供不依赖 hook 模块的结构化滚动日志、快照、ZIP 导出、清理和崩溃捕获；`YFeatureRegistry` 提供统一的 feature 状态/调用计数/错误计数与诊断输出，供概览页和诊断页共用。
- **Root 执行器**：`YRootShell` 提供安全 `su` 路径校验、超时/输出上限、串行执行和可注入 Runner；`CommonRootCommand` 新增安全二进制重载，普通 App 与诊断模块不再各写一套 `su` 封装。
- **应用级门面**：`YDeviceMonitor`、`YAccessibilityRuntime`、`YShizukuShell`、`YOAuthClient` 与基于 Android Keystore 的 `YOAuthSecretStore`，让普通 App 不依赖 hosted 插件权限即可使用设备/无障碍/Shizuku/OAuth 原语。
- **Hosted 宿主运行时**：`YHostedCapabilityTransport` / `YHostedCapabilityClient` / `YHostedCapabilityBroker` 统一宿主特权能力桥接；`hosted.host` 包提供可选的通用 action/system receiver、JobService、前台服务与分享捕获 Activity，由宿主在 manifest 按需声明。
- **Feature 壳与 Hook 脚手架**：`YFeatureDescriptor` / `YFeatureHost` / `YFeature` / `YStandaloneFeatureHost` 统一应用 feature 边界；`common-hook-modern` 新增 `YModernModule`（libxposed API 102），内置模块生命周期、目标过滤、Hook 分派与 feature 注册。
- **迁移报告**：新增只读工具 `tools/ycommon_migrate.py`，扫描旧 source loader/lock、compileSdk/minSdk、Compose/libxposed/hosted 使用情况，输出 1.x profile/module 建议和迁移阻断项，不修改目标项目。详见 [应用接入层](docs/APP-INTEGRATION.md)。

本轮 rc.40 继续补齐普通 App 的应用级基础能力，不改变业务仓库：

- **传输与前台任务**：`YTransferQueue` 支持 Range 续传、分段并发、限速、自定义 headers、SHA-256 校验、自动重试退避、SAF 落盘、暂停/取消/重试与 journal；`YForegroundTaskService` 提供可配置类型的通用前台任务通知；`YWorkScheduler` 增加周期/弹性/expedited/backoff/Data/tags/foregroundInfo；`YConfigStoreFlow` 改为可配置轮询并运行在 IO。
- **文件、备份与迁移**：新增可选模块 `common-files`（`YFileSystems`/`YLocalFileSystem`/`YSafFileSystem`/`YArchiveFileSystem`（ZIP/TAR/TAR.GZ/TAR.BZ2/TAR.XZ/7z/RAR）/`YRootFileSystem` 与 WebDAV/FTP/SFTP/SMB 适配器、`YStorageMigration`、`YStructuredBackup`、`YCsvCodec`、安全 `YXmlCodec` 与 OPML/GPX/KML）。
- **同步与提醒**：新增 `common-sync`，提供持久化 outbox `YSyncQueue`、`YSyncWorker` 以及支持重复/时区每日的 `YReminderScheduler`/`YReminderWorker`。
- **安全与包管理**：新增 `common-security`（`YBiometricGate`/`YSecureWindow`/`YClipboardGuard`、auth-bound `YAndroidSecretBox`）与 `common-package`（`YAppCatalog`/`YApkVerifier`/`YPackageInstaller`/`YPrivilegeManager`）。
- **媒体与 Web**：`common-media` 提供应用级 `YMediaTools`、队列/章节、睡眠定时、音频焦点与 Media3 适配（Media3 compileOnly）；`common-web` 增加请求拦截、内容过滤、站点权限/Cookie 策略与通用下载入队。
- **Hosted 修复**：capability 并发 per-code 串行化、OCR 能力门控、结构化 OAuth 错误、hosted 清理/缓存上限、前台服务类型与 pending commit/TTL；`YModuleSettings`/`YBackupDocument`/`YAndroidStorage` 边界加固。
- **稳定性加固**：修复 Web 下载类型转换与目录/文件名校验、WebView 站点策略恢复；文件系统根目录约束与迁移原子替换；传输队列客户端释放、断网重试、原子 journal 与回调移出锁；OAuth 响应体上限；同步队列持久化失败回滚；Hosted capability 复合键与锁条带、插件存储锁外通知；Compose 大文件拆分与 SDK 依赖元数据集中校验。

## Hosted Compose UI 修复（rc.28）

rc.28 恢复原有字体大小（标题 `bodyLarge`、说明 `bodyMedium`），不再通过缩小字体换取紧凑感；仅保留行高、控件尺寸与留白收紧。

rc.27 将紧凑化扩展到整个 Common：语言/主题/密度/调色板/指标设置行、选择与多选对话框、文件与应用选择器、设置目录和托管列表统一改用紧凑行与 18 dp 的 `YCompactRadio`/`YCompactCheckbox`；默认列表行高降为 40 dp（紧凑 36 dp）。

rc.26 修复 hosted 页面常见的布局问题：`YSummary`、指标网格、证据卡片、JSON 树、日志与差异视图在 `YSection` 卡片内拥有正确的内边距，不再贴边或被圆角裁剪；证据卡片改用紧凑状态点；紧凑开关 `YCompactSwitch` 从 42×24 dp 进一步收紧为 36×20 dp，`YHostedSwitchRow` 最小行高收紧到 36 dp 并保持整行可点击，行与选项间距明显减小。

## Hosted 目标进程 DEX 加载修复（rc.24）

rc.24 修复 hosted 目标进程加载内存 DEX 时的 `ReadOnlyBufferException`：`InMemoryDexClassLoader` 对非直接缓冲区会调用 `ByteBuffer.array()`，因此改为传入可写堆缓冲区；目标进程注册与 Hook 回调恢复正常。

## Hosted 目标注册诊断（rc.23）

rc.23 在 `YHostedTargetRuntime` 目标注册失败时记录异常类型与截断后的消息，便于定位目标 DEX 加载、入口实例化或 Hook 注册问题；`YHostedTargetSpec` 目标配置键修复保持不变。

## Hosted 目标配置键修复（rc.22）

rc.22 放宽 `YHostedTargetSpec` 目标配置键校验，允许 camelCase 等大小写键名（如 `hideClipboardOverlay`、`localOnly`、`allowMetered`），同时保留键数量、键字符集和值长度限制；修复 `YHostedHookService.publish()` 因目标配置校验异常而整体发布失败、LSPosed 远程快照为空的问题。发布失败时会在 `YCommon.Hosted` 日志中记录原因。

## Hosted 通知与界面事件增强（rc.21）

rc.21 扩展 hosted 通知订阅：`YHostedNotificationFeed.Entry` 增加副标题、摘要、操作标题、静音、前台服务、会话、进度等字段，正文合并大文本、文本行与会话消息（仍受插件内容授权控制）。`YHostedAccessibilityService` 只在识别到 Toast、Snackbar、Dialog、Popup、Bubble、Banner、Heads-up 或 SystemUI 瞬态界面时发布有界事件令牌，忽略普通点击/滚动/输入，并按包名与类型去重，供 YNotify 等插件记录界面事件历史。

## Hosted 无障碍与作用域修复（rc.20）

rc.20 修复 hosted 无障碍服务：兼容应用/服务元数据与布尔/字符串值读取，保留服务 XML 声明的事件类型，仅在启用事件发布时追加类型，避免 `eventTypes` 被清空导致节点访问被误判为未开启。`YHostedHookService` 新增显式 `requestScope(Collection<String>)`，并把 `android/system_server` 目标映射为 LSPosed 的 `system` 作用域，推荐作用域与动态请求都覆盖 system_server。

## Hosted 接口补全（rc.19）

rc.19 补全插件与目标进程接口：`YHostedServices` 在插件作用域内委托宿主打开权限设置页、探测 Root 与请求 Shizuku；`YHostedTargetContext` 提供目标 `Context`/系统服务、Hook 接收者替换与签名原生库加载；目标负载可从已签名插件的 `lib/arm64-v8a` 传输 `.so` 并校验摘要。

## Compose 单一 UI 栈（rc.17 起，rc.18 对等完善）

YCommon 已移除原生 View UI，统一由 `common-compose` 提供主题、token、尺寸/间距、图标、图片加载和通用组件；`common-ui` 只保留与 View 无关的共享模型、外观偏好、图标路径、图片缓存、目录/设置逻辑、更新/入口控制器及导出/通知工具。`common-web` 的浏览器界面也改为 Compose + `YWebViewHost` 平台桥接。旧接入方（YPlugs、YPlugins、Xhongguo 等）继续使用各自旧 pin，待 YCommon 稳定后再按 Compose 重新接入。

rc.18 把旧原生实现中的通用能力补齐到 Compose 单栈：诊断日志页/导出、模块更新校验与安装器、可拖动设置面板、模块通知入口、完整外观尺寸/字号/密度编辑、设置目录与设置页、Compose 原语/手风琴/调色板编辑/路由栈，以及 `YHostedPageSpec` 声明式插件页和受管页/能力协议 Compose 渲染。详细组件见 [Compose UI 组件层](docs/HOSTED-UI.md) 与 [受管页面](docs/MANAGED_PAGES.md)。

## SDK 模块

| 模块 | 用途 | YCommon 依赖 |
|---|---|---|
| common-core | 运行时、配置、多进程、手势、语言、诊断、服务、通用生命周期 | 无 |
| common-ui | 共享模型、外观偏好、图标路径、图片缓存、目录/设置逻辑、通知与导出（无 View UI） | 无 |
| common-hook | Hook 共享分派、验证、修复、YDexEngine、YLogEngine | core |
| common-hook-modern | LSPosed API 102 类型化适配 | hook |
| common-dexkit | DexKit 2.3 类型化适配 | hook |
| common-services | 权限协调、任务、网络、备份、缓存、文件/下载/设备/无障碍/Shizuku/OAuth/WebDAV | core |
| common-web | Compose 浏览器界面、WebView 平台宿主、标签状态、JS 桥、下载监听、Profile | core、ui、services、compose |
| common-media | 播放状态与媒体通用逻辑、应用级媒体工具/Media3 适配（compileOnly） | core |
| common-files | 统一文件系统适配（本地/SAF/归档/Root/远程）、迁移、结构化备份、CSV/XML/OPML/GPX/KML | core、services |
| common-sync | 持久化 outbox 同步队列、WorkManager worker、提醒调度 | core、services、androidx |
| common-security | 生物识别门禁、FLAG_SECURE、剪贴板保护 | core、services |
| common-package | 应用目录、APK 校验、PackageInstaller、Root/Shizuku 门面 | core、services |
| common-androidx | AndroidX DataStore、WorkManager、Room 适配 | core |
| common-compose | Compose 单一 UI 栈：主题、token、尺寸/间距、图标、图片、页面与组件 | core + ui |
| common-bom | 版本对齐，不自动加载库 | 无 |
| common-gradle | 声明式接入与 Doctor 检查 | build-only |

## 新项目接入

使用 CI 生成的 Maven distribution；推荐 [完整 SDK 接入指南](docs/FULL-SDK.md)、
[1.x 架构与验证](docs/SDK-V1.md)、[Compose UI 组件层](docs/HOSTED-UI.md)。无需安装 YSuite。

    dependencies {
        implementation platform('com.yagay.ycommon:common-bom:1.0.0-rc.40')
        implementation 'com.yagay.ycommon:common-core'
        // 按需添加 common-services / common-ui / common-compose / common-hook 等
    }

普通 App 不引入 Hook 或 DexKit；LSPosed 插件可选择 hook-modern profile，
使用 common-hook-modern、common-dexkit 与现有 YDexEngine。
Framework 为 compileOnly，真实 Hook 安装与权限仍由用户授权的接入方负责。

## 开发验证

Requires JDK 17, Android SDK API 37, Gradle wrapper. minSdk 29.

    sh tests/run-common-tests.sh
    bash gradlew -p common-build publishSdk
    python3 common-build/check_sdk.py
    python3 common-build/check_modular_abi.py --baseline common-build/abi-v1-rc40
    python3 common-build/check_modular_abi.py --capture common-build/build/abi-candidate
    bash gradlew -p common-gradle check publishAllPublicationsToSdkLocalRepository
    # On clean committed source:
    python3 common-build/aar_manifest.py write
    python3 common-build/aar_manifest.py verify

CI also builds managed/minimal/full SDK sample apps and runs API 29/35 emulator checks.
Candidate ABI/resource manifests describe actual built artifacts, not a guarantee of 0.x ABI compatibility.
Stable 1.0 requires reviewed new contract and device validation. See [changelog](CHANGELOG.md) for history.

## Runtime boundaries

- No implicit manager package or mandatory cross-app connection; explicit policy or user-authorized transport.
- Private IPC keeps signature, explicit consent and provider ownership verification.
- Shared code provides mechanisms, not application-specific target names, rules or data.
- Data migration remains explicit; previous config, task and backup readers remain where useful.
- [Execution SDK](docs/EXECUTION-SDK.md) and [stability SDK](docs/STABILITY-SDK.md) describe existing shared runtime APIs.
  These are historical release notes where they mention 0.x delivery/compatibility.
