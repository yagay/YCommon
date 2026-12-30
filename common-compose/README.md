# common-compose

`common-compose` is YCommon's single UI stack. It depends on `common-core` and `common-ui` and
provides:

- `YCommonAppTheme` / `YCommonTheme`: one shared theme host with persisted appearance, Material 3
  color scheme, typography (`YCommonTypography` / scaled by `fontScalePercent`), dynamic shapes,
  `LocalYCommonAppearance`, `LocalYCommonMetrics` / `yCommonMetrics()` and system-bar icon
  appearance (API 30+ controller, API 29 legacy flags). `YCommonUiTokens` holds default values;
  every Compose screen and hosted component reads runtime metrics through `yCommonMetrics()` and
  the `yCommonCardGap()` / `yCommonLabelGap()` / `yCommonIconSize()` helpers.
- `YIcon`: Compose `Canvas` + `PathParser` renderer using `CommonIcons.resolvedPath`.
- `YCommonPages.kt` / `YCommonUi.kt`: `YPage`, `YSection`, `YCard`, `YDashboardScaffold`,
  `YSafeScreen`, rows, settings, language picker, full appearance settings (theme, density, palette,
  font scale, layout dimensions) and common dialogs.
- `YCommonSettingsScreen.kt` / `YCommonSettingsPanel.kt`: settings catalog screen (search,
  categories/favorites, dependencies/status, eligible-only bulk enable/disable, save retry,
  reactive writeGuard, default read-only banner, valueFormatter) and draggable settings panel with
  mode/height/scrim/outside-dismiss persistence, key-filtered preference reload and safe-area/IME
  padding.
- `YCommonDiagnostics.kt`: diagnostic log screen/dialog (`YCommonDiagnosticFilter` token-boundary
  level filter, streaming bounded tail + total count, source/query filters, clear confirmation,
  export callback, single scroll container).
- `YCommonUpdateScreen.kt` / `YCommonModuleEntryScreen.kt`: verified module updater UI backed by
  `YCommonModuleUpdater` (stable error codes, non-fatal action errors, default auto-check in
  dialog), and lifecycle-aware module notification/launcher entry settings backed by
  `YCommonModuleEntry` (observable changes and pending-permission guard).
- `YCommonPrimitives.kt` / `YCommonPaletteEditor.kt`: label/summary/pill/button/iconButton/divider/
  switch/choice/anchorMenu/floatingPanel/accordion primitives and palette/custom HEX dialogs.
- `YHostedCompose*.kt` / `YHostedNavigator.kt` / `YHostedPluginCompose.kt` / `YManagedPageCompose.kt`:
  hosted scaffold/navigation/pager/state host, rows, dialogs, schema forms, Compose-native
  date/time/color/key pickers, grids, charts, logcat/JSON/evidence/diff views, permission center,
  file explorer, download center, diagnostic center, backup wizard, update center, route stack
  navigator, declarative plugin page renderer and managed page renderer.
- `YCommonComposeParity.kt`: pure Compose detail/choose/order/settings dialogs, diagnostic content,
  backup panel and appearance panel. Native View bridges (`AndroidView`, `YEmbeddedPage`,
  `CommonCatalogHost`, `CommonModuleUpdater`, `CommonDiagnosticPanel`) are intentionally absent.

All components are stateless or host-state driven; business rules, persistence, permissions and
navigation stay in the consuming app. See `docs/HOSTED-UI.md` for the full component list.
