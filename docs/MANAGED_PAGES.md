# Native host pages (protocol v1)

A Common consumer may expose a page through an explicit, opt-in ContentProvider
with authority `<applicationId>.ycommon.managed-page`. Use
`YManagedPageProvider` and name the permitted manager packages in the adapter.
Require a signature permission in the manifest and disable URI grants. Both the
provider and the client recheck package/signing identity. Writes are limited to
enumerated choices, carry the expected old value and installed revision, and
are rejected on update or conflict. Backends must compare and set atomically
under the same lock or transaction as their own preference editor.

Common Core owns data and transport; Common UI owns the reusable visual
components. For lean plugins depend only on Common Core. Hosts render the rows,
manage navigation and call the provider off the UI thread after a user click.
The owning app stores and applies values. This protocol carries no UI code,
commands, system grants, URLs or credentials.

v1 supports bounded status and enumerated preferences. Rich lists, editable
text, and typed business actions need their own versioned contracts. Do not
represent them as commands or route them through the preference writer.

### Compose components (rc.18)

`common-compose` owns the reusable visual components for this protocol:
`YManagedPageContent(page, modifier, onChoice)` renders status/enumerated rows and reports user
choices, and `YManagedPageDialog(page, onChoice, onDismiss, modifier)` wraps it in a bounded dialog.
Hosts still perform the actual provider reads/writes off the UI thread and keep navigation,
persistence and revision conflict handling. `YManagedPage` remains the core-only data model so lean
plugins can depend only on Common Core.

### Launcher icons

Plugins declaring `plugin.launcherIcons = true` with a generated manifest receive a generated
launcher activity/alias (`${applicationId}.PluginLauncher`) and the `YPluginLauncherActivity`
consent dialog. `YPluginLauncherIcons` reads/manages that alias (`current`, `manageable`,
`request`, `setLocal`) without disabling the whole package, and `YCommonAndroidPlugin` rejects a
manual LAUNCHER/LEANBACK_LAUNCHER declaration when managed icons are enabled. The generated host
settings activity exposes a desktop-icon switch.

### Card spacing in Compose

Use `YCard` / `YSection` for cards and `YLabel` / `YSummary` / `YSettingSwitch` / `YHostedActionRow`
for content; spacing comes from `yCommonMetrics()` (`cardPaddingH/V`, `cardGap`, `rowHeight`).
The removed native `CommonUiComponents.card` / `UiTheme.pageSummary` helper is not reintroduced.
