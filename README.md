# YCommon 1.0.0-rc.16

独立 Android / LSPosed SDK，按需引入公共能力。YCommon 不依赖 YSuite
或其他业务插件，不依赖维护一个应用包名清单；宿主、规则、权限和实际操作由接入方明确提供。

**1.x 是新的接入架构。** 旧版聚合 Hook AAR、旧源码镜像与 0.x ABI 保证退出新版构建。
原有插件保留其旧 pin，直到各自完成全新的接入。现在不自动更新任何其他仓库。

## SDK 模块

| 模块 | 用途 | YCommon 依赖 |
|---|---|---|
| common-core | 运行时、配置、多进程、手势、语言、诊断、服务、通用生命周期 | 无 |
| common-ui | Native UI、主题、目录、设置、诊断组件 | 无 |
| common-hook | Hook 共享分派、验证、修复、YDexEngine、YLogEngine | core |
| common-hook-modern | LSPosed API 102 类型化适配 | hook |
| common-dexkit | DexKit 2.3 类型化适配 | hook |
| common-services | 权限协调、任务、网络、备份、缓存、文件/下载/设备/无障碍/Shizuku/OAuth/WebDAV | core |
| common-web | WebView 宿主、标签/浏览器 chrome、JS 桥、下载监听、Profile | core、ui、services |
| common-media | 播放状态与媒体通用逻辑 | core |
| common-androidx | AndroidX DataStore、WorkManager、Room 适配 | core |
| common-compose | Compose Material 3 UI | core + ui |
| common-bom | 版本对齐，不自动加载库 | 无 |
| common-gradle | 声明式接入与 Doctor 检查 | build-only |

## 新项目接入

使用 CI 生成的 Maven distribution；推荐 [完整 SDK 接入指南](docs/FULL-SDK.md)、
[1.x 架构与验证](docs/SDK-V1.md)、[Hosted UI 组件层](docs/HOSTED-UI.md)。无需安装 YSuite。

    dependencies {
        implementation platform('com.yagay.ycommon:common-bom:1.0.0-rc.16')
        implementation 'com.yagay.ycommon:common-core'
        // 按需添加 common-services / common-ui / common-hook 等
    }

普通 App 不引入 Hook 或 DexKit；LSPosed 插件可选择 hook-modern profile，
使用 common-hook-modern、common-dexkit 与现有 YDexEngine。
Framework 为 compileOnly，真实 Hook 安装与权限仍由用户授权的接入方负责。

## 开发验证

Requires JDK 17, Android SDK API 37, Gradle wrapper. minSdk 29.

    sh tests/run-common-tests.sh
    bash gradlew -p common-build publishSdk
    python3 common-build/check_sdk.py
    python3 common-build/check_modular_abi.py --baseline common-build/abi-v1-rc16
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
