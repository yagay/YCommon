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


## RC2 hardening and new-major baseline

The checked-in common-build/abi-v1-rc1 baseline comes from RC1 CI artifact 17909612340
(run 51941208522, commit 12a8659961a636c426cf755c760929cad1a0807d).
ZIP SHA-256: a85f399b6fdbc67659b6bacee7740ee8f2501deb438132a7811f05e8cee945ec.
474 classes, 3747 JVM declarations and 71 resource symbols. CI compared subsequent
candidates against this initial 1.x baseline until the intentional rc15/rc16 namespace
cleanup (see the RC15 section below); it is kept as history, not 0.x. This is not a
complete Kotlin metadata/native behavior guarantee and does not freeze a verified
stable release.

## RC16 pre-stable namespace cleanup

The 1.0.0-rc.16 candidate moves generic UI, hook and media primitives out of the
legacy `com.yagay.xhongguo.*` packages into `com.yagay.common.ui`,
`com.yagay.common.hook` and `com.yagay.common.media`. This is an intentional
pre-1.0 breaking namespace cleanup with no compatibility aliases. The reviewed
baseline for that release was `common-build/abi-v1-rc16`; `common-build/abi-v1-rc1` remains
in the tree as the historical RC1 baseline. RC17 supersedes rc16 with the Compose-only UI
cleanup described below.

## RC17 Compose-only UI cleanup

The 1.0.0-rc.17 candidate removes the native View UI implementation and keeps
`common-compose` as the single UI stack. `common-ui` now contains only View-free
shared models, appearance preferences, icon path data, image caches, catalog/settings
logic, export helpers and notifications; its Material/RecyclerView dependencies are gone.
`common-web` moves browser chrome into Compose (`YWebBrowserScreen`/`YWebBrowserState`)
and keeps `YWebViewHost` only as the WebView platform bridge. The reviewed baseline is now
`common-build/abi-v1-rc17`; `common-build/abi-v1-rc16` and `common-build/abi-v1-rc1`
remain as history. Existing consumer repositories keep their old pins until they are
migrated to the Compose components.

## RC40 application integration layer and optional modules

The 1.0.0-rc.40 candidate adds the app-level integration layer without changing business
repositories: `YModuleSettings`/`YSettingsStorage`, `YBackupDocument`/`YBackupCodec`,
`YDiagnosticLog`, `YFeatureRegistry`, `YRootShell`, app facades (`YDeviceMonitor`,
`YAccessibilityRuntime`, `YShizukuShell`, `YOAuthClient`/`YOAuthSecretStore`), hosted host
runtime components, feature host contracts, and the `YModernModule` scaffold.

It also adds optional modules and capabilities: `common-files` (`:files`), `common-sync`
(`:sync`), `common-security` (`:security`), and `common-package` (`:package`); app-level
`YTransferQueue`/`YForegroundTaskService`; WorkManager periodic/expedited/Data/backoff
support; Media3 compile-only adapters and media queue/sleep/focus helpers; WebView request
interception, content blocking and per-site policy; and hosted fixes for capability
concurrency, OCR gating, structured OAuth errors, bounded storage/backup parsing,
foreground service types, pending commit/TTL and plugin cleanup.

The reviewed baseline for this release is `common-build/abi-v1-rc40` (14 modules, including
the four new optional modules). Earlier baselines remain as history. The rc.40 capture is
the first baseline containing the new modules; the previous rc.28 baseline predates
intentional rc.31 hosted Compose chrome API changes and is not expected to match rc.40.
The ordinary-app default profiles do not force Hook, Compose or Media3 dependencies;
`hosted-full` includes all 14 modules.

## RC28 Restore original typography

The 1.0.0-rc.28 candidate restores the original font sizes across Common: `bodyLarge`
titles and `bodyMedium` descriptions return in compact list rows, metric values return to
`titleLarge`, hosted switch/action/slider rows and permission-center titles restore their
pre-compaction typography. Compactness now comes only from 36–40 dp row heights, 18 dp
radio/checkbox controls and tighter padding. The reviewed baseline is
`common-build/abi-v1-rc28`; earlier baselines remain as history.

## RC27 Common list and selection compaction

The 1.0.0-rc.27 candidate extends compact controls across Common: 18 dp
`YCompactRadio`/`YCompactCheckbox` replace Material3 selection controls, and language,
appearance, choice, settings, file-picker and app-picker rows use 36–40 dp compact rows.
Default `RowHeight` drops from 56 dp to 40 dp (compact 36 dp). The reviewed baseline is
`common-build/abi-v1-rc27`; earlier baselines remain as history.

## RC26 Hosted Compose UI fixes

The 1.0.0-rc.26 candidate gives `YSummary`, metric grids, evidence cards, JSON trees,
logs and diff views proper card padding so hosted sections no longer clip content
against rounded corners or overlap adjacent blocks. Evidence cards use a compact tone
dot instead of a full-width bar. A compact 36×20 dp `YCompactSwitch` replaces the oversized
Material switch in hosted rows, `YHostedSwitchRow` uses a 36 dp minimum row height,
and row/dialog spacing is tightened. The reviewed baseline is `common-build/abi-v1-rc26`;
earlier baselines remain as history.

## RC24 Hosted target in-memory DEX fix

The 1.0.0-rc.24 candidate passes a writable `ByteBuffer.wrap(bytes)` to
`InMemoryDexClassLoader`; Android `DexFile.openInMemoryDexFiles` calls `array()`
on non-direct buffers, so the previous read-only wrapper failed with
`ReadOnlyBufferException`. The reviewed baseline is `common-build/abi-v1-rc24`;
earlier baselines remain as history.

## RC23 Hosted target registration diagnostics

The 1.0.0-rc.23 candidate includes the exception type and a bounded message in
`YHostedTargetRuntime` target registration failure logs. The reviewed baseline is
`common-build/abi-v1-rc23`; earlier baselines remain as history.

## RC22 Hosted target configuration key fix

The 1.0.0-rc.22 candidate allows mixed-case target configuration keys in
`YHostedTargetSpec` (letters, digits, dot, hyphen and underscore, still capped at
64 keys and 1024-character values). This fixes camelCase keys such as
`hideClipboardOverlay`, `localOnly` and `allowMetered` causing
`YHostedHookService.publish()` to abort before publishing the LSPosed rule and
target snapshot. Publish failures now log their reason under `YCommon.Hosted`.
The reviewed baseline is `common-build/abi-v1-rc22`; earlier baselines remain as
history.

## RC21 Hosted notification and UI-event enrichment

The 1.0.0-rc.21 candidate enriches the hosted notification feed record with
subtext, summary, action titles, silent/foreground-service/conversation flags and
progress metadata; body text merges big text, text lines, MessagingStyle messages
and base text while remaining redacted unless content capture is explicitly granted.
`YHostedAccessibilityService` now publishes only bounded transient-UI tokens
(`toast`, `dialog`, `popup`, `snackbar`, `heads_up`, `bubble`, `banner`,
`system_ui`, `other_ui`) with per-package/type deduplication, ignoring ordinary
clicks, scrolling and input. The reviewed baseline is `common-build/abi-v1-rc21`;
earlier baselines remain as history.

## RC20 Hosted accessibility and scope fixes

The 1.0.0-rc.20 candidate fixes hosted accessibility metadata handling: the service
reads application or service metadata with Boolean/String/Number support and falls back
to PackageManager, preserves XML-declared event types, and only adds event types when
event publishing is enabled instead of clearing `eventTypes`. `YHostedHookService`
maps `android` / `system_server` targets to the LSPosed `system` scope and adds an
explicit `requestScope(Collection<String>)` overload with validation, deduplication and
a 256-package cap. The reviewed baseline is `common-build/abi-v1-rc20`; earlier
baselines remain as history.

## RC19 Hosted interface completion

The 1.0.0-rc.19 candidate completes the hosted plugin and target SDK surface:
`YHostedServices` now delegates host-owned system settings, Root probing and Shizuku
requests through the scoped plugin instance; `YHostedTargetContext` exposes target
Context/system-service access, receiver replacement in hook chains and signed native
library loading; `YHostedTargetPayload` and `YHostedHookService` transport bounded
`.so` libraries from verified plugin extras to target processes with digest checks.
The reviewed baseline is `common-build/abi-v1-rc19`; earlier baselines remain as history.

## RC18 Compose parity completion

The 1.0.0-rc.18 candidate restores the reusable capabilities that were removed with the
native View UI as Compose components and View-free controllers: diagnostic log screen/export
hand-off, verified module updater and update screen, draggable settings panel with preference
policy, module notification/launcher entry controller, full appearance metrics (font scale,
three density levels and layout dimensions), settings catalog/screen, Compose primitives,
palette editor and a route navigator stack. It also adds the declarative `YHostedPageSpec`
plugin page contract, `YHostedPluginCompose`, managed page/capability protocols and
`plugin.launcherIcons` manifest generation. The reviewed baseline is
`common-build/abi-v1-rc18`; earlier baselines remain as history.

PersistentTaskCoordinator now reserves its canonical private journal through a
cooperative OS lock and in-process ownership check. Do not delete the .owner file
while any coordinator is active. Mixed versions not using this lock must not write
the same journal. A worker that ignores interruption retains ownership until it
actually exits; use awaitIdle off the UI thread. Observer callbacks are synchronous,
nonblocking notifications; cancellation during RUNNING or VERIFYING publication
prevents that next callback from starting, but cannot undo an operation already begun.
Network request spacing is bounded to one minute; non-shared queued cancellation
removes the job when possible. Completed reads are no longer reused by reentrant
completion callbacks. No in-flight side effects can be undone automatically.
