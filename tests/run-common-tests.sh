#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
export PYTHONUTF8=1
python3 tests/check_domain.py
python3 tests/check-hosted-ui.py
python3 tests/check-android-runtime.py
python3 tests/check-abi-guard.py
python3 tests/check-consumer-tracking.py
python3 tests/check-migration-tool.py
OUT=$(mktemp -d)
CP_SEP=:
if command -v cygpath >/dev/null 2>&1; then OUT=$(cygpath -m "$OUT"); CP_SEP=';'; fi
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
CP="$OUT/core$CP_SEP$OUT"
find common-hook/src/main/java common-core/src/main/java/com/yagay/hook -name '*.java' -print > "$OUT/sources"
javac --release 17 -d "$OUT" @"$OUT/sources" tests/CommonHookSafetyTest.java tests/ApkInventoryTest.java tests/HookRepairEngineTest.java tests/VerifiedResolutionTest.java tests/VerifiedGroupTest.java tests/SharedHookDispatchTest.java tests/RuntimeOwnershipTest.java tests/KeyedLeasePoolTest.java tests/NativeInvocationBoundaryTest.java tests/VerifiedRepairTargetTest.java tests/CommonFeatureDiagnosticsTest.java tests/CommonSelectionPlanTest.java tests/CommonTreeCleanupTest.java
java -cp "$OUT" com.yagay.ydouyin.CommonHookSafetyTest
java -cp "$OUT" com.yagay.hook.HookRepairEngineTest
java -cp "$OUT" com.yagay.hook.VerifiedResolutionTest
java -cp "$OUT" com.yagay.hook.VerifiedGroupTest
java -cp "$OUT" com.yagay.hook.SharedHookDispatchTest
java -cp "$OUT" com.yagay.hook.RuntimeOwnershipTest
java -cp "$OUT" com.yagay.hook.KeyedLeasePoolTest
java -cp "$OUT" com.yagay.hook.NativeInvocationBoundaryTest
java -cp "$OUT" com.yagay.hook.VerifiedRepairTargetTest

java -cp "$OUT" com.yagay.hook.CommonFeatureDiagnosticsTest

java -cp "$OUT" com.yagay.hook.CommonSelectionPlanTest
java -cp "$OUT" com.yagay.hook.CommonTreeCleanupTest

# Optional source pack is tested separately, never included in base AAR source sets.
javac --release 17 -cp "$OUT" -d "$OUT" common-media/src/main/java/com/yagay/hook/PlaybackSample.java tests/OptionalPlaybackSampleTest.java common-media/src/main/java/com/yagay/hook/media/MediaSessionCoordinator.java common-media/src/main/java/com/yagay/hook/media/PlaybackProtection.java tests/MediaSessionCoordinatorTest.java tests/PlaybackProtectionTest.java
java -cp "$OUT" com.yagay.hook.OptionalPlaybackSampleTest
java -cp "$OUT" com.yagay.hook.media.MediaSessionCoordinatorTest
java -cp "$OUT" com.yagay.hook.media.PlaybackProtectionTest

javac --release 17 -cp "$OUT" -d "$OUT" tests/CommonOperationalTest.java
java -cp "$OUT" com.yagay.hook.CommonOperationalTest

javac --release 17 -cp "$OUT" -d "$OUT" tests/CommonManagementTest.java
java -cp "$OUT" com.yagay.hook.CommonManagementTest

javac --release 17 -cp "$OUT" -d "$OUT" tests/CommonFeatureReportTest.java
java -cp "$OUT" com.yagay.hook.CommonFeatureReportTest

javac --release 17 -cp "$OUT" -d "$OUT" tests/FirstFrameGuardTest.java
java -ea -cp "$OUT" com.yagay.hook.FirstFrameGuardTest

python3 tests/check-system-bars.py

python3 tests/check-dashboard-contract.py

python3 tests/check-icons.py

javac --release 17 -cp "$OUT" -d "$OUT" tests/YDexEngineTest.java tests/HookMutationTest.java tests/DexRoleResolverTest.java tests/DexRoleDiscoveryTest.java
java -cp "$OUT" com.yagay.hook.dex.YDexEngineTest
java -cp "$OUT" com.yagay.hook.dex.DexRoleResolverTest
java -cp "$OUT" com.yagay.hook.dex.DexRoleDiscoveryTest
java -cp "$OUT" com.yagay.hook.HookMutationTest

javac --release 17 -cp "$OUT" -d "$OUT" tests/YLogEngineTest.java
java -cp "$OUT" com.yagay.hook.log.YLogEngineTest

# Optional services remain independently compiled against the existing hook API.
find common-services/src/main/java -name '*.java' -print > "$OUT/services"
javac --release 17 -cp "$OUT" -d "$OUT" @"$OUT/services" tests/CommonServicesTest.java
java -cp "$OUT" com.yagay.common.services.CommonServicesTest

# Compile SDK in isolation: no hook engine or optional artifacts on the classpath.
mkdir "$OUT/core"
find common-core/src/main/java -name '*.java' -print > "$OUT/core-sources"
javac --release 17 -d "$OUT/core" @"$OUT/core-sources" tests/YCommonSdkTest.java
java -cp "$OUT/core" com.yagay.common.sdk.YCommonSdkTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YDiagnosticLogTest.java tests/YFeatureRegistryTest.java tests/YRootShellTest.java
java -cp "$OUT/core" com.yagay.common.sdk.diagnostic.YDiagnosticLogTest
java -cp "$OUT/core" com.yagay.common.sdk.diagnostic.YFeatureRegistryTest
java -cp "$OUT/core" com.yagay.common.sdk.privilege.YRootShellTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YPluginProtocolTest.java
java -ea -cp "$OUT/core" YPluginProtocolTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YHostedBundleTest.java
java -ea -cp "$OUT/core" YHostedBundleTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YHostedTargetsTest.java
java -ea -cp "$OUT/core" YHostedTargetsTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YHostedPageSpecTest.java
java -ea -cp "$OUT/core" YHostedPageSpecTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YManagedPageTest.java tests/YCapabilityProtocolTest.java tests/YCapabilityGrantPolicyTest.java tests/YCapabilityRoutePlanTest.java
java -ea -cp "$OUT/core" YManagedPageTest
java -ea -cp "$OUT/core" YCapabilityProtocolTest
java -ea -cp "$OUT/core" YCapabilityGrantPolicyTest
java -ea -cp "$OUT/core" YCapabilityRoutePlanTest
javac --release 17 -d "$OUT/core" \
    common-core/src/android/java/com/yagay/common/sdk/plugin/hosted/YHostedPluginAccess.java tests/YHostedPluginAccessTest.java
java -ea -cp "$OUT/core" com.yagay.common.sdk.plugin.hosted.YHostedPluginAccessTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YLocalePolicyTest.java
java -ea -cp "$OUT/core" YLocalePolicyTest
python3 tests/check-locales.py
python3 tests/check-locales.py --res common-ui/src/main/res --filename ycommon_hosted_strings.xml
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YFoundationTest.java tests/YConfigMigrationTest.java tests/YVersionedConfigTest.java tests/YVersionedConfigReplicaTest.java
java -ea -cp "$OUT/core" YFoundationTest
java -ea -cp "$OUT/core" com.yagay.common.sdk.config.YConfigMigrationTest
java -ea -cp "$OUT/core" com.yagay.common.sdk.config.YVersionedConfigTest
java -ea -cp "$OUT/core" com.yagay.common.sdk.config.YVersionedConfigReplicaTest
javac --release 17 -cp "$OUT" -d "$OUT" tests/YHookCoordinatorTest.java
java -ea -cp "$OUT" YHookCoordinatorTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YIntegrationTest.java
java -ea -cp "$OUT/core" YIntegrationTest
javac --release 17 -cp "$CP" -d "$OUT/core" tests/YFullSdkTest.java
java -ea -cp "$CP" YFullSdkTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YManagementTest.java
java -ea -cp "$OUT/core" YManagementTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YMultiProcessTest.java
java -ea -cp "$OUT/core" YMultiProcessTest
javac --release 17 -cp "$CP" -d "$OUT/core" tests/YPlatformFoundationTest.java
java -ea -cp "$CP" YPlatformFoundationTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YServiceDirectoryTest.java
java -ea -cp "$OUT/core" YServiceDirectoryTest

javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YInsetPolicyTest.java
java -ea -cp "$OUT/core" YInsetPolicyTest

javac --release 17 -cp "$CP" -d "$OUT/core" tests/YNextSdkTest.java
java -ea -cp "$CP" YNextSdkTest

javac --release 17 -cp "$CP" -d "$OUT/core" tests/YStabilitySdkTest.java
java -ea -cp "$CP" YStabilitySdkTest

javac --release 17 -cp "$CP" -d "$OUT/core" tests/YFinalHardeningTest.java
java -ea -cp "$CP" YFinalHardeningTest

javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YHostedConfigGenerationTest.java
java -ea -cp "$OUT/core" com.yagay.common.sdk.config.YHostedConfigGenerationTest

# Gradle Android unit tests cover hosted UI models, transfer queue and WebView config.
if [ "${YCOMMON_SKIP_GRADLE_TESTS:-0}" != "1" ]; then
    GRADLE_BIN="${GRADLE:-}"
    if [ -z "$GRADLE_BIN" ] && command -v gradle >/dev/null 2>&1; then GRADLE_BIN="$(command -v gradle)"; fi
    if [ -z "$GRADLE_BIN" ] && [ -x ./gradlew ]; then GRADLE_BIN="./gradlew"; fi
    if [ -z "$GRADLE_BIN" ]; then
        echo "Gradle is required unless YCOMMON_SKIP_GRADLE_TESTS=1" >&2
        exit 1
    fi
    "$GRADLE_BIN" -p common-build :ui:testDebugUnitTest :compose:testDebugUnitTest :services:testDebugUnitTest :web:testDebugUnitTest :media:testDebugUnitTest :files:testDebugUnitTest :sync:testDebugUnitTest :security:testDebugUnitTest :package:testDebugUnitTest --no-daemon --console=plain
fi
