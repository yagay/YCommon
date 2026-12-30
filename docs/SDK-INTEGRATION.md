> Historical 0.x document. For new integration use [YCommon 1.x](SDK-V1.md) and [current SDK guide](FULL-SDK.md).

# YCommon 0.4 SDK 接入与发布规范

## 两种交付方式（互斥）
- 旧项目：继续使用原 source layout 1 或独立 ui/hook AAR。现有类、包名和 ABI 保持，不要求立即迁移。
- 新项目：Maven SDK，统一 group `com.yagay.ycommon`。使用 BOM 锁定同一版本。core 内的基础类从现有 hook 源码选取，modular hook 不重复编译这些类。
- 严禁混用 legacy hook AAR、旧 hook 源码目录与 modular core/hook；迁移时先删除旧 sourceSets、AAR 和重复依赖，再引入 Maven。不要同时引入 legacy UI 和 Maven UI。

| Maven artifact | 职责 | 依赖 |
|---|---|---|
| common-core | SDK 入口、进程日志、配置快照、资源生命周期、故障隔离、启动恢复基础组件 | 无其他 YCommon |
| common-ui | 现有 UI、主题、公共设置及组件 | 无其他 YCommon |
| common-hook | Hook 注册、DexEngine、YLogEngine、动态修复与诊断 | core |
| common-services | 权限协调、任务、请求、备份、缓存、文件/下载/设备/无障碍/Shizuku/OAuth/WebDAV | core |
| common-web | WebView 宿主、浏览器 chrome、标签、JS 桥、下载监听 | core、ui、services |
| common-media | 播放状态、媒体身份、进度和会话协调 | core |
| common-bom | 版本对齐（不包含代码） | 约束以上五个 |

## 新项目
复制 `templates/android-app`，修改包名、项目 ID、版本和应用配置。其 Gradle version catalog 是统一依赖模板。
先生成仓库：
```sh
bash gradlew -p common-build :core:publishAllPublicationsToSdkLocalRepository :ui:publishAllPublicationsToSdkLocalRepository :sdk-hook:publishAllPublicationsToSdkLocalRepository :services:publishAllPublicationsToSdkLocalRepository :media:publishAllPublicationsToSdkLocalRepository :bom:publishAllPublicationsToSdkLocalRepository
bash gradlew -p templates/android-app :app:assembleDebug
```
已发布的 CI/release Maven ZIP 解压到项目可访问目录；通过 `-PycommonRepository=/absolute/path/to/repository` 指定仓库。使用团队 Maven 服务也可将属性设为可信 HTTPS URL。不要使用动态版本、移动分支或不受控仓库。BOM 不是强制替换所有第三方依赖；CI 校验 YCommon 版本一致性。

```groovy
dependencies {
    implementation platform('com.yagay.ycommon:common-bom:0.4.0')
    implementation 'com.yagay.ycommon:common-core'
    // 按需启用，不是所有项目都需要：
    implementation 'com.yagay.ycommon:common-ui'
}
```

```java
// Application.onCreate, 每个实际使用的进程初始化一次
YCommon sdk = YCommonAndroid.init(this, new YCommon.Options("YApp")
    .module(new AndroidCrashCapture())); // 可选；委托原 crash handler
sdk.log(4, "app.started", null);
```

- 模块实现 `YCommon.Module`，声明稳定 id 和依赖，返回拥有全部 listener/callback/worker 的 AutoCloseable。失败时 start 必须自行回滚部分注册。SDK 先初始化依赖，隔离失败模块及依赖方，逆序释放资源；不自动重启故障模块。
- `updateConfig(revision, values)` 传完整权威配置，revision 单调递增。SDK 不保存账号、业务数据库或设置文件；由应用现有设置存储负责持久化和跨进程传输。回调串行执行，不能做阻塞 IO；调用方选择合适线程。
- `diagnostics()` 提供模块状态、配置 revision、日志写入状态及丢失计数；`flushLogs`、`collectLogTails` 在工作线程执行。日志目录位于 app 私有 files/ycommon/logs，分进程。日志脱敏是 best effort：禁止传入剪贴板正文、登录凭据、Cookie、原始敏感响应。导出前需要应用确认。已有 Hook 项目可继续使用完整的 YLogEngine，不应为同一个事件重复写入两个日志系统。
- StartupRecovery 为显式启动证据组件，不能将系统杀进程直接认定为 Hook 崩溃。CrashCapture 为可选；没有自动修改系统异常处理、授权或杀进程。
- Android 没有可靠的生产级 Application.onTerminate 回调；显式 close 只用于拥有者的实际退出/测试。Hook 进程使用自己的私有目录、classloader 和 YCommon.init，不把宿主当作自己的 Application 自动初始化。
- Hook/DexKit、Root、Shizuku、无障碍、MediaSession 和跨应用 Provider 的实际平台桥接仍由各项目负责；依赖库不代表已自动注册或授权。原生 dex 扫描仍需要项目提供可信 backend。

## 项目迁移矩阵
| 项目 | 推荐组合 |
|---|---|
| YDouyin、Xhongguo、YToutiao、ListCleaner | core + ui + hook；按需 media |
| YClipboard、YAuto、YSuite | core + ui + services；选 hook / media |
| Y115、YJavDB、YProjectJAV | core + ui + services；保持业务数据隔离，联动采用版本化接口 |
| YBrowser、YCoda、YHongguo Android | core + ui；按需 services/media |
| Windows YJellyfin、CinecorePlayer 等 | 不接 Android AAR；可独立实现同一诊断事件协议 |

迁移先在各项目独立分支替换依赖，确认旧设置和业务数据迁移不丢失，再迁移日志/配置/模块注册。旧的功能适配器不应一次性删除。新项目复用模板，项目间不直接依赖彼此 APK。

## 发布策略
- main：开发集成；hardening/*：候选构建；vX.Y.Z tag：经完整 CI 验证的预发布包。当前 apiMajor=0，不宣称生产稳定 ABI。
- CI 保留 legacy ABI、真实 YDouyin source/AAR、API29 runtime；新增独立 Maven 组合、类归属和 Maven POM/BOM、模板 core-only/full APK 编译。
- 一个版本只发布一套不可变材料；版本号、commit 和 CI 记录与制品对应。稳定版本须额外经过项目实机回归后显式确认，禁止自动让所有应用跟随 main。
- 当前提供 CI/release 的本地 Maven ZIP，不假定有 GitHub Packages 访问令牌或自动注册外部 Maven 服务。后续可建立私有 Maven 仓库、集中 reusable workflow，并为每个下游创建单独更新 PR。
