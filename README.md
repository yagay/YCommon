# YCommon 0.1.1 (experimental)

Independent shared Android UI and Hook source library.

Imported from YDouyin commit e11276a939c68286897510558b33ec084b3693e0. All 46 shared source/resource/documentation blobs were compared with their origin by Git SHA and matched. The original applications are not copied.

- common-ui: themes, controls, settings presentation, navigation, diagnostics and report transport.
- common-hook: reflection, safety, APK inventory, discovery, scheduling and configuration primitives.
- common-build: independent Android library modules and public API inventory.

## Build

Use JDK 17, Android SDK 37.0 and the checked-in Gradle wrapper.

```sh
sh tests/run-common-tests.sh
bash gradlew -p common-build :ui:assembleRelease :hook:assembleRelease
python3 common-build/check_api.py
python3 common-build/aar_manifest.py write
python3 common-build/aar_manifest.py verify
```

CI uploads AARs and provenance manifest. A matching v<version> tag triggers release publication only after tests and API checks pass. No production app or signing credentials belong here.

## Consumers

YDouyin and Xhongguo remain pinned to the existing source origin during verification. This repository is private: their default workflow tokens cannot read it across repositories. Do not switch URLs until repository access is configured and both source/AAR consumer checks succeed. Keep Xhongguo's original implementation and fallback modes. Shared package names remain unchanged for compatibility.

Version 0.x is experimental. The API inventory is a selected class/method presence check, not full ABI equivalence or device validation.
