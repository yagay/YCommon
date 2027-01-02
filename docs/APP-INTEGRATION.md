# 应用接入层（1.0.0-rc.40）

rc.40 在既有 1.x 模块上补充普通 App、独立 Xposed 模块和 hosted 插件都可复用的接入原语。YCommon 仍不持有业务 key、默认值、目标应用规则或权限决定；消费方提供 schema、存储和业务回调。

## 设置绑定

`YModuleSettings` 把 `CommonSettingSchema`、`YSettingsStorage` 和可选的 `YSettingsCatalog` 串起来。它负责类型解析、保存/重试状态、重置、批量开关和备份恢复，但不会修改 schema 之外的应用状态。

```kotlin
val schema = CommonSettingSchema(listOf(
    CommonSettingSchema.Spec("enabled", CommonSettingSchema.Type.BOOLEAN, false),
    CommonSettingSchema.Spec("limit", CommonSettingSchema.Type.INTEGER, 20, { it in 1..200 })
))
val settings = YModuleSettings.sharedPreferences(schema, prefs, ownerId = "myapp")
settings.setString("enabled", "true")
settings.set("limit", 50)
```

- `snapshot()` 返回已校验的 `Map<String, Any>`，`stringValues()` 可直接作为 `YCommonSettingsScreen` 的 values。
- `apply()` 校验全部变更后才写入；未知 key、非法值或存储写入失败不会改变内存快照。
- `reset()`、`bulkSet()`、`reload()`、`revision`、`lastError` 与 `SaveResult` 供 Compose 或 View 页面复用。
- Compose 页面直接使用 `YCommonSettingsHost(settings, catalog, ...)`；View 页面只需使用 `snapshot`/`setString`/`set`，不必引入 Compose。
- 使用 `YConfigStore` 或 DataStore 的项目实现 `YSettingsStorage` 即可；不要用适配器绕过业务 schema 校验。

## 文档级备份

`YBackupDocument` / `YBackupCodec` 面向设置和小型用户数据，提供 JSON envelope、owner/format/schema/version 校验、allowlist、类型校验、checksum 校验、版本迁移和 preview。大型二进制或数据库记录继续使用 `BackupCoordinator`。

```kotlin
val json = settings.exportBackup()
val preview = settings.previewBackup(json)
val result = settings.restoreBackup(json) { version, payload ->
    // 旧版本字段迁移；返回新 schema 的 payload
    payload
}
```

- `YAndroidStorage.writeUtf8(resolver, uri, json)` 使用默认 8 MiB 上限，`writeUtf8(resolver, uri, json, maxBytes)` 在打开/截断目标前检查 UTF-8 字节数；`readUtf8(resolver, uri, maxBytes)` 严格解码 UTF-8，空流、超限和非法字节均 fail-closed。
- 恢复前先 `previewBackup` 展示新增/修改/未变/删除数量；恢复使用同一 schema 校验和写入路径。
- checksum 覆盖排序后的 payload；修改、截断或伪造 owner/version 会被拒绝。

## 应用级日志与功能状态

`YDiagnosticLog` 不依赖 `common-hook`，使用有界异步滚动文件，支持事件、耗时测量、代码定义 section、脱敏快照、ZIP 导出、清理和崩溃捕获。它只接受代码定义的事件 ID 与数值；不要把用户文本、URL、账号或凭证放入事件。

```kotlin
val log = YDiagnosticLog(context.filesDir, "myapp", "main", android.os.Process.myPid())
log.configure(debug = true, network = false)
log.lifecycle("activity.created")
log.measure(YDiagnosticLog.Category.TASK, "sync.run") { doWork() }
log.registerSection("feature-status") { statusText }
val snapshot = log.snapshot()
log.exportZip(outputStream, 8L * 1024 * 1024)
```

`YFeatureRegistry` 为概览/诊断页提供统一模型：注册 feature 元数据，更新 `State`、记录调用次数/错误次数/最近耗时，并用 `diagnostics()` 输出 content-free key/value。概览页展示状态，诊断页展示详情；不要在两处重复状态和日志。

```kotlin
val features = YFeatureRegistry()
features.register(YFeatureRegistry.Feature("feed.filter", "推荐流过滤", "推荐流", ""))
features.update("feed.filter", YFeatureRegistry.State.INSTALLED, "HOOK_READY")
features.record("feed.filter", success = true, durationMs = 12)
```

## Root 执行器

`YRootShell` 在 `CommonRootCommand` 之上提供安全 `su` 路径校验、命令/超时/输出上限、串行执行和可注入 Runner。它每次启动独立 `su -c` 进程，不申请 Root、不持久化特权 shell；命令 allowlist、用户确认和副作用幂等仍由调用方负责。

```java
try (YRootShell shell = new YRootShell()) {
    YRootShell.Result result = shell.execute("id -u", 10, 1024, false);
    if (result.ok() && result.output().trim().equals("0")) {
        // 用户已确认且命令在 allowlist 中时执行明确操作
    }
}
```

`CommonRootCommand.isSafeSuBinary()` 只接受 `su` 或安全的绝对 `/.../su` 路径；不要将用户输入拼进 shell 命令。

## 应用级设备、无障碍、Shizuku 与 OAuth 门面

这些门面位于 `common-services/src/android`，面向普通 App 和独立模块，不要求接入 hosted 插件或申请 hosted 能力。权限申请、用户说明、前台服务和 Play 政策合规仍由 App 自己负责。

- `YDeviceMonitor(context, rootAuthorized)`：`system()`、`gpu()`、`network(knownUids)` 与 `isRootAuthorized()`；Root 采样只在调用方传入的 `BooleanSupplier` 返回 true 时发生，缺少计数器时保持不可用，不合成 UID 流量。
- `YAccessibilityRuntime(service, gate)`：应用自有 `AccessibilityService` 之上的节点快照、按文本/viewId 查找、点击/输入/滚动、`tap`/`swipe` 手势与 API 30+ 截图；`gate` 默认放行，接入方可用能力开关控制。服务需按需配置 `FLAG_RETRIEVE_INTERACTIVE_WINDOWS` 等标志。
- `YShizukuShell`：`available()` 与串行 `execute(command, timeoutMillis, maxOutputBytes)`；只在 Shizuku 已安装且已授权时执行。它不发起 Shizuku 授权请求，宿主仍需自行处理授权 UI 与用户确认。
- `YOAuthClient`：PKCE verifier/challenge、state、授权 URL、code exchange、refresh、device flow 与回调 query 解析。
- `YOAuthSecretStore(context, namespace, scope, key)`：使用 `YAndroidSecretBox` 的 Android Keystore AES-GCM 加密保存 token JSON，`save` / `load` / `has` / `clear`；同步方法包含 Keystore/SharedPreferences I/O，必须在工作线程调用；`saveAsync` / `loadAsync` / `clearAsync` 使用专用后台 executor。失败返回 false/null，不记录明文 token。退出登录时调用 `clear()`，备份不要包含该 Keystore 绑定密文。

```java
YDeviceMonitor monitor = new YDeviceMonitor(context, () -> userConfirmedRoot);
SystemSnapshot system = monitor.system();

YAccessibilityRuntime accessibility = new YAccessibilityRuntime(service, capability -> userEnabledAccessibility);
if (accessibility.connected()) accessibility.clickText("下一步");

YShizukuShell shizuku = new YShizukuShell();
if (shizuku.available()) {
    var result = shizuku.execute("id -u", 10_000, 4096);
}

YOAuthSecretStore tokens = new YOAuthSecretStore(context, "myapp", "oauth", "default");
tokens.save(tokenJson);
```

## Hosted 宿主运行时

`YHostedCapabilityClient` 与 `YHostedCapabilityBroker` 在 `YEventBus` + 插件私有 `YScopedDiskCache` 上实现宿主特权能力调用，不新增 IPC endpoint 或 AIDL。调用方需要 `host_events` 能力，宿主 broker 会检查插件启用状态、声明的 capability、操作 allowlist、请求时间戳与并发上限：

```java
YHostedCapabilityBroker broker = new YHostedCapabilityBroker(common, services, pluginStore);
broker.register(
        new YHostedCapabilityBroker.Operation("diag.perfetto", "ydiag", "root",
                new LinkedHashSet<>(Arrays.asList("status", "start", "stop", "capture"))),
        (operation, action, args) -> new JSONObject().put("ok", true).put("action", action));
broker.start();
// 宿主退出或重建时 broker.close()
```

插件侧：

```java
JSONObject response = YHostedCapabilityClient.call(
        services, "ydiag", "diag.perfetto", new JSONObject().put("action", "status"));
```

- 每个 operation 只归属一个 `pluginId`；`capability` 可为 null，但非 null 时必须已被授予。
- 请求 ID 必须匹配 `[A-Za-z0-9_.:-]{1,64}`，时间戳超过 60 秒或来自未来超过 5 秒会被丢弃；同一 `pluginId/operation` 同时只处理一个请求。
- 客户端与宿主必须使用 `YHostedCapabilityTransport` 的固定缓存上限（4 MiB / 64 项）；不要用其他缓存策略先创建同一个 `hosted.<pluginId>` 缓存。
- handler 返回 `JSONObject`，broker 自动写入 `id`；异常只返回 `HOST_ERROR` 与异常类名，不返回内部消息。

`common-services` 的 `com.yagay.common.services.hosted.host` 包提供可选的通用宿主组件，按需在宿主 manifest 声明（不要盲目导出）：

```xml
<receiver android:name="com.yagay.common.services.hosted.host.YHostedActionReceiver"
    android:exported="false" />
<receiver android:name="com.yagay.common.services.hosted.host.YHostedSystemReceiver"
    android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.BOOT_COMPLETED" />
        <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
        <action android:name="android.intent.action.USER_PRESENT" />
        <action android:name="android.intent.action.PACKAGE_ADDED" />
        <action android:name="android.intent.action.PACKAGE_REPLACED" />
        <action android:name="android.intent.action.PACKAGE_REMOVED" />
        <data android:scheme="package" />
    </intent-filter>
</receiver>
<service android:name="com.yagay.common.services.hosted.host.YHostedJobService"
    android:permission="android.permission.BIND_JOB_SERVICE"
    android:exported="false" />
<service android:name="com.yagay.common.services.hosted.host.YHostedForegroundService"
    android:exported="false"
    android:foregroundServiceType="dataSync" />
<activity android:name="com.yagay.common.services.hosted.host.YHostedCaptureActivity"
    android:exported="true"
    android:theme="@android:style/Theme.Translucent.NoTitleBar">
    <intent-filter>
        <action android:name="android.intent.action.SEND" />
        <category android:name="android.intent.category.DEFAULT" />
        <data android:mimeType="text/plain" />
    </intent-filter>
    <intent-filter>
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data android:scheme="http" />
        <data android:scheme="https" />
    </intent-filter>
</activity>
```

- `YHostedActionReceiver` / `YHostedJobService` 记录有界 pending 列表并通过 `ycommon.action` / `ycommon.job` 发布事件；`readPending`/`consume` 供宿主读取。
- `YHostedSystemReceiver` 记录并发布 `boot`、`user_present`、`package_added`、`package_replaced`、`package_removed` 到 `ycommon.system`。
- `YHostedCaptureActivity` 提取 URL 到 `ycommon_hosted_capture` pending 列表，并打开宿主 launcher Activity；可通过 Activity/Application meta-data `com.yagay.common.hosted.HOST_ACTIVITY` 指定宿主页面类名，默认传递 `page=capture` 与 `source=hosted_capture`。它不包含任何具体业务插件 ID。
- `YHostedForegroundService` 提供 `start(context, pluginId, title, text)`、`start(context, pluginId, title, text, foregroundServiceType)`、`stop(context, pluginId)`、`isActive(pluginId)` 与 `activeType(pluginId)`；默认 `dataSync`，可按需使用 `mediaPlayback`/`location`/`connectedDevice`/`mediaProjection`/`camera`/`microphone`/`health`/`remoteMessaging`/`specialUse`。宿主 manifest 必须声明实际使用的 `foregroundServiceType`，并持有 `FOREGROUND_SERVICE` 与对应的类型权限（Android 14+ 例如 `FOREGROUND_SERVICE_DATA_SYNC`/`FOREGROUND_SERVICE_MEDIA_PLAYBACK`）；Android 13+ 通知还需 `POST_NOTIFICATIONS`。`YHostedSystemReceiver` 的 boot 事件需要 `RECEIVE_BOOT_COMPLETED`。
- Action/Job/System/Capture 的 pending 列表使用同步 `commit()` 写入并带 24 小时 TTL 与数量上限；`YHostedCaptureActivity.clearExpired(context)` 可主动清理过期 URL。

## Feature 壳契约

`YFeature` 是普通 App 可挂载的功能单元，`YFeatureHost` 提供宿主边界，`YStandaloneFeatureHost` 是基于私有配置、诊断日志与 Root 执行器的默认实现：

```kotlin
class FeedFilterFeature : YFeature {
    override fun descriptor() = YFeatureDescriptor("feed.filter", "Feed filter", "1.0.0", setOf("root"))
    override fun attach(host: YFeatureHost): AutoCloseable {
        val config = host.config(mapOf("enabled" to true))
        host.log().lifecycle("feature.attached")
        return AutoCloseable { host.log().lifecycle("feature.detached") }
    }
}

val host = YStandaloneFeatureHost(context, YCommonAndroid.get(), "myapp", Predicate { it == "root" })
val lifetime = FeedFilterFeature().attach(host)
// 退出时 lifetime.close(); host.close()
```

- `YFeatureDescriptor` 校验 id/name/version/capabilities 并复制不可变集合；默认 `YFeature.backupData()` 返回空、`restoreData()` 拒绝未实现恢复、`diagnosticSnapshot()` 返回空，接入方按需覆盖。
- `YStandaloneFeatureHost` 的能力默认全部拒绝，只有传入的 `Predicate<String>` 放行；`config()` 使用 `YAndroidConfig.writer`（要求主进程）；`rootShell()` 与 `log()` 懒创建，`close()` 释放并进入 closed 状态；关闭后 `config()`/`rootShell()`/`log()` 抛出 `IllegalStateException`，`capabilityGranted()` 返回 false，不会重建日志或 Root shell。
- 需要自定义宿主（多进程、自建配置/日志后端、权限策略）时实现 `YFeatureHost`，不要把 Android `Context` 或业务对象跨进程传递。

## 独立 Hook 模块脚手架

`common-hook-modern` 新增 `YModernModule`（libxposed API 102），把模块初始化、进程过滤、目标回调、`YModernHooks` 与 `YFeatureRegistry` 串起来。模块入口继承它并提供无参构造器：

```java
public final class ModuleMain extends YModernModule {
    public ModuleMain() {
        super("my.module"); // 必须匹配 [a-z][a-z0-9_.-]{0,63}
    }

    @Override protected boolean acceptsTarget(String packageName, String processName) {
        return "com.example.target".equals(packageName);
    }

    @Override protected void onTargetReady(Target target) {
        target.features().register(new YFeatureRegistry.Feature(
                "target.ready", "Target ready", "hook", ""));
        target.features().update("target.ready", YFeatureRegistry.State.INSTALLED, "HOOK_REGISTERED");
        try (YModernHooks.Scope scope = target.hooks().scope()) {
            // scope.subscribe(method, priority, chain -> ..., () -> {});
        }
    }

    @Override protected void onSystemServer(Target target) {
        // 可选：system_server 目标；默认不执行任何操作
    }
}
```

- `onModuleReady()` 在 API 102 检查通过、`YModernHooks` 与 `YFeatureRegistry` 初始化完成后调用；`onTargetReady(Target)` 接收包名、进程名、`ClassLoader`、`firstPackage`、hooks、features 与模块引用。
- `acceptsTarget` 默认接受全部目标，建议按包名/进程过滤；`onSystemServer` 默认空实现。
- 目标内 Hook 使用 `YModernHooks.Scope` 管理生命周期；作用域关闭失败应视为释放不确定并重启目标进程。默认热重载被拒绝（继承 libxposed 默认 false），更新模块后重启目标进程；确需热重载时由子类自行实现 `onHotReloading`/`onHotReloaded` 并承担清理责任。
- 框架依赖保持 `compileOnly`；模块 id、Hook 规则、目标清单和权限说明由接入模块自行维护。

## 应用级传输、前台任务与 WorkManager

- `YTransferQueue`（`common-services`）是普通 App 的通用下载队列：`enqueue(url, file, title)`、带 headers/校验/重试/大小上限/分段并发（`threadCount`）/限速（`speedLimitBytesPerSecond`）的重载、SAF 目标重载（`ContentResolver` + `Uri`，先写私有临时文件再落盘），支持 `pause`/`resume`/`cancel`/`retry`/`remove`、进度监听、`sha256()`、可选 TSV journal（选项持久化）与 `close()`。分段下载仅在服务端 HEAD 声明 `Accept-Ranges: bytes` 且已知长度时启用，否则自动回退单连接；它不会自动申请网络权限或启动前台服务。
- `YForegroundTask` + `YForegroundTaskService`（`common-services`）提供 dataSync/mediaPlayback/location/connectedDevice/mediaProjection/specialUse 类型的通用前台任务通知与进度/WakeLock。宿主需在 manifest 声明 `com.yagay.common.services.YForegroundTaskService` 及实际类型，并申请对应前台服务权限。`common-services` 的 `hosted.host.YHostedForegroundService` 仍用于 hosted 插件，新增 `foregroundServiceType` 重载。
- `YWorkScheduler`（`common-androidx`）新增 `enqueuePeriodic(...)`、expedited、backoff、input `Data`、unique policy、tags、`cancelAll()` 与 `foregroundInfo(...)`；原 5 参 `enqueue(id, kind, worker, constraints, delayMillis)` 保持二进制兼容，完整参数重载为 `enqueue(id, kind, worker, constraints, delayMillis, input, policy, backoffPolicy, backoffDelayMillis, tags, expedited)`。`YConfigStoreFlow` 的 `asFlow(pollIntervalMillis)` 默认 500ms 且运行在 `Dispatchers.IO`；`asStateFlow(scope, started)` 保持兼容，另提供三参 `asStateFlow(scope, started, pollIntervalMillis)`。

## 文件抽象、迁移与结构化备份（common-files）

新增可选模块 `common-files`（Gradle `:files`，artifact `com.yagay.ycommon:common-files`，依赖 core + services）：

```java
try (YFileSystem files = YFileSystems.open("file:///path/to/app/file.txt")) {
    // 或直接使用 YLocalFileSystem / YSafFileSystem / YArchiveFileSystem / YRootFileSystem
}
YFileSystems.register(YSafFileSystem.provider(context));
```

- 统一 `YFileSystem` 接口：`stat`/`list`/`openRead`/`openWrite`/`delete`/`mkdirs`/`rename` 与有界 `readAll`/`writeAll`；`YFilePath` 拒绝 `..`、编码遍历和非法字符；`YLocalFileSystem` 可传 `allowedRoots` 将文件系统限制在 App 私有目录（单根时以 `/` 为虚拟根）。
- 适配器：`YLocalFileSystem`、`YSafFileSystem`（用户持久授权的 SAF tree）、`YArchiveFileSystem`（只读 ZIP/TAR/TAR.GZ/TAR.BZ2/TAR.XZ/7z/RAR，可基于任意 `YFileSystem`；非流式格式在非本地 backing 上有界暂存到临时文件）、`YRootFileSystem`（使用 `YRootShell`，路径单引号转义、读写大小有界，需用户明确授权/allowlist）、`YWebDavFileSystem`/`YFtpFileSystem`/`YSftpFileSystem`/`YSmbFileSystem`（基于 `common-services` 的 hosted 远程客户端；调用方负责凭据与网络门控）。远程适配器默认单次读写上限 64 MiB，需在后台线程使用。
- `YStorageMigration.migrate(source, sourceRoot, target, targetRoot, options, listener)` 支持 dry-run、SKIP/OVERWRITE/FAIL 冲突策略、条目/字节上限、可选删除源与进度回调。
- `YStructuredBackup.encode/decode` 支持嵌套 `JSONObject`（最大 8 MiB、深度 32、单字符串 64K 字符、owner/schema/checksum）；`encodeNdjson/decodeNdjson` 支持最多 10000 条记录；均拒绝篡改与超限。
- `YCsvCodec` 为 RFC4180 有界 CSV（可选中和公式前缀）；`YXmlCodec` 使用禁用 DTD/外部实体的 SAX 解析并限制深度/节点/属性/文本；`YXmlFormats` 提供 OPML/GPX/KML 读写。

## 同步 outbox 与提醒（common-sync）

新增可选模块 `common-sync`（Gradle `:sync`，依赖 core + services + androidx）：

- `YSyncQueue(File journal)`：`enqueue(kind, payload, idempotencyKey)` 幂等去重；`drain(handler, max)` 处理到期操作，`Outcome` 支持 SUCCESS/RETRY/CONFLICT/FAILURE，指数退避（默认上限 1 小时），原子替换 journal（8 MiB / 2000 条上限），支持 `retry`/`resolveConflict`/`acknowledge`/`remove`/`clearDone`。
- `YSyncWorker` 将队列接入 WorkManager：`YSyncWorker.register(queueId, handler)` 后 `YSyncWorker.schedule(context, queueId, handler, constraints, delayMillis)`；worker 在后台线程 drain，仍有 PENDING 时返回 retry。
- `YReminder`/`YReminderScheduler`/`YReminderWorker`：一次性、最小 60 秒重复、时区感知每日（`YReminder.daily(..., ZoneId)`）提醒，使用 `ycommon_reminders` 通知渠道；Android 13+ 需 `POST_NOTIFICATIONS`，WorkManager 唯一任务名避免重复。

## 安全门禁（common-security）

新增可选模块 `common-security`（Gradle `:security`，依赖 core + services）：

- `YBiometricGate`：平台 `BiometricPrompt` 包装（无 AndroidX 依赖），`available()` 为保守检查（安全锁屏 + 生物识别特性），`authenticate(activity, PromptOptions, Callback)` 返回成功/取消/锁定/不可用等结构化错误；不读取或记录生物特征数据。
- `YSecureWindow.apply(window/activity/dialog, true)` 设置 `FLAG_SECURE`，`isSecure(window)` 查询。
- `YClipboardGuard`：`copySensitive` 在 Android 13+ 标记 `EXTRA_IS_SENSITIVE`，`scheduleClear(context, delayMillis)` 定时清理（`clearIfSensitive`），旧系统只能依赖短超时，剪贴板仍可能被其他应用读取。
- `YAndroidSecretBox(namespace, true, authValiditySeconds)` 使用 auth-bound Android Keystore AES-GCM key（负值表示每次使用都需认证），`deleteKey()` 删除密钥；`YOAuthSecretStore` 提供异步方法。

## 应用与包管理（common-package）

新增可选模块 `common-package`（Gradle `:package`，依赖 core + services）：

- `YAppCatalog`：有界应用目录/图标/启动 Intent；Android 11+ 需在宿主 manifest 声明 `<queries>`，不自动申请权限。
- `YApkVerifier.verify(context, apk, Expected(packageName, versionCode, fileSha256, signerSha256))`：校验文件 SHA-256、归档包名/版本和唯一签名证书摘要，失败返回稳定 reason，不安装 APK。
- `YPackageInstaller.install(context, apk, expected?, listener)`：校验后通过 `PackageInstaller` session 写入并 `commit`；需要 `REQUEST_INSTALL_PACKAGES` 与用户授权“安装未知应用”，系统仍显示最终确认；宿主在 manifest 声明 `com.yagay.common.packages.YInstallStatusReceiver`（`exported=false`）以接收状态；也可使用 `installIntent(uri, mime)`/`uninstallIntent(context, pkg)` 交给系统界面。
- `YPrivilegeManager`：显式选择 `NONE`/`ROOT`/`SHIZUKU` 或注入自定义 `Shell`；`NONE` 永远 fail-closed，不自动请求 Root/Shizuku；`SerialExecutor` 提供可选长驻串行执行队列（有界 32 队列、daemon 线程）。

## 媒体与 Web 增强

- `common-media`：应用级 `YMediaTools`（图片/截屏/OCR 注册表/模型下载校验）；`YMediaQueue`（队列、重复模式、章节查询）；`YMediaSleepTimer`；`YMediaAudioFocus`；`YMedia3Adapter`（Media3 Player 队列映射、章节 seek、睡眠定时暂停）与 `YMedia3Session`。Media3 1.11.1 仅 `compileOnly`，普通 App 不强制引入；使用这些类时宿主自行添加 `media3-common`/`media3-exoplayer`/`media3-session`。
- `common-web`：`YWebRequestInterceptor` 与 `YWebContentBlocker`（allow/block host 或正则，默认/allow-only 策略）通过 `YWebViewHost.addRequestInterceptor`/`setRequestInterceptor` 接入 `shouldInterceptRequest`；`YWebSitePolicyStore` 按 host 保存 JS/DOM/Cookie/媒体采集/文件选择/下载策略，并在页面加载和 `onPermissionRequest` 中生效（Android WebView 的 Cookie/存储仍是进程级，不是强隔离）；`YWebDownload.enqueue(YTransferQueue, directory, headers?)` 入队通用下载队列。`common-web` 仅封装 Android WebView，不提供 Chromium/headless 引擎。

## 0.x -> 1.x 迁移报告

`tools/ycommon_migrate.py` 只读扫描一个或多个 Android 项目，识别旧 `ycommon-runtime.gradle`/lock、`common-independent` 源码接线、compileSdk/minSdk 门槛、legacy Xposed、Compose/libxposed/hosted 使用情况，并输出建议 profile/module 与阻断项：

```sh
python3 tools/ycommon_migrate.py /path/to/project --json
```

工具不会编辑目标项目，也不会自动升级依赖；迁移仍需逐个仓库完成构建和真机验证。1.x 基线要求 compileSdk 37、minSdk 29，旧项目低于门槛时会报告 `compile-sdk-low` / `min-sdk-low`。
