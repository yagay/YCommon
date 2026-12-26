# YCommon 0.20.0

[通用 SDK 接入指南（不依赖 YSuite）](docs/FULL-SDK.md) · [0.14.0 公共执行能力](docs/EXECUTION-SDK.md) · [0.20.0 稳定性建设](docs/STABILITY-SDK.md)

Host-neutral Android/LSPosed foundations. The two base artifacts are host-neutral. Optional source packs share proven cross-project domain helpers without requiring them in every module. Host behavior belongs to consumers.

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

## Sharing policy
Keep stable source and API names when there is no benefit to changing them. Share proven equivalent mechanisms, not app behavior. `common-media` is an optional source pack (not a third mandatory AAR), used only by consumers needing the shared media implementations. A source pack must be pinned and checked for modifications along with the base. Domain review checks concrete host contracts rather than class names or vocabulary. Single-consumer code may remain local; no speculative extraction or blanket prohibition.

## 0.2.3
Reusable settings panel container with caller-owned keys and content; optional root command runner with bounded capture and explicit package allowlist; diagnostic text redaction and file tail; scan-local hierarchy index with explicit invalidation. Consumers retain host-specific entry discovery, permissions, settings policy and diagnostic section selection.

0.2.4 adds merge/replacement configuration diff keys, package/version/signer verification for already digest-checked APK updates, and allocation-free indexed-child cache hits. No new mandatory source pack.

0.2.5: opt-in notification entry, coalesced configuration invalidations and typed revision validation, bounded menu inventory and atomic text persistence, scope-owned temporary reveal state, and declarative dependency/availability rules. Projects retain authorized transport, actual native control restoration, and permission/entry-point policy.

0.2.7: opt-in standalone dashboard layout with fixed toolbar, common hero/dashboard cards, sectioned feature tree and separate search, hidden navigation on nested routes, direct cards, cleanup checkboxes and separate short/long descriptions. Existing catalog shell remains available.

`CommonDashboardPages` provides the Xhongguo/YToutiao status and tools section layout. `CommonCatalogHost.attachExternalFeature` lets a consumer migrate only the dashboard routes while retaining its existing feature editor and storage validation.

Standalone dashboards use `CommonSystemBars` via `CommonCatalogHost.useDashboardLayout`. The full root paints the selected theme's page color under transparent system bars. Both gesture and three-button navigation share the same policy, with one inset owner and attached-decor icon contrast updates. Do not call the legacy `UiTheme.window` on these windows.

The dashboard's system navigation backdrop uses `SharedNavigation.backgroundColor(theme)` while the app navigation is visible, otherwise the page color. The status bar stays page-colored; actual navigation insets drive the painted region, not the keyboard height. This replaces the initial 0.2.19 single-color backdrop.

`CommonDashboardCards.metrics` renders explicitly typed counts with narrow-screen fallback; `EvidenceExpansion` can be retained by a consumer across dashboard rebuilds. `CommonDashboardPages.standardTools` defines common section order without forcing unsupported operations. The home status pill uses observed evidence, not merely framework connectivity, for success styling.

`CommonDashboardPages.home` now owns the full hero, overview, shortcuts and footer layout. `statusDevice` and `statusClient` can also be called by multi-client consumers. `CommonCatalogHost` delegates to the same renderer.

`managedValue` and `draftChanges` allow a typed catalog consumer to use its original validated writer. `CommonAppearance.rows` provides reusable settings actions; the consumer owns persistence scope and UI rebuild.

`CommonRuntimeSnapshot` provides a content-free runtime snapshot for consumers with no framework evidence bridge. The consumer explicitly chooses a Root read of a known current-user host directory. Host/build and timestamp are validated; records are historical evidence rather than a live-effect guarantee.

`CommonModuleEntry` handles opt-in notification entry points and launcher aliases with explicit confirmation and no resident service. A module provides its own safe configuration and restart callbacks. The external feature surface can be mounted in the same dashboard shell using `setHomeRefresh` and `setStatusRefresh`.

### Icon design contract
`CommonIcons` is the canonical glyph registry for UI and dashboard navigation. Use semantic IDs, not host-specific copies; `supports` checks names. Unknown icons use a visible help glyph and diagnostic warning. Legacy navigation XML is kept in sync for existing resource consumers; notification small icons are monochrome. Launcher brand assets belong to each app.

`CommonCategories` supplies the common primary taxonomy. Consumers register only categories they support; `validate` checks canonical route coverage and duplicate keys. Presentation changes must not rewrite stored values or dependency policies.

## YDexEngine
The opt-in hybrid DEX discovery and dynamic hook management engine lives in the existing hook artifact. See [consumer integration and boundaries](common-hook/README.md#ydexengine-opt-in-source-and-hook-aar). No migration of existing consumers is required.

## YLogEngine
The shared JVM logging runtime and Android diagnostic screen provide bounded, privacy-conscious process logs, lifecycle, crash records, hook/DexKit stages, task/privilege/network metadata, feature report providers, multi-process export, search and confirmed clearing. See [integration and privacy boundaries](common-hook/README.md#ylogengine--standard-diagnostics-for-all-y-apps). Existing consumers opt in without a breaking API migration.

## Compatibility and integrated CI

The public artifacts remain `ui` and `hook` (minSdk 29). The standalone
`compat-smoke` application is only used by CI; it checks settings, diagnostic
writes and read-only APK inventory on Android 10 without a host app.
The same candidate is tested in a temporary YDouyin checkout in both source
and AAR mode. This does not change the consumer repository or its production pin.

`common-build/api-baseline.json` contains the public/protected declarations and
JVM descriptors of the named API classes from the verified 0.2.31 AARs.
New API can be added without removing existing signatures. Refresh the baseline
from verified release AARs (record source commit and AAR hashes), not an
unverified candidate. JVM and device integration checks remain separate.


## 0.3.0 — experimental stability refactor

- YDexEngine prepares replacement rules before releasing existing leases, supports optional bounded repair, structural validation of candidates and bounded probe reuse. Existing per-rule actions remain consumer-owned. DexCore.fallback accepts a second compatible backend for open failures; no second parser is bundled.
- SharedHookDispatch publishes allocation-free callback lists and performs framework installation/release outside its registry monitor. Concurrent transitions reject rather than overlap.
- YLogEngine exposes writer health, trace IDs, scoped report registration, configurable retention and bounded full-history ZIP export. StartupRecovery records interrupted startup evidence, not confirmed native-crash causes.
- Settings retain five supported types across startup and UI. CommonConfigCoordinator distinguishes persisted/delivered/applied revisions. Consumers provide authorized IPC. Catalog batching, indexed/debounced search and explicit disposal preserve existing UI entry points.
- CommonModuleUpdater delegates transport and APK verification to the existing common utilities.
- [common-services](common-services/README.md) is an optional source-only pack, never a mandatory dependency. [common-media](common-media/README.md) includes an owner-loop media session/focus coordinator, with consumer-provided native player and system session adapters.
- No host project or dependency pin is modified automatically. Source changes are experimental until build, regression and device validation have been completed.

## Modular SDK (0.4)

New Android apps should use the optional Maven SDK and version catalog template. Existing source/AAR consumers remain supported. See [SDK integration](docs/SDK-INTEGRATION.md).

## Independent APK plugin protocol (0.5)
See [YPlugin protocol](docs/YPLUGIN.md) for the lightweight YSuite host contract.

## Localization SDK (0.6.0)

See [localization integration](docs/LOCALES.md) for shared UI resources, local settings, authenticated YSuite language synchronization, Hook adapters and translation validation.

## Foundation SDK (0.7.0)
See [foundation contracts](docs/FOUNDATION.md) for typed persistent configuration, safety, ownership, event exchange, diagnostics, capability discovery, and service hardening.

## Integration SDK 0.8
See [consumer integration](docs/INTEGRATION.md) for pinned source bootstrap, shared user-controlled settings, SDK evidence, process lease, storage and event adapters.

[声明式接入与项目管理指南](docs/MANAGEMENT.md)

## New application system bars
Use the default [safe native Activity and Compose safe content](docs/WINDOW-INSETS.md).
The managed and native app templates inherit the safe Activity automatically.
