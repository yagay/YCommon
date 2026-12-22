# YCommon 0.10 声明式接入和维护

构建插件 **com.yagay.ycommon.android** 与 SDK 版本一一对应，发布到同一离线 Maven 仓库。
不改变消费应用的 AGP、Kotlin、compileSdk、minSdk、签名、应用 ID、业务 Application 或业务数据库。
旧版 source loader、legacy AAR 与普通 Maven 使用方式保留；同一个 APK 只能使用一种 SDK 接入方式。

## 最小声明式接入（Android Application）

在 settings.gradle 的 pluginManagement.repositories 和 dependencyResolutionManagement.repositories
配置从 CI 下载、验证 SHA256 后解压的 YCommon Maven 仓库。公共库不会自动下载、修改或推送用户项目。
在 app/build.gradle 添加：

```groovy
plugins {
    id 'com.android.application' version '9.2.1'
    id 'com.yagay.ycommon.android' version '0.11.0'
}
```

项目根目录（Expo 生成 android/ 的父目录也可）或 app 模块放置：

```toml
[project]
id = "demo"
profile = "hook"

[sdk]
version = "0.11.0"

[modules]
media = true

[plugin]
generateManifest = true
entry = "org.example.demo.MainActivity"
hosts = "org.example.host"
peers = ""
localeHost = false
```

支持：minimal（core）、standard（core/services）、hook（core/hook）、
automation（core/services/androidx）、media（core/media/services）、expo（core）、host（core/ui）。
modules 下 core/ui/hook/media/services/androidx/compose 可显式 true/false，core 必须保留。
TOML 只支持本指南的四个 section、单行双引号 ASCII 字符串和布尔值；注释独占一行。
其他字段、重复字段和版本不一致明确拒绝。SDK 版本在 BOM 和各模块依赖中固定。
本插件不取代 Gradle 的依赖锁或 verification-metadata；生产消费项目应提交自己的校验/锁记录。

generateManifest 默认 false，已有手工 Manifest 的项目继续保留。开启后生成一个 manifest-only AAR，
不修改源 Manifest；entry 是实际已声明的完全限定 Activity，留空只启动 runtime，不创建插件入口。
自动生成可选 activity-alias、Provider、SDK 版本及插件协议，权限仍由实际签名与用户授权决定。
host/peer 名单不是授权。运行时默认语言管理仍关闭，用户或应用显式启用才同步语言。
特殊 flavor manifest、多个 launcher、minSdk <29 或 compileSdk <37 的项目需要审查迁移；
不要使用 overrideLibrary 绕过最小 SDK。不要同时引入旧的 provider、入口或 source loader。

运行 `./gradlew :app:ycommonDoctor :app:assembleDebug`。
Doctor 检查 Android SDK 门槛、旧接入文件及各实际解析的 runtimeClasspath SDK 版本/模块。
最终 Manifest 合并及 D8/R8 负责检测真实组件和类冲突；Doctor 不声称能替代 D8、签名检查与真机测试。
CI 中 managed-app 使用发布插件，旧 android-app 模板仍单独编译。

## 运行状态与适配

- Application 可使用 YPluginRuntime.start(app, options) 提供现有 YCommon.Module；自动 provider 延迟到 Application 启动后。
  若 app 已自行初始化，保留该 instance，不能再次注入不同 Options；需要的模块必须在首次初始化时提供。
- Hook 后端仍由应用拥有；在 YHookCoordinator.Lease 的真实物理注册成功后调用 markInstalled()，
  runtimeEvidence 汇总调用和异常，不把 claim reserve 当安装。原 API 和 lease 协议保留。
  YPluginStatusTracker 记录 found/registered/observed/failed/unregistered/stop，应用拥有进程内 tracker；
  用 YPluginStatusProvider.publish(context, tracker) 在拥有 APK 的进程显式发布。
  不帮助从注入进程任意写宿主私有存储。跨进程同步需要经授权的应用适配器。
- YDiagnosticContributors 为现有 YDiagnosticArchive/SAF export 提供额外有限数值/布尔指标，
  注册表应由拥有者在结束时 close；每个注册表一个有界 worker，重复导出不会增加 worker。每次最多 32 个贡献者、每个 64 指标、共享 2 秒归档收集期限，失败状态写入报告。
  不接受原始日志/剪贴板/账号字段；不会主动读取其他 APK，也不替代现有脱敏日志引擎。
- YLocaleStateBridge 公开当前/有效语言、localeTag、更新和可关闭的订阅，
  templates/expo/locale-bridge.ts 是可复用 JS 适配契约；Expo native module 及其 prebuild 插件
  仍由调用端接入，未替应用实现业务 native module 或强制迁移 i18n。templates/expo/withYCommon.js 提供可选 Groovy prebuild 构建接入模板，仍须配置 Maven 仓库和实际 Expo 版本验证。
- DataStore、Room、WorkManager、权限及缓存继续使用 0.9 的已有 API；
  实际 Worker、SQL、业务数据和 Hook 框架安装函数由消费项目提供。

## 仓库及 CI 管理

management/projects.json 是开发目录，不随 SDK 打包。记录仓库/分支/建议 profile，
不会授权 APK、自动克隆、升级或提交任何应用。维护者可在已检出的仓库目录运行：

```sh
python3 tools/ycommon_doctor.py --checkouts /path/to/checkouts
```

本地模式仅使用本地 Git refs，报告 CURRENT / REVIEW / MIXED / MISSING / INVALID / UNAVAILABLE。
本地 ref 不是实时 GitHub 数据；先由用户或 CI 明确 fetch 指定分支。当前目录来自源码审计，
不表示所有分支已集成或已通过编译。也可显式使用 --fetch 或手动触发 management-audit.yml，在临时 checkout 中仅只读获取目录中的分支并生成报告，不修改任何其他仓库。发布 CI 同时保存 Maven 插件 marker、SDK、SHA256，
reusable workflow 继续从精确 commit 构建；不自动升级下游 repo。

### LSPosed API 102（可选）

`[modules]` 中设置 `hook-modern = true`，Gradle 插件会引入
`common-hook-modern` 及 compileOnly 的 libxposed API 102；普通项目不受影响。
使用 Maven 时显式添加这两个依赖（框架 API 只能 compileOnly）。
在模块实际加载的目标作用域中创建一个 `YModernHooks`；使用
`subscribe(Executable, priority, Hooker, isolated)` 注册逻辑 Hook，保存返回句柄，
卸载时调用 `unhook()`。同一适配器内逻辑优先级数字越小越先执行；
物理框架优先级保持默认。DEX 规则可使用 `dexInstaller(BEFORE/AFTER, priority)`，
不应调用 proceed 或持有回调上下文。原生调用异常保留；可恢复模块错误由独立熔断器处理。
未知安装结果保留协作占用，需退出进程释放；无法确认卸载时可重试原句柄。
不提供 LSPosed API 82 兼容层，不改变现有 Hook 模块。

### 同应用多进程诊断与状态

`YAndroidDiagnostics.writeExport` 额外收集本应用私有 filesDir 下的 SDK 日志目录，
区分各进程的匿名目录 ID，限制为 32 个进程、每进程 5 个文件、总输入 2 MiB。
只有当前进程能够确认 flush；其它进程日志可能滞后，导出报告标记截断/读取失败。
日志过滤仍是尽力而为，应用不得记录敏感原文。
由应用自己在工作线程上定期调用 `YPluginStatusProvider.publishProcess(context, tracker)`，
建议 30–60 秒及实际状态变更时发布，停止时 tracker.stop() 后再发布。
`YPluginRegistry.readProcessStatus(plugin)` 返回最近 120 秒的观察汇总、过期和读取失败计数；
近期观察不保证进程仍存活，统计是进程内计数相加，非全局唯一 Hook 数。
原有 v1 status 读取保持不变。外部被注入进程需要消费者另行提供明确授权的传输，
不能通过本功能读取/写入其它应用的私有文件。
