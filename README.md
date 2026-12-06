# YCommon 0.2.1

Host-neutral Android/LSPosed foundations. No player, quality, episode, video rendering or media-session implementations are shipped in the two base artifacts. Domain behavior belongs to consumers.

- common-ui: reusable themes, configurable navigation, catalog and editors, capability declarations, typed settings schema, module/app actions, backup transport, update transport and diagnostics UI.
- common-hook: bounded discovery/reflection, lifecycle/ownership, callback isolation, verified hook registration/repair, scheduling, list selection and diagnostic evidence.

Legacy package names remain for source/AAR compatibility during migration. A package name alone is not a host dependency. Existing generic primitives are retained; actual host class names, keys, rules, versions and side effects are consumer-owned.

## Build
```sh
sh tests/run-common-tests.sh
bash gradlew -p common-build :ui:assembleRelease :hook:assembleRelease
python3 common-build/check_api.py
python3 common-build/aar_manifest.py write
python3 common-build/aar_manifest.py verify
```

0.2.0 is a breaking experimental domain-boundary release. Consumers must migrate before updating their pins. Xhongguo-specific playback implementations are preserved in its domain overlay. Capability support is declared explicitly by consumers; all() is a backward-compatible default, not discovery or effect verification. Launch and app info use Android APIs; launcher aliases require a recovery entry. Force-stop/restart needs a separate privileged host adapter.

Domain boundary checks run in the JVM regression workflow. New typed settings store supports all five declared types; optional catalog position persistence is local to the supplied preferences.
