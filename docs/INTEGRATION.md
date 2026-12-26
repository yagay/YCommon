> Historical 0.x document. For new integration use [YCommon 1.x](SDK-V1.md) and [current SDK guide](FULL-SDK.md).

# YCommon consumer integration 0.8

Opt-in source-layout runtime for independent APKs; no duplicate legacy Hook engine, no mandatory resident services. Copy templates/consumer/ycommon-runtime.gradle, place ycommon-runtime.lock.json at root (repository, 40-digit commit, version, legacyHook boolean), apply after application plugin. Source checkout and SHA are verified before compilation. Java 17; SDK activation requires API 29, existing lower API application support is not removed. In legacyHook mode reuse the already pinned 0.8 legacy checkout and core primitives (including legacy AAR mode).

Manifest: add non-exported YPluginRuntimeProvider with authority ${applicationId}.ycommon.runtime; opt-in exported same-signature checked YPluginStatusProvider and YPluginEventProvider with their distinct suffixes, and YPluginSettingsActivity (user-operated, no commands). Disable URI grants. Add explicit YSuite and selected peer package queries. Add SDK_VERSION and CAPABILITIES metadata to existing entry. The bootstrap defers until the Application runs, uses app-private diagnostics, and preserves the actual Hook observation status separately from SDK startup status. Language management is opt-in: Android 13+ uses platform app locales; API 29–32 requires consumer Activity attachBaseContext wrapping for business resources. Existing hardcoded business text requires actual translations; not translated by SDK.

Process-wide Hook lease is cooperative, scoped to actual declaring class and method, held until actual physical release. Different classloaders that hook the same class coordinate through JVM platform properties. An uncooperative module, a replaced System properties object or unknown method cannot be controlled by this mechanism. No native hook is installed by YCommon itself.

YScopedDiskCache is private, bounded and non-authoritative. YAndroidStorage supports caller-owned SQLite transaction and SAF document streams; Room/DataStore consumers retain schema and migration ownership. YAndroidPrivilegeAdapters accepts application-defined allowlist and permission/backend checks, never performs authorization itself. YPluginEventProvider allows only explicitly selected same-signed peers, signals are code-only and never replace authorized authoritative data APIs. No event sharing of private content, credentials, or business records.

## Follow Common in CI without floating production inputs

`track-consumer.yml` resolves Common's main branch to one commit, validates its
version and build layout, and temporarily overlays the candidate in the
consumer's read-only build job. If every required consumer build passes, the
separate scheduled or manually launched promotion job writes only the pin files
and only while both refs are unchanged. Normal builds still read their pins.
The workflow never signs or publishes. Failed, incompatible or stale candidates
leave the current pins unchanged.

The adapters cover Xhongguo's rewrite and the YDouyin and YClipboard main
branches; this is a build recipe list, not an SDK allowlist. YDouyin must pass
both source and AAR builds and its existing mirror check before pins advance.
The caller workflow on each default branch checks daily and can be run manually
from Actions. Pin the reusable workflow itself to an immutable YCommon commit.
