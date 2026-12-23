# YCommon 0.9 SDK：先建设公共库，再接入应用

本版本只改 YCommon。既有应用继续使用原来锁定的版本，无需修改或强制迁移。
新应用默认使用 core，其余能力按需引入；YSuite 只是未来可能的宿主，并非运行依赖。

## SDK 模块

| Maven 坐标（group: com.yagay.ycommon） | 用途 | 依赖 |
|---|---|---|
| common-bom | 锁定全部 SDK 版本 | 不强制加载任何模块 |
| common-core | 运行时、配置、语言、进程日志、安全生命周期、插件协议、事件、性能与诊断 | Android 平台 |
| common-hook | 现有 Hook、DexKit 后端接口、自研 DEX、缓存、匹配、热更新、熔断与诊断 | core |
| common-ui | 既有原生 UI、诊断面板及更新检查 | 独立 legacy UI |
| common-services | 网络、任务、缓存、权限适配、备份迁移、Keystore | core |
| common-media | 通用媒体采样 | core |
| common-androidx | DataStore、Room 迁移、WorkManager 可选适配 | core、AndroidX |
| common-compose | Material 3 主题、设置、确认、语言、进度组件 | core、Compose |

只构建不含 AndroidX/Compose 的基础 AAR 时使用 `bash gradlew -p common-build -PycommonBaseOnly=true :ui:assembleRelease :hook:assembleRelease`，不解析可选编译器插件。完整 Maven/BOM 发布使用默认模式。

旧源码 loader 可在 lock 文件中设置 `"services": false` 省去 services（默认兼容旧行为）。AndroidX 与 Compose 通过 Maven 单独引入。

仓库 CI 打包 Maven ZIP 后，解压作为本地 Maven 仓库；也可用 reusable workflow
从精确 commit 构建发布物。不要和 legacy hook AAR 同时加载 modular core/hook。

```groovy
dependencies {
    implementation platform('com.yagay.ycommon:common-bom:0.9.0')
    implementation 'com.yagay.ycommon:common-core'
    // 按需添加 common-hook、common-services、common-ui、common-media、
    // common-androidx 或 common-compose。纯 LSPosed 插件不需要 Compose/WorkManager。
}
```

## 跨项目协议

新应用在 application manifest 明确声明：
- `com.yagay.ycommon.HOST_PACKAGES`：逗号分隔的宿主包名，空字符串即独立运行；
- `com.yagay.ycommon.EVENT_PEERS`：可选事件候选包名，仅候选，仍需用户授权及同签名；
- `com.yagay.ycommon.LOCALE_HOST`：布尔值，默认独立宿主设为 false。
- 需要访问其他 APK 时，添加准确的 queries package/provider 或 PLUGIN_ENTRY intent；
  Android 11+ 可见性不由公共库强制扩大。
- 旧 APK 未声明宿主时仍使用已有 YSuite 兼容协议。协议 v1 与源码布局 v1 不变。

现有 Settings Activity 可发现同签名的插件和已授权对象；授权只允许已安装、可见的同签名 APK，
列表只用于用户授权界面。取消授权不要求对方仍已安装。配置声明本身不授予权限。
所有跨进程调用继续经过身份和签名检查。

## 生命周期和运行时

- 在 owning Application/process 初始化 YCommonAndroid；不要在所有 Hook 回调里初始化。
- 临时任务使用 YTaskScope（队列满明确拒绝，close 取消并释放；任务须响应中断）。
- 使用 YHookCoordinator/SharedHookDispatch 管理逻辑订阅；若适配框架没有共享复用能力，
  YPhysicalHookRegistrar 可持有跨 ClassLoader 的协作物理 Hook lease。安装未知异常保留 lease，
  只有确认未安装或确认 unhook 才释放。不能强制卸载其他第三方 Hook，不能保证跨进程互斥。
- 进程日志、配置和业务数据库依然隔离。YAndroidDiagnostics.createExportIntent() 发起 SAF，
  用户选文件后在工作线程调用 writeExport；ZIP 内 status.txt 与已有脱敏、限量日志。
  Flush 只确认当前进程，不代表所有进程的日志已经落盘。

## 数据与后台任务

- YConfigStore 用于轻量原生配置、CAS；YDataStoreConfig 可包装 app 唯一的 Preferences DataStore，
  为每个命名空间分配独立版本和类型 schema，提供 Flow、CAS patch 和 reset。不自动迁移旧存储；
  不允许两套逻辑同时写同一命名空间。密码和 token 不放在普通配置中。
- Room：用 YRoomMigrations.path 生成连续 Migration 列表；业务 SQL、Room 实体、表结构由消费端提供，
  不自动执行破坏性迁移。
- 持久任务：PersistentTaskCoordinator 保存业务状态，YWorkScheduler 用 WorkManager unique KEEP
  调度一个现有 ListenableWorker，拒绝非法 ID，支持取消与查询。业务 Worker 负责进度、幂等和恢复，
  仅调度不能保证操作已完成。WorkManager 初始化由应用/AndroidX 管理，采用此可选模块才引入。
- 缓存用已有 YScopedDiskCache、ScopedCache；备份使用已有 BackupCoordinator（便携加密归档）。
- YAndroidSecretBox 存储应用 Keystore 绑定的字段，以 namespace/scope 隔离 AAD，
  由消费端保存密文并处理密钥失效。密文不能作为跨设备可恢复备份。
- YHttpClient 是可选同步 HTTPS 传输：精确域名名单、端口 443、系统 TLS、禁重定向、请求/响应上限、
  连接/读取超时；不给出业务网络地址、不暗中联网、不记录 token。不提供流媒体传输、
  总执行期限或业务级重试；结合现有 RequestCoordinator 实现按调用者隔离的限流、退避与取消。
  OAuth、账号、Cookie 策略由消费端拥有。

## UI 和语言

普通 Android View 可继续使用 common-ui 或模板； Compose 应用可选 common-compose。
UI 组件由消费端提供状态和回调，不强制统一导航、不启动其他应用。
已有 10 种公共语言目录覆盖 61 项公共文案，插件可独立选择语言、系统语言或跟随经配置的宿主。
每个应用的业务字符串依然需要单独翻译。语言切换通过 YLocaleManager/Bridge 现有实现；
Hook 内使用注入进程自己的资源/上下文，不修改全局 Locale。

## 验证边界

CI 独立编译 JVM 回归、旧 AAR ABI、模块发布和完整 Maven 消费模板，运行 API29 fixture。
AndroidX 单元测试覆盖 DataStore 事务及迁移路径。真实 Root/Shizuku/LSPosed 框架及厂商 ROM、
Keystore、WorkManager 的实际行为必须在接入后按设备验证；Common 不预先绑定目标应用或权限。


## Optional plugin launcher icon control

For a managed plugin with a real entry activity, opt in under `[plugin]`:

```toml
generateManifest = true
entry = "org.example.MainActivity"
autoHost = true
launcherIcons = true
```

Remove the **manual** MAIN/LAUNCHER filter from the app manifest; keep the activity declaration.
Common generates an enabled-by-default `PluginLauncher` alias independently of the enabled
`YCommonPluginEntry` discovery alias. Preserve this alias name on migration to keep the OS-owned
user choice. Apps not opting in keep their current launcher. Always keep an alternative route
to app settings before hiding a launcher. Common's settings page restores the icon locally.

A manager renders its own controls. Use `YPluginLauncherIcons.manageable` only on a plugin
already discovered by the standard protocol, and launch `request` for result on an explicit tap.
Common's receiving Activity verifies the OS-provided caller against the configured host or
opt-in manager protocol. A recognized same-signer host may execute the user's requested change;
a different signer always triggers a confirmation in the plugin. Refresh status from Android
after dispatch. Only the plugin's own desktop alias is writable. No root, background mutation,
private status access, or package-wide disable is granted by this feature.

### Experimental host capability declarations

An independently installed plugin may declare application metadata `com.yagay.ycommon.HOST_CAPABILITIES`, for example `1;hook:demo.observe@1;root:demo.identity@1`. A token identifies only a host-defined operation; declarations never grant permissions. The host must verify Android caller identity and the current APK/signing identity, then intersect the supported, declared and separately approved tokens using `YCapabilityProtocol.partition`. Scope prompts, target selection, execution and revocation remain host responsibilities. Do not accept executable code or commands through this contract.
