# Common Hook core

Pure JVM source, independent of Android, LSPosed and host feature contracts. MethodIdentity preserves existing YDouyin mapping signatures; ResolutionCache bounds process-local lookups and does not cache transient exceptions; RoleDependencies computes reusable completed roles. Host APK fingerprint, DEX queries, storage, installation and effect evidence remain app-owned. Xhongguo opt-in overlay may consume these sources without deleting legacy implementation.

RegistrationGate reserves a physical registration before publication and releases only after confirmed unhook. FailureFuse is an independent latched consecutive-failure counter. No shared code invokes host methods, schedules repair, or assumes an uncertain handle has been removed.

CallbackEpoch invalidates old delayed callbacks without retaining Activity or native handles. RepairPermit admits one queued repair per logical registration and does not reset after cancellation. The owner must still validate the current generation and confirm physical unhook before reinstallation.

WeakIdentityStore retains weak identity keys, drains a reference queue, and preserves exact-revision updates. Values must never retain their keys. ReversibleValue compares current and applied scalar values before restoration; equal-valued host writes cannot be distinguished by this primitive. Android view discovery, lifecycle and setters remain host-specific.

BoundedTree provides scan-local breadth-first and depth-first traversal and bounded ancestor lookup. Rejected nodes prune subtrees, identity dedup prevents cycles, and the caller owns native child access, thread policy and matching rules. YDouyin menu keeps its 600-node/18-depth and clickable single-label constraints.

DeadlineQueue supports latest or earliest deadline policies with latest payload, identity-checked snapshot claims and owner cancellation. DirtyRootQueue retains weak roots and collapses covered descendants; ResourceNameIndex caches successful lookups by Resources identity. YDouyin preserves PlaybackPulse latest-deadline semantics and coalesces menu layout hints to one pending frame; Xhongguo optional overlay retains earliest-deadline and existing scan policy.

ApkInventory shares ordered base/split enumeration, bounded central-directory DEX inspection, SHA-256 metadata identity (schema, package, version, update time, reset token, file metadata and DEX CRC). Fingerprint migration intentionally invalidates old caches once. No DEX decompression or signature-authenticity claim. Failed inventory disables YDouyin persistent cache; host-specific resolution remains separate.

DiscoveryEvidence provides common terminal/retryable outcomes and a bounded deduplicating per-role pool. Overflow invalidates the entire pool; ambiguous evidence is never resolved by arbitrary ordering. YDouyin keeps its strict raw DexKit candidate-count policy; Xhongguo keeps its distinct structural candidate policy and live validators. Parser, role queries and retry scheduling remain host-specific.

EvidenceAssessment separates observed discovery/registration/trigger/effect from historical error, isolation, recovery and blocked flags. Callers must supply direct feature APPLIED evidence, never infer effect from a shared route. YDouyin reports live guard counts conservatively and logs queued/registered repair transitions; Xhongguo optional feature report classifies current-version snapshots without altering JSON schema. No new user content or identifiers are collected.

IdentitySlot owns exact reference requests across replacement and death callbacks, preserving host/service-specific selection policies. ConfigDelta compares snapshot key presence and values and supports exact/prefix subscriptions. Xhongguo uses both in the optional overlay; YDouyin uses IdentitySlot in its optional framework service adapter. Storage ownership and remote replica policy remain separate.

CallbackBoundary classifies recoverable module errors and isolates diagnostic failures. It must never surround a native call. Caller-owned fuse thresholds, retry scheduling, cleanup and registration remain separate.

## YDexEngine (opt-in, source and hook AAR)

`com.yagay.hook.dex` adds one process/classloader-scoped engine while retaining all existing APIs. No new native library or mandatory Android/LSPosed dependency is bundled. Use the optional common-dexkit typed backend and provide the framework-specific registration adapter. The existing `ApkInventory`, `SharedHookDispatch`, `RegistrationGate`, `FailureFuse`, `CallbackBoundary`, and `CommonFeatureDiagnostics.Stage` remain the primitives.

| Responsibility | Implementation |
| --- | --- |
| DexCore | one lazy session per code APK (base/splits, all classes*.dex); reuse across rules, close after reload |
| DexMatcher | independent structural evidence categories, weighted candidates, threshold and winning margin, duplicate rejection |
| DexCache | private atomic per-rule descriptor file, APK/backend/rule identity, exact live validation, force rescan |
| HookManager | universal resolver first, dynamic method lookup second; one physical registration per exact Method |
| HookVerifier | live validator, explicit trigger and effect counts (not inferred from registration) |
| HotReload | replace/disable/remove rule snapshots; same revision keeps live lease; forced reload rescans |
| CrashGuard | per-rule consecutive recoverable failure fuse, gated old callbacks, uncertain release blocks replacement |
| DexDiagnostics | existing diagnostic stages, cache/scan duration/outcome, snapshot, CommonProcessLog adapter |
| ProjectAdapter | process/project identity, loader and bounded APK inventory |

### Consumer integration

1. Construct `YDexEngine.ProjectAdapter.inspect(...)` on the installed target APK path and its splitSourceDirs; use a private cache directory. Construct another adapter/engine when target APK identity or target classloader changes. Metadata fingerprints detect normal package changes, not malicious modifications.
2. Use `new YDexKitBackend()` from common-dexkit on an owner worker. Supply actual DexKit `FindMethod` query objects. An alternate self-developed parser can implement `DexCore.Backend`; it must provide complete results or throw. No parser fallback is silently assumed.
3. Prefer `DexCore.Query.byFeatures(primary, probes)`: every probe is a real independent query keyed by a verified structural feature (e.g. SIGNATURE, CALL_GRAPH, OPCODE, FIELD_ACCESS). Each query must be narrowed to a relevant component; a bounded overflow is an error, not a partial match. Alternatively `new DexCore.Query(query, data -> evidence)` lets a consumer inspect actual MethodData. Never award evidence for a feature not inspected or matched.
4. Create a `DexMatcher.Policy` requiring at least two independent structural categories, threshold and winning margin. Each rule also needs an exact runtime method predicate (owner/loader, parameter and return types, modifiers, etc.). Strings alone cannot satisfy the core policy. Use a stable universal resolver for genuinely stable APIs.
5. Construct `YDexEngine<C>` with the adapter, backend, cache, installer, diagnostic sink, candidate limit and consecutive failure limit. The installer bridges the supplied callback to the desired LSPosed before/after phase. It must not call the original method through the engine: original invocation remains framework-owned. Use separate phase-specific engine scopes/adapters where necessary. Return a real unhook handle; if installation throws it must not leave a physical hook behind. Never expose private host content in diagnostics.
6. Feed a trusted collection of `YDexEngine.Rule<C>` into `reload(rules, false)`. Revision is an explicit contract: change it whenever query, structural validation, scoring, priority or action semantics change. Rule IDs must be unique per engine. Disable/remove a rule to gate it immediately; use `reload(rules,true)` for a forced rescan or explicit fuse reset. Sync calls may scan: schedule off UI thread unless the host requires early registration. Already-running callbacks cannot be rolled back.
7. The action reports true only on explicit feature effect evidence; the engine never calls host methods or guesses visible results. Host owns actual pre-render mutation, rollback of applied UI changes, configuration transport/authentication and device validation. Fuse isolates recoverable module callback exceptions, not process-level native crashes, VM errors or original host exceptions. An unchanged isolated rule remains latched until disabled, revision changed or force reset.

See `tests/YDexEngineTest.java` for the full executable fake backend and registration adapter. The DexKit native implementation and LSPosed runtime integration require device validation; JVM tests do not provide that evidence.

## YLogEngine — standard diagnostics for all Y apps

The opt-in `com.yagay.hook.log.YLogEngine` is JVM-only; no LSPosed, root, Shizuku, or native dependency is loaded by ordinary apps. It reuses CommonProcessLog, CommonDiagnosticText, and existing diagnostic stages. Legacy constructors and methods remain. See `tests/YLogEngineTest.java`.

### Consumer integration

- Initialize one engine per process with a dedicated app-private root, project ID, process ID and PID. Logs live in the `ylog-v1` subdirectory. Use the same authorized directory for processes of the same project/UID. Cross-UID host logs require a separately authorized consumer-owned transport; the library never reads another app's private directory by itself.
- Call `installCrashCapture()` where the application owns default-handler registration. The previous handler is always delegated to; synchronous crash records omit messages and store only exception classes and stack frame identifiers. Native crashes, ANRs, forced kills, disk exhaustion, OOM and unfinished asynchronous writes are not guaranteed recoverable. Do not replace an existing framework handler without checking its contract.
- In Android apps, use `CommonLogLifecycle(application, engine::lifecycle).start()` for lifecycle events. Explicitly close it when its owner ends. Process stop is best effort, not a guaranteed Android callback.
- Log only code-defined event IDs and numeric results: `task`, `network`, `privilege`, `setting` or `event`. Actual instrumented operation results are supplied by the consumer. Do not supply input text, credentials, clipboard, HTTP headers/bodies, URLs or file contents. INFO/WARN/ERROR enabled by default; DEBUG and NETWORK metadata are separately opt-in through `configure`.
- For LSPosed use `engine.hookDiagnostic()` as YDexEngine's Diagnostic argument. The adapter records discovery/match/registration/trigger/effect/error stages and selected safe cache/scan status. Register `CommonFeatureDiagnostics.report(...)` and `CommonRuntimeSnapshot` as content-free report providers with `registerSection`. No visible feature success is inferred from hook registration.
- Use `engine.snapshot()` on a worker thread for ZIP and viewing. It flushes accepted local queue entries (not fsync), collects at most 32 recent per-process 128 KiB tails, merges up to 4000 timestamped lines into a 256 KiB timeline, and attaches up to 16 explicitly registered 128 KiB report sections. Each active session rotates at roughly 2 MiB per part, retaining up to eight files; older logs are cleaned on writer startup/rotation after 24 hours. A report includes flush status; multi-process snapshots are best-effort, not transactional.
- Use `engine.clearHistory()` for explicitly confirmed history deletion. It flushes the current process then deletes matching logs in the dedicated directory; other processes may concurrently write new records. Do not treat it as a secure erasure mechanism. Close the engine and optionally wait with `awaitClosed` on a worker.

### Shared diagnostic screen / ZIP

In the UI artifact, Compose screens render diagnostic logs with
`YCommonDiagnosticScreen(snapshot = engine::snapshot, onClear = engine::clear, onExport = ...)` (or
`YCommonDiagnosticDialog` / the simpler `YCommonDiagnosticPanelContent`). The export callback
launches `CommonDiagnosticExport.createExportIntent()`; on user-selected content URI, call
`CommonDiagnosticExport.writeExport(context, uri, engine::snapshot)` on a worker and report
success/failure. This uses the existing ReportZip implementation. The UI AAR remains independent of
the hook AAR via functional ports. The old native `CommonDiagnosticPanel.show(...)` dialog was
removed in rc.17; rc.18 provides the filter/clear/export Compose screen instead.

The generic library cannot automatically instrument arbitrary HTTP clients, root/shizuku operations, or arbitrary background tasks: project adapters supply operation IDs/results. No global logcat scraping or sensitive payload capture. Textual redaction is defense in depth, not an anonymization guarantee.

### Diagnostic export coverage (0.2.32+)

Call `setBuildInfo(appVersion, appBuild, libraryVersion)` with stable
compile-time identifiers if available; existing callers export `unknown`.
The ZIP manifest reports eligible, included, capped, unreadable and
tail-limited log files, timeline/report cutoffs, and cumulative local queue
rejections or unconfirmed disk writes. `local_flush=true` does not mean
that all records were captured; remote writers are not flushed by this operation.
Consumers must never supply user/device identifiers as build metadata.


### 0.3.0 lifecycle additions

Run reload and repair scheduling on the owning worker. A failed replacement lookup keeps
an existing revision only within the same immutable project/APK scope. Physical release
uncertainty blocks replacement; old callbacks are gated. Configure repair with a real
asynchronous scheduler, or leave disabled by default. StartupRecovery is an optional
private startup marker; repeated interrupted starts suggest safe mode, not proof of
a crash or evidence that any particular feature caused one.

Log full-history export is opt-in and bounded by explicit byte budget; quick export is
unchanged. Use ownSection to release report suppliers. Use generated trace IDs and
code-defined operation IDs; never log user content. Full export and persistence are
worker-only. Native crash, ANR and cross-UID transport remain consumer responsibilities.

The five published methods SharedHookDispatch.subscribe and YDexEngine.reload,
snapshot, registrations and close intentionally no longer carry the JVM synchronized
modifier. Their descriptors and return types are unchanged. Registry transitions use
explicit reservations; overlapping transitions fail rather than wait on external framework
work. Callers must not rely on locking the engine object's monitor. The ABI inventory
records this narrow intentional change, while continuing to protect all other declarations.
