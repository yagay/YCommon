# common-compose

`common-compose` is YCommon's single UI stack. It depends on `common-core` and `common-ui` and
provides:

- `YCommonAppTheme` / `YCommonTheme`: persisted appearance + Material 3 color scheme, typography
  (`YCommonTypography`), shapes (`YCommonShapes`), `LocalYCommonAppearance`, and system-bar icon
  appearance. `YCommonUiTokens` is the shared spacing/size/typography contract.
- `YIcon`: Compose `Canvas` + `PathParser` renderer using `CommonIcons.resolvedPath`.
- `YCommonPages.kt` / `YCommonUi.kt`: `YPage`, `YSection`, `YCard`, `YDashboardScaffold`,
  `YSafeScreen`, rows, settings, language picker, appearance settings and common dialogs.
- `YHostedCompose*.kt`: hosted scaffold/navigation/pager/state host, rows, dialogs, schema forms,
  Compose-native date/time/color/key pickers, grids, charts, logcat/JSON/evidence/diff views,
  permission center, file explorer, download center, diagnostic center, backup wizard and update
  center. `YHostedImage` loads bitmaps through `YImageLoader.loadSync` on `Dispatchers.IO`.
- `YCommonComposeParity.kt`: pure Compose detail/choose/order/settings dialogs, diagnostic content,
  backup panel and appearance panel. Native View bridges (`AndroidView`, `YEmbeddedPage`,
  `CommonCatalogHost`, `CommonModuleUpdater`, `CommonDiagnosticPanel`) are intentionally absent.

All components are stateless or host-state driven; business rules, persistence, permissions and
navigation stay in the consuming app. See `docs/HOSTED-UI.md` for the full component list.
