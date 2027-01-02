# 1.0.0-rc.40

## 1.0.0-rc.46 (candidate)
- YConfigStore 增加独立版本化 journal、Schema 指纹与持久化 epoch、多步迁移预览、显式字段重命名/转换/删除、一次原子提交以及精确上一代回滚。
- Schema 切换立即退役原 writer，旧实例即使遇到回滚后的同一 Schema 也不能续写；版本化 replica 必须携带预期 epoch，拒绝旧代重入。损坏的当前文件不得被旧代备份盲目覆盖。
- YAndroidConfig 新增独立目录的版本化 writer、replica 与 watched replica，保留现有 legacy API。
- SDK 元数据统一模块依赖/profile/API102 版本；Gradle Doctor 检查真实 compile/runtime 分离及依赖版本，迁移工具支持依赖闭包与只读描述符预览。
- 增加 JVM Schema、跨进程 replica、Gradle 合同和迁移审计测试。不修改消费项目或发布正式版。

## 1.0.0-rc.45 (candidate)
- DexRoleDiscovery 复用 DexCache 的原子写入和有界保留，按 APK/后端/scope/合同 revision/角色策略隔离整组缓存；命中仍验证合同及真实方法，强制扫描失败擦除旧组，不缓存部分或歧义组。
- 修复首次后台切换竞态：重复音频焦点 GAIN、未变化的前台环境快照不再撤销有效的前置令牌；真实焦点丢失、回前台、用户暂停和显式取消仍撤销。
- 扩展缓存/竞态回归测试。仅候选源码和 CI SDK 制品，不修改消费项目。

## 1.0.0-rc.44 (candidate)
- DexRoleResolver/DexCore.resolveRoles 为多个 Hook 角色共享 APK 扫描、联合评分、关系约束及整组运行时验证；超限、歧义、重复定义、延迟类加载不授权部分合同；YModernHooks 直接接收角色动作，一成员熔断整组停用。
- CommonTreeCleanup 生成无副作用的模型树计划，校验范围、循环、共享节点和重建结果；未知/保护分支、空根及非容器保留。
- PlaybackProtection 接入媒体协调器：前置过渡票据、异步暂停归因、热开关、主动暂停/音频焦点撤销和结构化无内容诊断。
- YConfigStore 增加显式映射、类型校验、预览及仅首次导入的原子 revision CAS；不修改旧来源。
- 扩展可选媒体清单、JVM 回归、版本模板、接入说明；不自动升级业务仓库或发布 Release。

## 1.0.0-rc.43 (candidate)
- DexCore/YDexEngine 增加可配置共享扫描预算，拒绝 JNI 超时后返回的候选；超时为 DEFERRED，不影响通用接口及成功角色。
- YConfigDelivery 支持同 revision 失败后的显式重试；使用精确尝试身份隔离旧确认，保留旧 revision-only API。
- 仅候选源码，不自动发布或迁移业务项目。完整 CI 和真机验证仍为门禁。


## 1.0.0-rc.42 (candidate)
- 新增按全组验证、暂存、统一激活及逆序释放的 Hook 合同组；复用 API 102 物理注册器。
- CommonSelectionPlan 增加有界白名单、黑名单及未知/保护项保留；排序只读取一次身份。
- 接入检查读取真实 SDK 版本，校验描述符、模块组与 API 102/Maven 版本，补齐 hosted-full 14 个模块建议。
- 规范历史 CRLF 文件，修复制品来源校验的假脏树；不放宽来源门禁。
- rc.41 Android 29/35 smoke 与 Maven/AAR、ABI、Hosted 合同构建已通过，但来源验证失败；rc.42 重新验证全部门禁。


## 1.0.0-rc.41 (candidate)
- 修复 Compose smoke 的完整/精简模块选择；单根本地文件系统明确使用虚拟路径，真实文件使用 file URI，多个根使用真实路径；重命名目标检查目录边界。
- 增加 HookMutation 参数/结果类型验证、前置抑制、后置替换、按逻辑规则回滚草稿；复用 YModernHooks 物理注册与异常边界。旧观察型适配器不变。
- YDexEngine 区分待加载候选与歧义，未知释放状态明确报错并允许重试。
- 功能证据按配置/合同代隔离，旧回调不能覆盖新状态；新增 opt-in 早期 Hook 和媒体焦点代校验、主动暂停优先、后台环境保留。
- 不自动升级业务库；不承诺未验证的实机兼容性。候选 CI 保留 rc.40 ABI 基线。


- 应用接入层补齐（不改其他业务仓库）：
  - `common-ui` 新增 `YModuleSettings`、`YSettingsStorage`、`SharedPreferencesSettingsStorage`，把 `CommonSettingSchema` 的类型解析/校验、保存/重试状态、重置、批量开关、reload、备份/恢复和 `YCommonSettingsScreen` 的 values 串成可复用控制器；存储写入失败不会改变内存快照。
  - `common-ui` 新增 `YBackupDocument` / `YBackupCodec`，提供 format/owner/schema/version/checksum JSON envelope、allowlist、类型校验、版本迁移、preview 和篡改检测；`YAndroidStorage` 新增有界 SAF UTF-8 `writeUtf8` / `readUtf8`。
  - `common-compose` 新增 `YCommonSettingsHost`，直接连接 `YModuleSettings` 与 `YCommonSettingsScreen`。
  - `common-core` 新增 `YDiagnosticLog`（不依赖 hook 模块的滚动日志、脱敏快照、ZIP 导出、清理、崩溃捕获）和 `YFeatureRegistry`（统一 feature 状态/调用/错误计数与 content-free diagnostics）。
  - `common-core` 新增 `YRootShell` 安全 Root 执行器；`CommonRootCommand` 新增安全 `su` 路径校验与可指定二进制的 `run` 重载。
  - 新增只读迁移报告工具 `tools/ycommon_migrate.py` 与 `docs/APP-INTEGRATION.md`；README/FULL-SDK/模板版本更新到 `1.0.0-rc.40`。
  - 应用级门面：`YDeviceMonitor` 独立于 hosted 权限读取系统/GPU/网络快照；`YAccessibilityRuntime` 提供节点、手势与截图门面；`YShizukuShell` + `YHostedShizuku.execute` 提供串行 Shizuku 执行；`YOAuthClient` 与基于 Android Keystore 的 `YOAuthSecretStore` 提供 OAuth 流程与加密 token 存储。
  - Hosted 宿主运行时：新增 `YHostedCapabilityTransport`、`YHostedCapabilityClient`、`YHostedCapabilityBroker`（显式操作注册、能力授权、动作 allowlist、请求时效、并发上限与有界缓存）；`common-services` 的 `hosted.host` 包提供可选的通用 `YHostedActionReceiver`、`YHostedSystemReceiver`、`YHostedJobService`、`YHostedForegroundService`、`YHostedCaptureActivity`，由宿主按需在 manifest 声明。
  - Feature 壳契约：新增 `YFeatureDescriptor`、`YFeatureHost`、`YFeature`、`YStandaloneFeatureHost`，统一 feature 元数据、宿主边界、能力门控、配置/日志/Root 端口、备份与诊断扩展点。
  - 独立 Hook 模块脚手架：`common-hook-modern` 新增 `YModernModule`，封装 libxposed API 102 的模块初始化、进程过滤、目标/系统服务回调、`YModernHooks` 与 `YFeatureRegistry`。
- 本轮优化与能力补齐（仍在 rc.40）：
  - 文件与传输增强：`YArchiveFileSystem` 扩展为支持 ZIP/TAR/TAR.GZ/TAR.BZ2/TAR.XZ/7z/RAR 只读归档，保留路径规范化、条目/展开大小上限和只读约束；`YTransferQueue` 与 `YHostedTransferQueue` 新增 `threadCount` 分段 Range 下载、`speedLimitBytesPerSecond` 限速，并把选项写入 journal（兼容旧 TSV 行）。补充多格式归档与分段/限速回归测试。
  - 修复 Hosted capability 并发：`YHostedCapabilityTransport` 使用 per-code request/response key，`YHostedCapabilityClient` 按 plugin+code 串行化，`YHostedCapabilityBroker` 对未知/禁用插件 fail-fast；`YHostedOAuth` 新增结构化 `OAuthException`，错误响应不再拼接原始 body。
  - Hosted 生命周期与存储加固：`YHostedServices.Scoped.runRoot/stopPackage` 委托宿主实现；`ocrEngine()` 需要 `ocr` 能力；`YHostedPluginStore` 增加 OCR 能力、target DEX 64MB 缓存上限、逐项释放与启动失败清理；`YModuleSettings.reload()` 变更通知、`restoreBackup()` 缺省 key 回退默认值、`YBackupDocument` 增加 schemaVersion 校验与 64KB 字符串/编码大小限制；`YAndroidStorage.writeUtf8` 增加有界重载与写入前校验，`readUtf8` 严格 UTF-8 并拒绝空流。
  - 宿主组件：`YHostedForegroundService` 支持可配置 `foregroundServiceType`（含 `EXTRA_TYPE` 与重载）；action/system/job/capture pending 写入改用 `commit()`，并增加 TTL 清理；`YHostedCaptureActivity.clearExpired` 可主动清理；`YStandaloneFeatureHost` 增加 closed 状态拒绝重建 log/root；`YOAuthSecretStore` 增加异步保存/读取/清理方法。
  - 新增可选模块 `common-files`（`:files`）：`YFilePath`/`YFileEntry`/`YFileSystem`/`YFileProvider`/`YFileSystems` 统一文件抽象，内置本地与 ZIP 归档只读适配器，提供 SAF、Root、WebDAV、FTP、SFTP、SMB 适配器；`YStorageMigration` 支持 dry-run/冲突策略/源删除/字节与条目限额；`YStructuredBackup` 提供嵌套 JSON 与 NDJSON envelope/checksum；`YCsvCodec`、安全 `YXmlCodec` 以及 OPML/GPX/KML 辅助。
  - 新增可选模块 `common-sync`（`:sync`）：`YSyncQueue` 持久化 outbox（幂等 key、指数退避、冲突/失败/确认、原子 journal）与 `YSyncWorker` WorkManager 桥接；`YReminder`/`YReminderScheduler`/`YReminderWorker` 支持一次性、重复与时区感知每日提醒。
  - 新增可选模块 `common-security`（`:security`）：平台 `YBiometricGate`、`YSecureWindow`（FLAG_SECURE）与 `YClipboardGuard`（敏感标记/定时清理）；`YAndroidSecretBox` 新增 auth-bound 构造、`authBound()`、`deleteKey()`。
  - 新增可选模块 `common-package`（`:package`）：`YAppCatalog`、`YApkVerifier`（文件 SHA-256/包名/版本/签名证书摘要）、`YPackageInstaller` + `YInstallStatusReceiver`（PackageInstaller session）、`YPrivilegeManager`（Root/Shizuku/None、可注入 shell）与可选 `SerialExecutor`。
  - 应用级服务：`common-services` 新增 `YTransferQueue`（Range 续传、自定义 headers、SHA-256 校验、自动重试/退避、SAF 临时文件落盘、暂停/取消/重试、journal）与 `YForegroundTask`/`YForegroundTaskService`（dataSync/mediaPlayback/location/connectedDevice/mediaProjection/specialUse、进度通知与 WakeLock）；`common-androidx` 的 `YWorkScheduler` 增加 periodic/flex、expedited、backoff、input Data、policy/tags/cancelAll 与 foregroundInfo，`YConfigStoreFlow` 改为可配置轮询并运行在 IO。
  - 媒体与 Web：`common-media` 新增应用级 `YMediaTools`、`YMediaQueue`（章节/重复/导航）、`YMediaSleepTimer`、`YMediaAudioFocus`、Media3 `YMedia3Adapter`/`YMedia3Session`（Media3 1.11.1 为 compileOnly）；`common-web` 新增 `YWebRequestInterceptor`、`YWebContentBlocker`、`YWebSitePolicy`/`YWebSitePolicyStore`、`YWebViewHost.shouldInterceptRequest` 链、站点权限/Cookie 策略与 `YWebDownload.enqueue(YTransferQueue, ...)`。
  - 构建与文档：`common-version.json`/BOM/publication/`check_sdk.py`/`ProjectSpec`/ContractTest 纳入四个新模块与 files/sync/security/package/extended profiles；模板版本统一 rc.40；guard 脚本扩展到 Kotlin、`common-media/src/android/java` 与新模块；新增 ABI 基线 `common-build/abi-v1-rc40`；CHANGELOG 补齐 rc.29–rc.39。
  - 优化分析 P0/P1/P2 全量修复：
    - Web：修复 `YWebDownload.enqueue(YHostedTransferQueue, ...)` 的非法类型转换并校验目标目录创建；下载文件名清理去除首尾点、拒绝 `.`/`..` 回退为 `download.bin`；`YWebViewHost` 无站点策略时恢复默认 JS/DOM/Cookie 策略、`loadHtml` 应用策略、文件选择器受 `allowFileChooser` 限制。
    - 文件与迁移：`YLocalFileSystem` 校验 canonical 根目录，`list` 跳过越界符号链接，递归删除符号链接只删除链接本身；`YStorageMigration` 先写同目录临时文件再原子替换，失败保留旧目标并清理临时文件。
    - 服务与生命周期：`YTransferQueue` 默认拥有并释放 OkHttpClient、断网 gate 关闭改为失败/重试、原子 journal 替换、回调移出锁、close 幂等并清理 SAF 临时文件；`YHostedTransferQueue` 委托共享 `YTransferQueue` 引擎并保留公开 API；`YHostedOAuth` 限制响应体为 256KB；`YOAuthSecretStore` 复用共享 I/O 线程；`YPrivilegeManager.SerialExecutor` 关闭时完成全部待处理 future；`YForegroundTaskService` 清理静态活动任务。
    - Hosted 并发与插件存储：`YHostedCapabilityTransport`/`Client`/`Broker` 使用 `pluginId|code` 复合键与 `doneKey` 过滤，客户端锁改为条带锁；`YHostedPluginStore` 改用 `ReentrantLock` 锁深度合并通知、锁外派发并隔离监听器异常。
    - 数据与 UI：`YSyncQueue` 持久化失败回滚内存状态并拒绝关闭后写入；`YBackupDocument` 支持有限 `Double` 并统一整数校验和；`YMediaQueue.replace` 先校验再替换；`YWorkScheduler` 新增 `enqueueWithOptions` 并保留旧重载；`YModuleSettings` 状态锁重构且回调锁外执行；`YHostedComposeV2` 拆分 Dialogs/Screens 文件并保留原公开入口。
    - 构建校验：`check_sdk.py` 使用集中的模块依赖元数据表；新增 Web 下载、OAuth 有界响应、权限执行器关闭、同步回滚、媒体队列、备份往返等回归测试。

- 版本与 ABI 基线：`1.0.0-rc.40` / `common-build/abi-v1-rc40`（14 模块）。
- 测试：新增 `YModuleSettingsTest`、`YBackupDocumentTest`、`YDiagnosticLogTest`、`YFeatureRegistryTest`、`YRootShellTest`、`YAppFacadesTest`、`YFeatureContractTest`、`YHostedCapabilityBrokerTest`、`YBiometricGateTest` 与 `tests/check-migration-tool.py`；`tests/run-common-tests.sh` 纳入新测试。

# 1.0.0-rc.39

- Hosted 插件底部容器改为圆角处理，修复插件页底部容器直角与圆角卡片不一致的问题。

# 1.0.0-rc.38

- Hosted 插件页 Tab 使用均匀分布的 wrap-content 布局，避免固定等宽导致的空白与截断。

# 1.0.0-rc.37

- Hosted 插件页 Tab 改为等宽并统一标签字号，提升多分类场景的可读性。

# 1.0.0-rc.36

- 收紧插件 Tab 与滑块间距，减少设置页和分类页的垂直留白。

# 1.0.0-rc.35

- 修复 Hosted 滑块渲染；长操作值支持换行/截断，避免横向溢出。

# 1.0.0-rc.34

- Hosted 插件页激活 Tab 放大并支持滑动切换分类。

# 1.0.0-rc.33

- 插件 Tab 紧凑化并移除重复的导航 chrome。

# 1.0.0-rc.32

- 插件分类 Tab 视觉增强，提升当前分类辨识度。

# 1.0.0-rc.31

- Hosted 插件页新增导航 chrome（导航栏/返回与标题区域）。

# 1.0.0-rc.30

- Hosted FTP 支持 FTPS 数据通道 TLS（显式 TLS 下 PROT P + 数据连接握手）。

# 1.0.0-rc.29

- Hosted 远程文件：新增 `YHostedFtp`（FTP/FTPS）、`YHostedSmb`（SMB2/3）与 `YHostedSftp`（JSch SFTP）客户端；`common-services` 增加 archive 依赖。
- Hosted OCR 契约：新增 `YHostedOcrEngine` 与 `YHostedServices.ocrEngine()`；插件能力新增 `ocr`。

# 1.0.0-rc.28

- 恢复此前紧凑化过程中被误缩小的字体：`YHostLanguagePicker`、`YLanguagePicker`、`YAppearanceSettings` 选项与指标行、`YActionRow`、`YStatusLine`、`YSettingSwitch`、`YSettingAction`、`YHostedRichList` 与托管复选框行恢复 `bodyLarge` 标题与 `bodyMedium` 说明；`YHostedSwitchRow`、`YHostedActionRow`、`YHostedSliderRow`、`YSwitchControl` 恢复 `bodyLarge` 标题；`YHostedMetricGrid` 数值恢复 `titleLarge`；`YHostedPermissionCenter` 项标题恢复 `titleSmall`。仅保留 36–40 dp 紧凑行高、18 dp 紧凑单选/复选控件与收紧的留白。
- 版本与 ABI 基线：`1.0.0-rc.28` / `common-build/abi-v1-rc28`。

# 1.0.0-rc.27

- Common 全组件紧凑化：新增 `YCompactRadio`（18 dp）与 `YCompactCheckbox`（18 dp），替换语言选择、外观设置、选择对话框、多选对话框、文件选择器、应用选择器与设置目录中的 Material3 `RadioButton`/`Checkbox`。
- 列表行统一收紧：`YHostLanguagePicker`、`YLanguagePicker`、`YAppearanceSettings` 的密度/主题/调色板/指标行、`YActionRow`、`YStatusLine`、`YSettingSwitch`、`YSettingAction`、`YHostedRichList`、`YHostedPluginCompose` 的复选框行改为紧凑行（默认最小行高 36–40 dp），默认 `RowHeight` 从 56 dp 降为 40 dp、`CompactRowHeight` 从 52 dp 降为 36 dp，外观设置中的行高范围放宽为 32–80 dp。
- 版本与 ABI 基线：`1.0.0-rc.27` / `common-build/abi-v1-rc27`。

# 1.0.0-rc.26

- 紧凑开关进一步缩小：`YCompactSwitch` 从 42×24 dp 收紧为 36×20 dp（滑块 14 dp），`YCommonUiTokens.SwitchWidth`/`SwitchHeight`/`SwitchThumb` 同步为 36/20/14。
- `YHostedSwitchRow` 最小行高从 48 dp 收紧为 36 dp，保持整行可点击，插件设置页单行开关的垂直间距明显减小；系统权限与应用权限分离后的弹窗开关同步受益。
- 版本与 ABI 基线：`1.0.0-rc.26` / `common-build/abi-v1-rc26`。

# 1.0.0-rc.25

- Hosted Compose UI 修复：`YSummary`、`YHostedMetricGrid`、`YHostedEvidenceView`、`YHostedJsonTreeView`、`YHostedLogView`、`YHostedLogcatView`、`YHostedDiffView` 等块级组件补充内边距，避免在 `YSection` 卡片中贴边、被圆角裁剪或与相邻内容重叠；证据卡片移除顶部粗色条，改为紧凑状态点与更小字号。
- 开关与间距收紧：新增 `YCompactSwitch`（42×24 dp）替代 Material3 默认大开关；`YHostedSwitchRow` 改为紧凑行布局并保持整行可点击；`YHostedPermissionCenter` 补充行内边距；`YHostedChoiceDialog`/`YHostedMultiChoiceDialog` 选项间距收紧；`YCommonUiTokens.RowVertical` 调整为 6 dp（紧凑 4 dp），`SwitchWidth`/`SwitchHeight`/`SwitchThumb` 对齐紧凑开关。
- 版本与 ABI 基线：`1.0.0-rc.25` / `common-build/abi-v1-rc25`。

# 1.0.0-rc.24

- Hosted 目标进程 DEX 加载修复：`YHostedTargetRuntime` 改用可写 `ByteBuffer.wrap(bytes)` 传入 `InMemoryDexClassLoader`，避免 Android `DexFile.openInMemoryDexFiles` 对只读堆缓冲区调用 `array()` 抛出 `ReadOnlyBufferException` 导致目标注册失败；同时保留带异常原因的注册失败诊断日志。
- 版本与 ABI 基线：`1.0.0-rc.24` / `common-build/abi-v1-rc24`。

# 1.0.0-rc.23

- Hosted 目标注册诊断：`YHostedTargetRuntime` 注册失败日志现在包含异常类型与截断后的异常消息，用于定位目标 DEX 加载、入口实例化或 Hook 注册失败原因。
- 版本与 ABI 基线：`1.0.0-rc.23` / `common-build/abi-v1-rc23`。

# 1.0.0-rc.22

- Hosted 目标配置键修复：`YHostedTargetSpec` 的配置键允许大小写字母、数字、点、连字符与下划线（仍限制 64 个键、值不超过 1024 字符），修复 `hideClipboardOverlay`、`localOnly`、`allowMetered` 等 camelCase 目标配置导致 `YHostedHookService.publish()` 抛异常、整个规则与目标快照发布失败的问题。
- 发布诊断：`YHostedHookService.publish()` 在框架 API/远程能力不满足或发布异常时写入 `YCommon.Hosted` 警告日志，便于定位 LSPosed 目标发布失败。
- 测试与基线：补充 camelCase 目标配置键与非法键契约测试；版本与 ABI 基线升级到 `1.0.0-rc.22` / `common-build/abi-v1-rc22`。

# 1.0.0-rc.21

- Hosted 通知订阅增强：`YHostedNotificationFeed.Entry` 增加 `subText`、`summaryText`、`actions`、`silent`、`foregroundService`、`conversation`、`progress`、`progressMax`、`progressIndeterminate`；正文合并 `EXTRA_BIG_TEXT`、`EXTRA_TEXT_LINES`、MessagingStyle 会话消息与 `EXTRA_TEXT`，并在内容未授权或通知已移除时保持脱敏。
- Hosted 无障碍界面事件：`YHostedAccessibilityService` 将通知状态变化（非 Notification 负载）识别为 Toast，并从窗口/内容变化识别 Snackbar、Toast、Dialog、Popup、Bubble、Banner、Heads-up 与 SystemUI 瞬态界面；仅发布有界令牌 `toast/dialog/popup/snackbar/heads_up/bubble/banner/system_ui/other_ui`，按包名+类型 1.5 秒去重，不再发布普通点击/滚动事件。
- 测试与基线：版本与 ABI 基线升级到 `1.0.0-rc.21` / `common-build/abi-v1-rc21`。

# 1.0.0-rc.20

- 修复 hosted 无障碍服务：`YHostedAccessibilityService` 读取 manifest 开关时兼容应用/服务元数据与 Boolean/String/Number 值，读取失败回退到 PackageManager；`onServiceConnected` 保留服务 XML 的事件类型，仅在 `ACCESSIBILITY_EVENTS=true` 时追加事件类型，不再把 `eventTypes` 清零，避免无障碍服务被误判为未启用或节点访问被拒绝。
- LSPosed 作用域修复：`YHostedHookService.desiredPackages()` 将 `android` / `system_server` 目标映射为 LSPosed 虚拟包 `system`；新增 `requestScope(Collection<String>)` 显式作用域请求（校验、去重、最多 256 个包），`requestScope()` 保持无参兼容。
- 测试与基线：版本与 ABI 基线升级到 `1.0.0-rc.20` / `common-build/abi-v1-rc20`。

# 1.0.0-rc.19

- Hosted 插件服务接口补全：`YHostedServices.Scoped` 现在委托宿主实现 `settings(capability)`、`probeRootExplicitly()`（需 `root` 能力）与 `requestShizukuExplicitly()`（需 `shizuku` 能力），并新增 `openSettings(Context, capability)` 辅助入口，插件不再需要自建系统设置 Intent 或静默失败。
- Hosted 目标接口补全：`YHostedTargetContext` 新增 `context()` / `systemService(name)` 目标进程上下文访问、`nativeLibrary(name)` / `loadLibrary(name)` 签名原生库加载；`Call` 新增 `proceedWith(receiver)` / `proceedWith(receiver, args)` 接收者替换。
- 目标原生负载传输：`YHostedTargetPayload` 支持最多 16 个 `lib*.so` 原生库并保持 3 参数构造兼容；`YHostedPluginStore` 自动从已签名插件 `lib/arm64-v8a` 提取；`YHostedHookService` 上传并清理远程文件、在目标快照中发布库摘要；`YHostedTargetRuntime` 逐个校验 SHA-256、写入目标可写目录并优先作为 `InMemoryDexClassLoader` 的库搜索路径。
- 测试与基线：补充目标负载原生库/接收者替换契约测试；版本与 ABI 基线升级到 `1.0.0-rc.19` / `common-build/abi-v1-rc19`。

# 1.0.0-rc.18

- Compose 对等完善：把 rc.17 删除的原生 View 能力补回 Compose 单栈，不恢复 `common-ui` 原生 UI：
  - `common-compose` 新增 `YCommonDiagnosticScreen` / `YCommonDiagnosticDialog`（`YCommonDiagnosticFilter` 按来源/级别/搜索过滤，末尾 600 行 / 96 KB 上限，后台刷新、确认清理与 SAF 导出回调）。
  - 新增 `YCommonModuleUpdater`（`common-ui`，无 View）：公开 GitHub release manifest 校验、包名/通道/版本/大小/SHA-256/安装签名校验、6 小时自动检查、下载进度/取消、未知来源设置与 FileProvider 系统安装器；Compose 侧提供 `rememberYCommonModuleUpdater`、`YCommonUpdateScreen`、`YCommonUpdateDialog`。
  - 新增 `YCommonSettingsPanel` / `rememberYCommonPanelState` / `YCommonPanelState`：底部/居中/全高模式、30–100% 高度、拖动调整、记忆高度、遮罩、外部点击关闭与 IME 全高；纯策略在 `YCommonPanelPreferences`。
  - 新增 `YCommonModuleEntry`（无 View 控制器）与 `YCommonModuleEntryScreen`：通知快捷入口、通知权限转发、启停确认、重启宿主、桌面图标别名显示/隐藏。
  - 新增 Compose 原语：`YLabel`、`YSummary`、`YPill`、`YStatusPill`、`YButton`、`YSecondaryButton`、`YIconButton`、`YDivider`、`YSwitchControl`、`YChoiceField`、`YAnchorMenu`、`YCommonFloatingPanel`、`YHostedAccordion`、`YCollapsibleSection`、`YCommonPaletteDialog`/`YCommonCustomColorDialog`/`YCommonPaletteEditor`；`YHostedDraggablePanel` 支持拖动；新增 `YHostedNavigatorState`/`rememberYHostedNavigatorState`/`YHostedNavigator` 路由栈。
  - `YCommonAppearance` 增加字体缩放、三档密度与 9 项布局尺寸；`YCommonTheme`/`YCommonAppTheme` 注入 `YCommonMetrics`、缩放字体与动态圆角；`YAppearanceSettings` 暴露密度/字号/布局尺寸编辑；`YAppearancePreferences` 新增尺寸/字体/密度设置、`reset`、`exportJson`、`importJson`（严格校验、失败不破坏现有偏好）；调色板名称与模式/布局文案 10 语言化。
  - 新增设置目录模型 `YSettingsCatalog` / `YSettingDescriptor` 与 Compose 设置页 `YCommonSettingsScreen`（搜索、分类/收藏、依赖/状态/冲突、批量启停与全选/清空、保存失败重试、writeGuard、valueFormatter、choice/text/slider/action/info 行）；新增 `YCommonSettingsCatalogTest` 等测试。
- 插件页与受管页契约：新增 Java 友好的 `YHostedPageSpec` 声明式页面模型、`YHostedPagePlugin`、`YHostedPluginCompose`（`YHostedPluginPage` / `YHostedPageSpecContent`）；新增 `YManagedPage` / `YCapabilityProtocol` / `YCapabilityGrantPolicy` / `YCapabilityRoutePlan` 与 `YManagedPageProvider` / `YManagedPageWire` / `YManagedPageGrant`、`YManagedPageCompose`（`YManagedPageContent` / `YManagedPageDialog`）；`YHostedPlugin` 删除原生 `View createPage(Context)`，改为 `pageSpec(Context)` + `onPageEvent(String, String)`；`YHostedPluginStore` 新增 `plugin(id)` / `access(id)`；Gradle 插件新增 `plugin.launcherIcons` 生成桌面图标 activity/alias 并拒绝手动 launcher 冲突；`YPluginSettingsActivity` 新增桌面图标开关。
- 资源与本地化：`common-ui` 10 语言 `ycommon_hosted_strings.xml` 增加诊断、更新、面板、外观、模块入口、调色板与设置文案；`common-core` 10 语言 `ycommon_strings.xml` 增加桌面图标文案。
- 审计加固：更新器改用 `YCommonUpdateError` 稳定错误码与本地化映射，新增 `State.actionError` 避免动作失败覆盖 phase，6 小时自动检查持久化，`YCommonUpdateDialog` 支持默认自动检查；设置页 `writeGuard` 改为响应式并限制批量操作仅作用于可编辑且可用项，默认显示只读原因；模块入口增加待处理权限保护、监听器与生命周期刷新，权限/不可用原因本地化；诊断过滤支持 token 边界与流式尾部选择；设置面板修正 Dialog dim 查找并应用安全区/IME padding，偏好重载按 key 过滤；PageSpec 增加 sections/rows/subtitle/options 上限、全局唯一行 ID 与空 option label 校验；插件 store 增加变更监听，声明式插件页面回调移至串行 IO worker；Compose 全量迁移到运行时 metrics，`YCommonTheme`/`YCommonAppTheme` 统一主题宿主并补 API 29 系统栏 flags；基础组件修复 fullScreen、accordion 状态、Switch/Pill/Search 无障碍；受管页弹窗去重标题；外观/面板偏好读取容错；新增对应单元测试与本地化文案。
- 测试与基线：`tests/run-common-tests.sh` 加入受管页/能力协议/授权策略/路由计划测试，并运行 `:compose:testDebugUnitTest`；新增 UI 单元测试（面板偏好、设置目录、模块更新清单与错误码、外观导入导出、诊断过滤、导航栈、设置批量选择、metrics、权限待处理状态）；静态检查更新到新 Compose 符号与 runtime metrics 契约；版本与 ABI 基线升级到 `1.0.0-rc.18` / `common-build/abi-v1-rc18`。

# 1.0.0-rc.17

- Compose 单一 UI 栈：`common-compose` 完善主题/设计 token（`YCommonAppearance`、`YCommonUiTokens`、`YCommonTypography`、`YCommonShapes`、`LocalYCommonAppearance`）、Compose 图标渲染（`Canvas` + `PathParser` + `CommonIcons.resolvedPath`）、图片加载（`YHostedImage` + `produceState`/`Dispatchers.IO` + `YImageLoader.loadSync`）与全部页面/组件；`YCommonAppTheme` 统一持久化外观、Material 3 颜色、系统栏明暗与内容色。
- 删除原生 View UI 与双栈对等层：`common-ui` 移除 `YHostedUi`/`YHostedViews`/`UiTheme`/`CommonUiComponents`/`CommonCatalogHost`/`CommonDashboard*`/`CommonSettings*`/`CommonSystemBars`/`SharedNavigation`/`UiDialogs`/`UiIcon`/`UiMetrics`/`UiMotion`/`CommonDiagnosticPanel` 及 `hosted/` 原生组件，移除 Material/RecyclerView 依赖；保留纯模型、外观偏好、图标路径、图片缓存、目录/设置逻辑、`CommonDiagnosticExport`、`CommonModuleNotification` 与 10 语言字符串资源。
- `common-compose` 清理：移除所有 `AndroidView`（`YIcon`、`YHostedImage`、`YCommonCatalogHost`、`YCommonModuleUpdaterPanel`、`YCommonDiagnosticDialogLauncher`、`YEmbeddedPage`），日期/时间选择器改为 Compose 输入组件；`YCommonComposeParity.kt` 只保留纯 Compose 对话框/面板；统一 `YCommonUiTokens` 间距/尺寸/字号，`YNotice` 使用解析后的危险色。
- `common-web` Compose 化：删除原生 `YWebBrowserView`/`YWebChromeView`/`YHostedBrowserChrome` 视图类；新增 `YWebBrowserState`/`rememberYWebBrowserState` 管理多标签与每标签 `YWebViewHost`，`YWebBrowserScreen`/`YHostedBrowserChrome` 提供 Compose 地址栏、标签条、进度与标题，仅 WebView 平台宿主使用 `AndroidView`；`YWebTab`/`YWebProfile`/`YWebProfileStore`/下载扩展迁至 `YWebBrowserModels.kt`；`common-web` 依赖 `common-compose`。
- 测试与基线：静态检查与 compat-smoke 改为 Compose 契约，移除原生 `HostedUiInstrumentation` 与旧卡片间距检查；新增 `ComposeUiInstrumentation` 在真机/模拟器上解析全部图标路径、验证外观 token 并实际渲染 `ComposeView`；版本与 ABI 基线升级到 `1.0.0-rc.17` / `common-build/abi-v1-rc17`。
- 其他仓库（YPlugs/YPlugins/Xhongguo）暂不修改锁文件，待 YCommon 稳定后按 Compose 组件重新接入。

# 1.0.0-rc.16

- Hosted UI 2.0：新增自适应导航壳/底部栏/导航栏/抽屉、Tab、双栏列表详情、页面栈；底部弹层、ActionSheet、锚点菜单、浮动面板、结果面板与可拖拽浮窗；媒体卡片网格（多列、选择模式、全选/反选/批量栏、拖拽排序、滑动操作、加载更多）；图片异步加载/内存磁盘缓存/应用图标/预览缩放/裁剪选区；日期/时间/范围、颜色、按键捕获、应用/组件选择器、可搜索分组多选、schema 驱动表单与代码编辑器；多序列折线/柱状/仪表图、按级别着色 logcat、JSON 树、证据/差异视图、权限中心；文件浏览器/下载中心/诊断中心/备份向导/更新中心/凭据编辑模板。
- Compose 对等层：补齐 Hosted UI 2.0 组件与 CommonCatalogHost、DetailDialogs、SettingsEditors、Appearance、ModuleUpdater、DiagnosticPanel、Backup 等模块 UI 的 Compose 入口。
- 平台服务：SAF 读写/复制/移动/哈希/十六进制预览/搜索/回收站/ZIP；支持 Range 续传、暂停/继续/取消/重试的下载传输队列；应用/进程/剪贴板/网络/通知/安装服务；无障碍节点/动作/手势/截图桥；Shizuku 反射执行；OAuth PKCE/Device Flow；WebDAV 客户端；MediaProjection 截屏与 OCR 引擎抽象。
- 新增可选模块 `common-web`：多标签 WebView 宿主、浏览器 chrome、Cookie/Profile、用户脚本、阅读模式、文件选择/权限/下载监听与 Compose WebView 包装。
- Hosted capability 扩展：`clipboard`、`accessibility`、`media_projection`、`post_notifications`、`package_query`、`install_packages`、`network_state`、`host_events`。
- `YHostedServices.events()` 改为要求显式 `host_events` 能力，避免无事件权限的插件误用宿主事件总线。
- 版本与 ABI 基线升级到 `1.0.0-rc.16` / `common-build/abi-v1-rc16`。
- 安全与正确性修复：滑块初始进度按步长计算；移除无效的媒体选中方法；WebView 多标签监听动态转发；应用图标异步加载校验 View tag；无障碍节点访问与事件发布改为宿主 manifest 显式 opt-in 并补充截图能力；WebView 默认禁止混合内容、JS 桥默认关闭、外链 scheme 仅由监听器显式处理；MediaProjection 注册回调、捕获 SecurityException 并提供 Android 14+ 前台服务启动重载；下载队列支持取消阻塞读、能力门控、TSV 持久化和临时文件清理；ZIP 改为 SAF 流式写出并处理 append 回退；设备网络优先使用 NetworkCapabilities.getTransportInfo。
- UI/Compose 对等优化：修复 Compose `YHostedScaffold` / `YSafeScreen` / `YHostedNavigationShell` / `YHostedPageStack` 未绘制 `MaterialTheme.background` 导致深色主题透出宿主浅色窗口背景的问题；Compose `YHostedNavigationShell` 与 `YHostedTabStrip` 改用真实图标并支持徽标，不再显示标题首字母，并统一向页面内容传播 `onBackground` 内容色，避免深色主题下默认文字显示为黑色；新增 24 个 10 语言 `yc_hosted_*` 文案并替换原生/Compose 硬编码；Compose 富网格改为 LazyVerticalGrid，JSON 树支持真实折叠，文件浏览器支持搜索/多选/操作，schema 表单支持 DATE/TIME/COLOR，图表显示标签，logcat 单次过滤；原生 logcat/JSON 树/证据/差异/下载行/BottomSheet/按键捕获与图片缓存（磁盘配额、淘汰、按视图采样）修复；Web 浏览器增加标签切换/关闭条、可配置搜索 URL 与标题状态。
- 构建与测试：统一 Compose 插件版本声明与 Compose BOM，ABI 检查忽略编译器生成的 lambda 编号访问器，新增 .gitattributes；插件能力变更统一重启；补充传输队列、WebView 配置测试与 Windows symlink 跳过保护；文档补充 capability 矩阵、WebView 安全默认值、MediaProjection 前台服务与 Profile 隔离限制。

# 1.0.0-rc.15

- 新增 hosted 页面组件层 `com.yagay.common.hosted.YHostedUi`：页面 scaffold、懒加载 pager、分段筛选、设置/操作/值/滑块/选择行、富列表、状态宿主与 banner、指标卡、sparkline、日志视图、进度行、确认/输入/单选/多选/搜索选择/多字段表单对话框、页面栈 navigator 与语义色。`YHostedViews` 保留为薄别名。
- Compose 对等组件扩展：新增 scaffold、pager、switch/action/value/slider/choice 行、stateHost、sparkline、progressRow、choice/multiChoice、confirm/prompt/form 对话框，复用 hosted 模型与语义色。
- Hosted UI 默认文案迁移到 `common-ui` 的 10 语言 `yc_hosted_*` 资源；修复 `YHostedActionRow.setClickAction` 未绑定监听和 `YHostedProgressRow.setMax` 不刷新进度显示的问题。
- 通用 UI/hook/media 源文件从 `com.yagay.xhongguo.*` 迁移到 `com.yagay.common.ui` / `com.yagay.common.hook` / `com.yagay.common.media`；新增 reviewed `common-build/abi-v1-rc15` 基线，保留 rc1 基线作为历史。
- 新增 hosted UI Android instrumentation smoke（API 29/35 模拟器与真机可运行），并让 CI 运行 `:ui:testDebugUnitTest`；测试脚本兼容 Windows classpath 分隔符与 UTF-8。
- 扩展 hosted 通知 feed 元数据：clearable、groupSummary、bubble、fullscreen、flags、visibility、number 和 groupDigest（不泄露通知正文或原始 key）。
- 公共卡片的直接说明文字与操作行对齐，仅顶部第一条说明增加 6 dp；保留页面级说明、字号、行距、底部留白和自定义内边距。

## 1.0.0-rc.14

- Add bounded, revisioned target profiles for native hosted settings.
- Share the streaming HTTP transport for hosted download engines.

## 1.0.0-rc.13

- Introduce host-owned document tree selection and reusable SAF tree operations for embedded plugins, with persisted grants and explicit destructive actions.

## 1.0.0-rc.12

- Add opt-in local notification feed to the single host listener service. Content is not logged or included in public event metadata; secret and removed notifications stay redacted.

## 1.0.0-rc.11

- Move reusable YTaskManager system, GPU and network UID collectors to Common device telemetry. Root access is explicit and routed through CommonRootCommand; missing UID metrics are not synthesized.

## 1.0.0-rc.10

- Resolve Common artifacts only through the pinned local SDK repository; surface unresolved dependencies in Doctor rather than reporting misleading missing modules. Apply the Common page configuration to isolated plugin resources.

## 1.0.0-rc.9

- Add signed V2 host-side plugin assets, isolated resource APK and ARM64 native-library generations. Preserve V1 DEX-only package verification. Resource/native target-process transport is not yet implemented.

## 1.0.0-rc.8

- Document explicit local target configuration refresh events and rate-limited Common-owned target diagnostic output.

## 1.0.0-rc.7

- Add Common-hosted verified target-process DEX loading and framework-neutral target entry and hook contracts, using the single API 102 owner and bounded remote settings. New entries require process restart; disabling or changing generation bypasses prior callbacks. No on-device verification yet.

## 1.0.0-rc.6

- Shared dashboard/navigation, appearance bridge, native hosted components, plugin page container and status/search/empty states. Compose and native views reuse common-ui palette/density.

## 1.0.0-rc.5

- Hosted plugin minimum SDK compatibility, verified previous-generation rollback, and bounded interrupted-start recovery.

# 1.0.0-rc.4 — full hosted SDK integration

- Full hosted profile and verifiable complete compile-only classpath export.
- Host-owned typed config, cache, HTTP, overlay, Root / Shizuku authorization probes and metadata-only notification/accessibility events.

# 1.0.0-rc.3 — hosted plugin integration

- Trusted signed single-DEX bundle verification and explicit hosted lifecycle.
- Optional API 102 host observation and scope gateway. Full dynamic Hook mutation and safe startup recovery remain pending.

# 1.0.0-rc.2 — 运行时稳定性审计

- 任务 journal 跨进程独占 writer lease；关闭后等待仍在执行的 worker 退出才释放。
- 同步观察者取消/关闭后不再启动对应的执行或验证；重复进度避免无效 fsync。
- 请求完成前解除去重条目，取消未启动的非共享请求时回收工作队列位置；保留共享读行为。
- 采用 RC1 实际 CI AAR 公共 JVM/资源声明作为新版兼容基线；不恢复 0.x 兼容限制。

# 1.0.0-rc.1 — 新版模块架构（候选）

- Core 实际拥有 13 个通用基础类，Hook 单一模块，移除旧聚合 AAR 与源复制。
- 默认独立宿主策略，无隐式 YSuite；停止旧消费者自动升级，不修改其他仓库。
- DexKit 统一类型化适配；新增新版 Hook 自动接入 profile。
- 统一 publishSdk、Maven 产物 provenance、新候选 ABI 和资源符号导出。
- 仍保留有意义的数据读写/迁移能力；未宣称真实设备稳定性和 0.x ABI 兼容。

# 0.20.0 — 稳定性建设（experimental）

- 增加 0.14.0 实际发布产物的 9 模块 ABI 基线、CI 兼容检查。
- 权限租约与能力诊断；DEX 缓存边界/中断保护；多写者协作锁和配置 CAS。
- 持久化任务检查点、可验证的增量备份与删除记录；保留原有协议。
- UI 安全区选择性绑定、请求排队取消、性能直方图。
- 仍需真实设备验证，不声明 1.0 稳定。

# 0.14.0 — 公共执行与恢复能力（experimental）

- Core 新增确定性手势识别、按住计时触发、方向滑动与组合按键；Android 可选主线程计时驱动。
- 运行时支持显式可重载模块，按依赖有序释放和重建；不确定卸载阻止重启。
- 权限按操作注册执行适配器；配置副本支持即时通知及轮询回退。
- Hook 增加异步规则更新及明确的取消/中断边界；LSPosed 102 支持可关闭逻辑租约作用域。
- 流式 YBE2 加密备份采用分块 AES-GCM 和最终认证标记，不替代 YBE1 格式。
- 任务等待空闲与日志关联计时、设备实际能力检测、选择性安全区域计算。
- 旧 API 保留；仍须验证真实框架、OEM 和应用业务适配，未宣称 SDK 1.0 稳定版。

# 0.13.2 — 源码接入与下游回归

- 系统栏安全区不依赖 AAR 专用资源命名空间，源码接入可使用同一实现。
- 下游先用新版 Common 跑兼容构建，全绿才推进锁文件；不签名、不发布。

# 0.13.1 — 默认系统栏安全区

- Core 提供 YSafeActivity / YWindowInsets，统一状态栏、导航栏、刘海及 IME 安全区；模板默认启用。
- Compose 提供独立安全内容容器；不改变已有自定义/沉浸式界面。

# 0.13.0 — 通用管理协议与独立应用边界

- 通用 MANAGER_ENTRY 声明、可选 autoHost 自动发现；显式宿主优先，多宿主歧义不自动选择。
- 新增 discoverDeclared 公共插件声明清点，独立签名应用也可发现和显式打开，不放宽私有 IPC。
- 已发现插件快照可直接做依赖规划，无业务项目目录；保留旧版 API。

# 0.12.1 — 无固定项目名单的调用与发现

- 公共 SDK API 不依赖项目/调用方名单；同进程服务按接口直接调用。
- 集成入口发现 APK 内自声明模块，插件与事件端点按清单自动发现；跨 APK 继续验证身份和授权。

# 0.12.0 — 插件与应用平台基础完善

- 新增可选 typed common-dexkit 模块及 2.3.0 原生后端，BOM/Gradle 声明式接入。
- 新增插件依赖、冲突、签名和 API 规划；共享配置单写者/多进程只读版本同步。
- 完善权限探测、任务重试、SAF 加密备份、更新兼容判断、浮窗与同签名事件管理。
- 保留已发布接口和下游应用源码，新增公共回归测试。

# 0.11.0 — Hook 框架接入及多进程诊断

- 增加可选 `common-hook-modern`：LSPosed API 102 typed adapter、逻辑共享注册、异常隔离、DEX 观察适配、明确释放。
- Gradle 声明式接入支持 `hook-modern`，BOM 与 Maven 分发纳入新模块，框架 API 仅 compileOnly。
- Android 诊断新增 SDK 私有目录中多进程有界日志采集、脱敏及截断信息。
- 同签名插件状态 Provider 增加近期多进程状态查询，原 v1 接口不变。

# 0.10.0 — 声明式接入及开发管理

- 发布独立 Gradle 构建插件、严格的项目描述文件、按需依赖模式、可选 manifest-only AAR 和 Doctor。
- 补充运行时项目标识、显式初始化选项、Hook 实际安装证据与状态快照、诊断贡献者和语言状态桥。
- 管理目录/本地分支检查工具，Maven SDK ZIP 同时发布构建插件和 SHA256。
- 保留既有源码及 Maven 接入模式；所有业务应用仍独立，不自动升级下游分支。

# 0.9.0 — 通用 SDK 独立基础设施

- 增加可选 AndroidX（DataStore、Room、WorkManager）与 Compose 模块。
- 宿主与事件候选配置去项目化，保留原 v1 协议和旧默认宿主。
- 新增可取消有界任务 scope、物理 Hook lease 包装、标准诊断 ZIP/SAF、HTTPS 传输和 Keystore 安全存储。
- 保留 legacy AAR ABI，独立 Maven/BOM 发布及全 SDK 模板；CI 不依赖具体下游应用。
- 新增 JVM/AndroidX 回归测试，十种语言资源统一宿主文案。

## 0.8.0

- Add independent-app runtime bootstrap and settings, same-signed SDK status, process-wide cooperative hook leases, scoped disk cache, SQLite/SAF and privilege adapter helpers, and locked consumer source loader.

## 0.7.0

- Extend the existing foundation: typed atomic configuration journal, delivery evidence, explicit module safe mode, logical Hook ownership and fusion, structured events, aggregate metrics, optional signed event pull and capability declarations. Harden task scheduling, request cancellation, cache expiration and permission probing.

## 0.6.0

- Add 10-language shared string catalog, persisted per-app locale policy, formatting and localized context APIs, signed YSuite preference pull, Hook locale snapshot adapter, template and localization regression checks.

## 0.4.0

- Add an independent core SDK and explicit process/module lifecycle, typed config revisions and diagnostic state.
- Package existing UI, hook, media and services as optional Maven artifacts with a BOM; preserve legacy source/AAR layout and ABI.
- Add a new Android app template and modular Maven distribution CI checks.

## 0.3.0 (experimental, implementation candidate)

- Prepare-before-release rule replacement; fast immutable dispatch, validated DEX candidates, bounded query cache and optional repair.
- Writer health, traced events, bounded full-history export, startup recovery evidence, scoped report ownership.
- Typed configuration revisions, shared settings writer, save generation protection, catalog batching/search/disposal and idempotent system-bar binding.
- Reuse update HTTPS/digest/archive verification; add scoped resource invalidation.
- Optional common-services and common-media extensions for authorized privilege selection, persistent verified tasks, bounded requests, scoped cache and transactional backup.
- Preserve existing base AARs and consumer integration contracts; validation is deferred for this implementation candidate.

## 0.2.17

- Bounded pre-draw deferral, explicit weak view ownership guard and immutable typed startup configuration snapshot; no global visibility hook.

## 0.2.16

- Separate favorite switches, ordinary switches and cleanup-list checkboxes; independent checkbox/count/bulk policy, aligned explanations, and direct favorite toggling. Keep feature notices in explanations; preserve unsupported/dependency/restart state.
- Add child-category counters, omit irrelevant count hints, and support semantic category icons/aliases.

## 0.2.13

- Direct titled page sections, duplicate-key and structural reachability checks, stale text editor guards, guarded asynchronous writes and contextual retry action.

## 0.2.12

- Keep declared feature catalogs browsable without a writable preferences connection; disable edits, category reset and configuration-dependent actions while disconnected.
- Optional compact dashboard avoids duplicated master, restart and export entries. Expose registered setting keys for consumer completeness verification.

## 0.2.11

- Use explicit root system-bar/cutout/IME insets for target 35+ dashboard layouts.
- Update group/category counters in place instead of rebuilding the feature tree for every toggle. Skip unchanged external widget writes.

## 0.2.10

- Category reset hooks, live evidence notes, visible save feedback on nested pages, independent search scroll, searchable action eligibility.
- Explicit public GitHub release metadata check with bounded HTTPS transport; no automatic download/install or fabricated signed channel.

## 0.2.9

- Nested catalog routes, default favorites, searchable action rows, explicit feature metadata, formatted values, save status and guarded external snapshot refresh.
- Reusable structured diagnostic, backup diff, searchable selection and ordering dialogs; strict feature report reader.

## 0.2.8

- Dashboard row density and indentation match cleanup roles; tools support summaries, values, icons and destructive-action style. Hide counters for groups without switches.

## 0.2.7

- Match the Xhongguo standalone page structure using optional dashboard layout and shared primitives; preserve the legacy catalog mode.

## 0.2.6

- Reuse bounded label-only discovery outbox merge/ack and multi-target availability aggregation where the existing Xhongguo adapters need them.

## 0.2.5

- Optional notification shortcuts; snapshot sync queue, bounded menu inventory and atomic storage; scoped temporary reveal; dependency/availability rules.

## 0.2.4

- Shared backup diff planning and installed-module archive verification.
- Preserve caller scan limits and avoid child list allocation on indexed cache hits.

## 0.2.3

- Reuse the existing settings panel container, Root command capture, diagnostic text and scan-local hierarchy caching.
- Preserve consumer-specific entry points and allowlists.

## 0.2.2

- Share six byte-equivalent playback helpers through optional common-media sources, without adding media to either base AAR.
- Replace type-name bans with concrete host-contract checks and optional source inventory verification.
- Fix result ownership for coalesced settings writes and consolidate typed preference writing.

## 0.2.1

- Enforce base-domain separation in CI.
- Skip unavailable catalog rows; typed draft persistence and optional remembered position.
- Add typed settings store with allowlisted snapshot/apply/reset.

## 0.2.0 (experimental, domain boundary)

- Move 33 player/media/quality/episode implementations out of the base artifacts.
- Parameterize catalog master key, input title and navigation labels; add host-declared capabilities, typed schema, module actions and generic list selection.
- Retain generic reflection, geometry, scheduling, lifecycle and reversible ownership primitives.

## 0.1.2 (experimental)

- Shared recoverable module-callback boundary and diagnostic isolation.
- Native exceptions and nonrecoverable VM errors remain outside the boundary.
- Consumers retain their own retry, fuse and registration ownership policies.

## 0.1.1 (experimental)

- Imported common UI and Hook source from the pinned YDouyin revision, unchanged.
- Independent Gradle wrapper, AAR compilation, API inventory and JVM safety regressions.
- Local AAR provenance and checksums; tagged release workflow.
- Consumer migration deliberately deferred pending private-repository access and AAR compatibility checks.

## 0.2.18
- Shared complete status/tools dashboard templates; optional external feature renderer with shared navigation, back and inset ownership. Existing catalog consumers remain unchanged.

## 0.2.19
- CommonSystemBars owns the standalone edge-to-edge window backdrop, system bar icon contrast and root insets. Disable the platform three-button contrast scrim; refresh on attach/focus. No host or floating-window policy changes.

## 0.2.20
- Match the system navigation inset to the visible app bottom navigation surface using the same shared color accessor. When app navigation is hidden, restore the page background. No duplicated inset or changes to floating host windows.

## 0.2.21
- Shared Xhongguo-style responsive status metrics, explicit evidence expansion state, unchanged-snapshot deduplication, home evidence pill tint, stable tools section ordering, and tab motion. Configuration-only metrics remain distinct from actual Hook evidence.

## 0.2.22
- Extract complete shared home renderer and reusable device/client status sections, including multiple-client support and optional connection row. Keep host-specific master callbacks, evidence and updater policy.

## 0.2.23
- Catalog supports typed host-validated settings, favorites and location. Validated writer lifecycle leaves native validation in the consumer. CommonAppearance owns theme, density, palette and reset actions.

## 0.2.24
- Correct custom color Runnable invocation and reject callbacks from detached catalog views.

## 0.2.25
- Common bounded runtime evidence snapshot format, current-package/build validation, explicit Root fallback, and shared feature status names/counter descriptions.

## 0.2.26
- Shared module entry notification/launcher management, parent master row geometry, batch controls after leading master rows, external-dashboard home refresh, typed catalog reachability, and actual diagnostic-state metric colors.

## 0.2.27
- One shared semantic 24-unit icon registry, consistent 1.8 stroke and explicit unknown-icon fallback. Dashboard navigation uses the same registry. Shared notification icon and action resources; distinct appearance/diagnostic icons.

## 0.2.28
- Honor Material state-list tint in shared glyph drawables, keeping checked/unselected navigation colors correct in every theme.

## 0.2.29
- Common category and action glyphs use 24dp standard / 20dp compact geometry; navigation remains 24dp. Keep existing touch targets and semantic aliases.

## 0.2.30
- Correct SDK 37 nullable tint mode signature and disabled-tint handling.

## 0.2.31
- Shared ordered category IDs, titles, icons and sections. Consumers keep local setting keys, use only supported categories and can validate one canonical route per setting.

## 0.2.32
- Keep the API 29 runtime floor without requiring downstream core-library desugaring for updated Java collection and whitespace calls.
- Report log file coverage, limits, local queue losses and optional build identity in existing diagnostic ZIPs.
- Protect existing AAR signatures, exercise API 29 settings/logging/APK inventory in CI, and build the pinned YDouyin consumer against candidate source and AAR.

## 0.5.0

- Independent APK plugin discovery and signed read-only runtime observation contract; no dynamic code loading or centralized Hook lifecycle.
