# YCommon 1.x 通用 SDK 接入

仅维护公共 SDK，插件以后独立重新接入。参见 [新版架构](SDK-V1.md) 和
[模块列表](../README.md)。Gradle 9.4.1/JDK 17/compileSdk 37/minSdk 29 为当前构建基线。

## Maven + BOM（推荐）

解压 CI 的 YCommon-sdk-maven.zip 到本地 Maven repository，在项目
settings 和 pluginManagement 添加该路径（不能静默使用不同版本）。
普通应用只需要：

    dependencies {
      implementation platform('com.yagay.ycommon:common-bom:1.0.0-rc.15')
      implementation 'com.yagay.ycommon:common-core'
      // 按需添加 common-services / common-ui / common-media 等。
    }

LSPosed 应用可额外选择 common-hook、common-hook-modern、common-dexkit；
Framework API 102 使用 compileOnly，规则实际作用、权限和生命周期由接入方提供。
不要为普通应用强制引入 JNI、LSPosed 或 Compose。

## 自动接入

参考 templates/managed-app，在 app Gradle 使用
id 'com.yagay.ycommon.android' version '1.0.0-rc.15'，项目声明：

    [project]
    id = "myplugin"
    profile = "hook-modern"

    [sdk]
    version = "1.0.0-rc.15"

可选 profile: minimal、standard、hook、hook-modern、automation、media、expo、host。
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
    python3 common-build/check_modular_abi.py --baseline common-build/abi-v1-rc15
    python3 common-build/check_modular_abi.py --capture common-build/build/abi-candidate
    bash gradlew -p common-gradle check publishAllPublicationsToSdkLocalRepository

候选版本 API/ABI 不强制兼容 0.x；稳定版须审查实际产物的基线。

### Hosted-full contract
Use `profile = "hosted-full"` for YPlugs and the YPlugins compile-only SDK.
The profile includes all nine Android SDK modules and shared AndroidX, Compose,
coroutines and Shizuku dependencies. Disabling any module is a build error.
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
