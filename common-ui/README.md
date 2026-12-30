# YCommonUI

Common source library derived from the Xhongguo test presentation components.
The shared module contains generic UI only. Do not add app-specific Hook code,
settings keys, business rules or diagnostics. YDouyin compiles the sources
directly. Xhongguo can opt in via -PuseSharedUi=true and a pinned, verified
source overlay. The original Xhongguo implementation remains in place and
its default build remains unchanged. No shared build needs access to a
private repository or any secret.

Both apps can use the same theme, palette, metrics, icon, switch, dialog,
card, row, toolbar and Material navigation implementation. This is a
source library, not a published AAR. Business-specific screens and policies
remain in the apps. Build and visual compatibility are separate requirements.

## Common core (1.2.1)
- CommonSettingsRow and CommonDashboardCards own standard row and dashboard geometry.
- SettingsTools and CommonExpansion own search/history, grouping, expansion and generic batch validation.
- SettingsWriter serializes application-owned durable writes and posts acknowledgements to the main thread.
- EvidenceLedger, EventJournal and ReportZip aggregate bounded events and serialize named report sections.
App-specific schema, composite setting rules, backup format, storage transport, host hooks and actual effect evidence remain separate. Xhongguo retains the legacy source path; opt-in overlay delegates generic logic to the same pinned source. No claim of a complete shared settings-screen engine yet.

## Diagnostic ZIP transport
`ReportZip.write` retains the flat layout. `ReportZip.writeTree` supports validated relative directory entries for Xhongguo, rejects traversal and file/directory collisions before writing, and preserves report names and UTF-8 contents. Report collection, redaction and host evidence remain app-owned.

## Shared settings presentation
`CommonSearchField` provides consistent themed search input, change callbacks and optional IME submit handling. `PanelGeometry` centralizes height and drag math while keeping window lifecycle, inset policy, preference bounds and host behavior app-owned.

## Shared settings editors
CommonSettingsEditors supplies themed single-choice dialogs, percentage sliders with optional default action, and validated text/integer editors. Callers retain settings parsing, saving, dependencies and transactions. Invalid input stays open; cancel does not write.

## Settings page primitives
CommonSettingsPage shares scrolling content, grouped favorite selection, and confirmation dialogs. BindingRefresh guards nested binding updates. The caller still owns routes, settings eligibility, persistence and feature state.

## Hosted page framework
`com.yagay.common.hosted.YHostedUi` is the hosted plugin page toolkit: scaffold, lazy pager, segmented filters, switch/action/value/slider/choice rows, rich list, state host, banners, metric grid, sparkline, log view, progress row, dialogs, multi-field forms and an in-view navigator. It reuses UiTheme/CommonUiComponents and keeps persistence, permissions and business rules in the plugin. See `docs/HOSTED-UI.md`. The legacy `YHostedViews` class is a thin alias.
