#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
python3 tests/check_domain.py
python3 tests/check-android-runtime.py
python3 tests/check-abi-guard.py
python3 tests/check-consumer-tracking.py
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
find common-hook/src/main/java -name '*.java' -print > "$OUT/sources"
javac --release 17 -d "$OUT" @"$OUT/sources" tests/CommonHookSafetyTest.java tests/ApkInventoryTest.java tests/HookRepairEngineTest.java tests/VerifiedResolutionTest.java tests/VerifiedGroupTest.java tests/SharedHookDispatchTest.java tests/RuntimeOwnershipTest.java tests/KeyedLeasePoolTest.java tests/NativeInvocationBoundaryTest.java tests/VerifiedRepairTargetTest.java tests/CommonFeatureDiagnosticsTest.java tests/CommonSelectionPlanTest.java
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

# Optional source pack is tested separately, never included in base AAR source sets.
javac --release 17 -cp "$OUT" -d "$OUT" common-media/src/main/java/com/yagay/hook/PlaybackSample.java tests/OptionalPlaybackSampleTest.java
java -cp "$OUT" com.yagay.hook.OptionalPlaybackSampleTest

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

javac --release 17 -cp "$OUT" -d "$OUT" tests/YDexEngineTest.java
java -cp "$OUT" com.yagay.hook.dex.YDexEngineTest

javac --release 17 -cp "$OUT" -d "$OUT" tests/YLogEngineTest.java
java -cp "$OUT" com.yagay.hook.log.YLogEngineTest

# Optional services remain independently compiled against the existing hook API.
find common-services/src/main/java -name '*.java' -print > "$OUT/services"
javac --release 17 -cp "$OUT" -d "$OUT" @"$OUT/services" tests/CommonServicesTest.java
java -cp "$OUT" com.yagay.common.services.CommonServicesTest

# Compile SDK in isolation: no hook engine or optional artifacts on the classpath.
mkdir "$OUT/core"
python3 -c 'import json; print("\n".join("common-hook/src/main/java/"+p for p in json.load(open("common-build/core-sources.json"))))' > "$OUT/core-sources"
find common-core/src/main/java -name '*.java' -print >> "$OUT/core-sources"
javac --release 17 -d "$OUT/core" @"$OUT/core-sources" tests/YCommonSdkTest.java
java -cp "$OUT/core" com.yagay.common.sdk.YCommonSdkTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YPluginProtocolTest.java
java -ea -cp "$OUT/core" YPluginProtocolTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YCapabilityProtocolTest.java
java -ea -cp "$OUT/core" YCapabilityProtocolTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YCapabilityRoutePlanTest.java
java -ea -cp "$OUT/core" YCapabilityRoutePlanTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YCapabilityGrantPolicyTest.java
java -ea -cp "$OUT/core" YCapabilityGrantPolicyTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YLocalePolicyTest.java
java -ea -cp "$OUT/core" YLocalePolicyTest
python3 tests/check-locales.py
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YFoundationTest.java
java -ea -cp "$OUT/core" YFoundationTest
javac --release 17 -cp "$OUT" -d "$OUT" tests/YHookCoordinatorTest.java
java -ea -cp "$OUT" YHookCoordinatorTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YIntegrationTest.java
java -ea -cp "$OUT/core" YIntegrationTest
javac --release 17 -cp "$OUT/core:$OUT" -d "$OUT/core" tests/YFullSdkTest.java
java -ea -cp "$OUT/core:$OUT" YFullSdkTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YManagementTest.java
java -ea -cp "$OUT/core" YManagementTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YMultiProcessTest.java
java -ea -cp "$OUT/core" YMultiProcessTest
javac --release 17 -cp "$OUT/core:$OUT" -d "$OUT/core" tests/YPlatformFoundationTest.java
java -ea -cp "$OUT/core:$OUT" YPlatformFoundationTest
javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YServiceDirectoryTest.java
java -ea -cp "$OUT/core" YServiceDirectoryTest

javac --release 17 -cp "$OUT/core" -d "$OUT/core" tests/YInsetPolicyTest.java
java -ea -cp "$OUT/core" YInsetPolicyTest

# Managed page values can never invent settings or overwrite a stale selection.
managed_classes="$(mktemp -d)"
javac -d "$managed_classes" common-core/src/main/java/com/yagay/common/sdk/plugin/YManagedPage.java tests/YManagedPageTest.java
java -cp "$managed_classes" YManagedPageTest
rm -rf "$managed_classes"
