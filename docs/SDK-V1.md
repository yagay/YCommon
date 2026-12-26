# YCommon 1.x: independent modular SDK

1.0.0-rc.1 separates source ownership from historical packaging. The version is a
release candidate, not a verified stable release. No plugin repository is auto-migrated.

## Architecture changes

- A single Hook artifact and Gradle project (:hook) now depends on Core. The 13 shared
  primitives are physically owned by Core, not copied during compilation.
- No aggregate 0.x Hook, no duplicate copy of Core classes, no parallel reflective
  DexKit bridge. common-dexkit is the typed default; a consumer-owned DexCore.Backend
  remains valid. YDexEngine continues to manage discovery and logical Hook lifetimes.
- Default manager policy is standalone without a hardcoded host. Explicit package
  declarations or opt-in verified discovery enable integration; IPC authorization
  remains separate from discovery. The existing wire protocol version is kept because
  wire semantics did not change; SDK major and source layout are both versioned separately.
- Versioned Maven coordinates and BOM are canonical. publishSdk builds and publishes
  each module once. Gradle plugin supports minimal, standard, hook, hook-modern,
  automation, media, expo, and host profiles. hook-modern explicitly selects
  the API 102 and typed DexKit adapters; Framework remains compileOnly.
- Old consumer automatic pin promotion is paused. The explicit reusable consumer
  workflow may be used when a plugin is re-integrated later.
- The former 0.x ABI baselines are available in Git history, but not a 1.x acceptance gate.
  Candidate ABI export captures public/protected JVM signatures and resource names
  from each new actual Maven AAR. --baseline can compare against a reviewed 1.x surface.
  Kotlin metadata and native behavior are not fully characterized by this check.
- The distribution manifest hashes the published AAR/POM/sources/module files and
  Gradle plugin marker; publication is tied to the source Git commit.

## New plugin integration

1. Pin one verified SDK commit and candidate Maven version. Remove older source/AAR
   wiring before choosing the new integration.
2. Select only needed modules, using BOM or the Gradle plugin. Do not bundle the
   Xposed framework (compileOnly). Owned business logic, bindings and permission
   decisions remain with the plugin.
3. Migrate the plugin's persistent data deliberately. The SDK still includes existing
   config and journal readers, backup formats and migration transactions; no
   compatibility promise is made for the old plugin API or downgrade.
4. Test the new plugin on its real target and verify actual effect, failure, detach,
   hot reload, process restart, and permissions. Do not infer support from installed packages.

## Release gate

CI JVM, Maven/AAR ownership, candidate API/resource extraction and Android emulator
tests are distinct from real Root/Shizuku, LSPosed API 102, and OEM lifecycle evidence.
Keep release-candidate status until this evidence exists and the 1.x interface contract
is reviewed. No other business app or YSuite dependency is needed.
