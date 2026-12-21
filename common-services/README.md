# Optional common-services (0.3.0)

Source-only, host-neutral; depends on common-hook. Pin this source tree and its manifest
with the same commit as the base libraries. It is deliberately not compiled into either
base AAR. Consumers include only the mechanisms they actually use.

- PrivilegeCoordinator: explicitly ordered capability adapters. The root force-stop
  adapter reuses CommonRootCommand, checks current user and confirmation. LSPosed,
  Shizuku, accessibility and Android integrations register their authorized adapters;
  no library attempts to acquire privileges or bypass platform permission.
- PersistentTaskCoordinator: bounded private journal, detached worker pool, observed
  progress, pause/cancel, explicit resume, operation verification. Single authoritative
  writer process required. Interrupted operations enter NEEDS_REVIEW rather than being
  blindly replayed. Android WorkManager/foreground-service policy is app-owned.
  Task reference is an opaque code-defined ID; no credentials or raw payloads.
- RequestCoordinator: bounded per-service concurrency, deduplicated reads, spacing,
  explicit retry policy. Account scope and auth revision are part of the key. Only
  explicitly idempotent requests retry or deduplicate. Operation owns real transport,
  network timeout and cancellation checks; never include passwords or tokens in keys.
- ScopedCache: bounded TTL/LRU memory cache, explicit scope/revision invalidation.
  Permanent history and application databases are not cache entries.
- BackupCoordinator: bounded versioned envelope, per-record SHA-256, merge-only
  delta, preview, sequential migration, confirmed transactional restore and optional
  password-authenticated envelope. The consumer owns durable database transaction,
  transport, conflict policy and password lifecycle. Deltas do not represent deletions.

No automatic consumer migration, mandatory AAR dependency or resident service.
