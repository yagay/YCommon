# 0.20.0 experimental — SDK stability integration

This integration spans roadmap topics 0.15–0.20; it does not assert that every
roadmap item or real-device scenario is complete. No YSuite or caller registry is required.

- **Permissions:** `registerOwned` provides identity-safe broad adapter leases and
  `capabilities` reports missing versus failed probes and exact-operation selection.
  No new privilege granting or command paths; callers still own authorization.
- **DEX:** cache reads are bounded, reject symlinks and malformed UTF-8;
  scans check interruption between APKs and candidates. Native calls are not guaranteed interruptible.
- **Configuration:** participating SDK writers use a cooperative lock and disk CAS.
  `STALE` also means the lock was busy; refresh and retry from a worker.
  Older SDKs do not honor the lock, so mixed-version writers must keep one authoritative process.
  Never delete the lock file while writers are active.
- **Tasks:** optional `CheckpointControl` persists an opaque non-secret reference with
  progress in the same atomic journal. Use it only after durable owner-side business checkpoints.
  Interrupted work remains reviewable, and explicit confirmed resume is still required.
  Existing YTA1 journals are read; YTA2 is written only while checkpoints exist.
  Older SDKs cannot read YTA2, so an SDK downgrade needs a reviewed migration/export.
- **Backup:** YBI1 exact increments include additions/changes/deletions, project/schema,
  and canonical base/target hashes. A wrong base or wrong result cannot be applied.
  Use YBE1/YBE2 authentication for transport, then validate business schema and use the
  existing restore transaction. Original merge-only delta() and backup formats remain.
  This is a bounded in-memory record delta, not a large-database block snapshot store.
- **UI:** `YWindowInsets.bind(root,Sides)` applies only selected owned edges and passes
  original insets to children. Child containers must not own the same edges.
- **Networking:** cancellation of a queued non-idempotent request prevents execution
  if it has not started; shared read cancellation stays per subscriber. In-flight effects
  cannot be undone or assumed absent.
- **Performance:** fixed latency buckets with atomic window drain; no sampling thread.

## ABI gate

The modular baseline was extracted from CI run 51938587943 artifact 17908227955
(commit 268caa33f81cf0d38e41da7ee036159e169ebaa0), whose ZIP SHA-256 is
c80f9b33084f44e7978f695faff2f2c2d2b67b70d4057229c02698f8cad1130c.
It covers 9 published AARs, 470 classes and 3713 declarations; Kotlin/JVM
public/protected declarations are checked, excluding generated R/BuildConfig and
anonymous numeric nested classes. Each signature is hashed to 128 bits.
Existing legacy ABI and Maven ownership/metadata checks remain enabled.
This is a conservative JVM declaration gate, not a behavioral guarantee or
a complete Kotlin metadata, resource, Gradle plugin or native ABI comparator.

## 1.0 gate

Do not mark the SDK stable without real-device evidence for API 102 LSPosed,
Root/Shizuku authorization and failure, OEM power/lifecycle, and version
migration, plus a reviewed stable resource/Kotlin and API contract.
A full release is not created by this integration.
