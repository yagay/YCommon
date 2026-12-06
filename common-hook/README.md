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
