# YCommon 1.0.0-rc.28

独立 Android / LSPosed SDK，按需引入公共能力。YCommon 不依赖 YSuite
或其他业务插件，不依赖维护一个应用包名清单；宿主、规则、权限和实际操作由接入方明确提供。

**1.x 是新的接入架构。** 旧版聚合 Hook AAR、旧源码镜像与 0.x ABI 保证退出新版构建。
原有插件保留其旧 pin，直到各自完成全新的接入。现在不自动更新任何其他仓库。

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
| common-media | 播放状态与媒体通用逻辑 | core |
| common-androidx | AndroidX DataStore、WorkManager、Room 适配 | core |
| common-compose | Compose 单一 UI 栈：主题、token、尺寸/间距、图标、图片、页面与组件 | core + ui |
| common-bom | 版本对齐，不自动加载库 | 无 |
| common-gradle | 声明式接入与 Doctor 检查 | build-only |

## 新项目接入

使用 CI 生成的 Maven distribution；推荐 [完整 SDK 接入指南](docs/FULL-SDK.md)、
[1.x 架构与验证](docs/SDK-V1.md)、[Compose UI 组件层](docs/HOSTED-UI.md)。无需安装 YSuite。

    dependencies {
        implementation platform('com.yagay.ycommon:common-bom:1.0.0-rc.21')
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
    python3 common-build/check_modular_abi.py --baseline common-build/abi-v1-rc19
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
