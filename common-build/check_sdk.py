#!/usr/bin/env python3
"""Check actual Maven publications, unique class ownership and dependency metadata."""
import io
import json
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parent
version = json.loads((root.parent / "common-version.json").read_text())
repo = root / "build/sdk-repository/com/yagay/ycommon"
artifacts = version["sdkArtifacts"]
v = version["version"]
ns = {"m": "http://maven.apache.org/POM/4.0.0"}
MODULE_DEPENDENCIES = {
    "common-core": set(),
    "common-ui": set(),
    "common-hook": {"common-core"},
    "common-media": {"common-core"},
    "common-services": {"common-core"},
    "common-web": {"common-core", "common-ui", "common-services", "common-compose"},
    "common-androidx": {"common-core"},
    "common-compose": {"common-core", "common-ui"},
    "common-hook-modern": {"common-hook"},
    "common-dexkit": {"common-hook"},
    "common-files": {"common-core", "common-services"},
    "common-sync": {"common-core", "common-services", "common-androidx"},
    "common-security": {"common-core", "common-services"},
    "common-package": {"common-core", "common-services"},
}
assert set(MODULE_DEPENDENCIES) == set(artifacts) - {"common-bom"}, "dependency metadata out of sync with sdkArtifacts"
classes = {}
def deps(element, path):
    return {x.findtext("m:artifactId", namespaces=ns)
            for x in element.findall(path, ns)
            if x.findtext("m:groupId", namespaces=ns) == "com.yagay.ycommon"}
for artifact in artifacts:
    directory = repo / artifact / v
    pom = ET.parse(directory / f"{artifact}-{v}.pom").getroot()
    if artifact == "common-bom":
        assert deps(pom, "m:dependencyManagement/m:dependencies/m:dependency") == set(artifacts) - {artifact}
        continue
    expected = MODULE_DEPENDENCIES[artifact]
    assert deps(pom, "m:dependencies/m:dependency") == expected, artifact
    with zipfile.ZipFile(directory / f"{artifact}-{v}.aar") as aar:
        with zipfile.ZipFile(io.BytesIO(aar.read("classes.jar"))) as jar:
            for name in jar.namelist():
                if not name.endswith(".class"):
                    continue
                assert name not in classes, f"duplicate class: {name} in {artifact}, {classes[name]}"
                classes[name] = artifact
for name, owner in {
    "com/yagay/common/sdk/YCommon.class": "common-core",
    "com/yagay/common/sdk/YCommonAndroid.class": "common-core",
    "com/yagay/common/sdk/config/YConfigStore.class": "common-core",
    "com/yagay/common/sdk/gesture/YGestureRecognizer.class": "common-core",
    "com/yagay/hook/CommonEarlyConfig.class": "common-core",
    "com/yagay/hook/CallbackLifetime.class": "common-core",
    "com/yagay/common/sdk/plugin/YPluginEventProvider.class": "common-core",
    "com/yagay/common/sdk/events/YEventBus.class": "common-core",
    "com/yagay/common/sdk/concurrent/YTaskScope.class": "common-core",
    "com/yagay/common/sdk/diagnostic/YDiagnosticArchive.class": "common-core",
    "com/yagay/common/services/YHttpClient.class": "common-services",
    "com/yagay/common/web/YWebViewHost.class": "common-web",
    "com/yagay/common/web/YWebViewComposeKt.class": "common-web",
    "com/yagay/common/services/YAndroidSecretBox.class": "common-services",
    "com/yagay/common/androidx/YDataStoreConfig.class": "common-androidx",
    "com/yagay/common/androidx/YWorkScheduler.class": "common-androidx",
    "com/yagay/common/compose/YCommonUiKt.class": "common-compose",
    "com/yagay/common/compose/YCommonPagesKt.class": "common-compose",
    "com/yagay/common/compose/YCommonThemeTokensKt.class": "common-compose",
    "com/yagay/common/dexkit/YDexKitBackend.class": "common-dexkit",
    "com/yagay/common/hook/modern/YModernHooks.class": "common-hook-modern",
    "com/yagay/hook/YHookCoordinator.class": "common-hook",
    "com/yagay/common/services/YDataMigration.class": "common-services",
    "com/yagay/hook/CommonProcessLog.class": "common-core",
    "com/yagay/hook/dex/YDexEngine.class": "common-hook",
    "com/yagay/hook/log/YLogEngine.class": "common-hook",
    "com/yagay/hook/PlaybackSample.class": "common-media",
    "com/yagay/common/services/ScopedCache.class": "common-services",
    "com/yagay/common/services/YTransferQueue.class": "common-services",
    "com/yagay/common/files/YFileSystems.class": "common-files",
    "com/yagay/common/files/YStructuredBackup.class": "common-files",
    "com/yagay/common/sync/YSyncQueue.class": "common-sync",
    "com/yagay/common/security/YBiometricGate.class": "common-security",
    "com/yagay/common/packages/YPrivilegeManager.class": "common-package",
    "com/yagay/common/media/YMediaTools.class": "common-media",
    "com/yagay/common/web/YWebContentBlocker.class": "common-web",
}.items():
    assert classes.get(name) == owner, (name, classes.get(name), owner)
print(f"SDK Maven metadata and unique class ownership passed ({len(classes)} classes)")
