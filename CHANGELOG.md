# 0.13.8 — 可撤销的内嵌设置授权

- 可选的 Android URI 授权通道，只允许明确授权的 settings 页面；保留现有同签名接口。

# 0.13.7 — 扩展授权的安装身份与更新校验（试验）

- 以签名、初次安装时间及 APK 修订代次约束授权；过期确认拒绝，已观察到移除的能力不会在后续升级中自动恢复。

# 0.13.6 — 已授权扩展的共享资源路由（试验）

- 共用同一宿主资源的只读订阅去重；同资源多个写请求默认阻断，不安装 Hook 或执行 Root。

# 0.13.5 — 插件宿主能力契约（试验）

- 提供有界、版本化的 Hook / Root 能力声明和兼容分组，不注册 Hook、不授予 Root。

# 0.13.4 — 插件图标默认显示

- 声明图标管理的插件默认显示桌面入口。别名身份及 Android 已保存的显隐选择不变。

# 0.13.3 — 可选插件桌面图标控制

- Gradle 描述符可选择让 Common 生成默认禁用的桌面别名，与管理器插件发现入口分离。
- 本地设置可恢复图标；管理器只能请求修改本插件的别名，同签名按现有宿主策略验证，不同签名需用户在插件确认。
- 未启用的应用保持原启动入口。未发布。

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
