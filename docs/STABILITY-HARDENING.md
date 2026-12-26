> Historical 0.x document. For new integration use [YCommon 1.x](SDK-V1.md) and [current SDK guide](FULL-SDK.md).

# Compatibility-first stability hardening

The root and historical common-build entrypoints share publication configuration and repository paths.
Both retain the optional-module switch. The modular Hook AAR now consumes the same consumer rules
as the legacy Hook AAR. The previous Kotlin-only refactor changed Java functional interface descriptors and moved
CommonSettingRules to another package, causing the main branch's UI build to fail. Existing
public signatures and package names are restored from the preceding compatible implementation.
New independent catalog/Compose/Flow components are retained. The Core staging task again
runs before compilation; the previous main instrumentation build omitted shared Java sources.

Process-local service and diagnostic contributor leases are generation-specific. Closing an old
lease again cannot remove an identical replacement. Configuration replicas publish status before
notifying observers, outside the monitor; already-started notification callbacks may finish after
close. Configuration file reads are bounded even if a file changes after a metadata check.

Persistent tasks invalidate execution controls when execute returns, fail closed on journal errors,
and pass the actual VERIFYING snapshot to the verifier. The verifier remains responsible for
proving business completion. A bad or mismatched privilege backend result is reported as unconfirmed;
the coordinator does not replay the operation on a second backend.

Forced DEX reload resets the bounded repair-attempt budget. It does not reset uncertain physical
registrations or make native crashes recoverable. Flow bridges report event-buffer overflow rather
than silently losing an event; clients must re-read authoritative state before resubscribing.
YPerformance.measure is an opt-in timing helper for caller-owned operations.

Run tests/run-common-tests.sh, legacy AAR assembly and common-build/check_api.py, modular Maven
publication and common-build/check_sdk.py, and the existing Android runtime fixture before release.
No consumer repository or installed APK is modified by this change.
