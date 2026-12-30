# Common catalog presentation (Compose)

rc.17 removes the native `CommonCatalogHost` / dashboard View implementation. rc.18 provides the
replacement Compose setting catalog and screen while keeping View-free logic in `common-ui`:

- `CommonCategories` — canonical category titles, icons, sections and `validate(routes, expected)`.
- `CommonCatalogPresentation` — checkbox eligibility, detail text composition and stable icon aliases.
- `CatalogStateHolder` — committed/draft values, dirty state and edit revision.
- `CatalogSearchEngine` / `CatalogSearchIndex` — query matching over lightweight text entries.
- `SettingsPosition`, `SettingsTools`, `CommonSettingsTransactions`, `CommonSettingSchema`,
  `CommonSettingsPolicy`, `CommonSettingsStore` — route ordering, matching, transactions and storage.
- `com.yagay.common.settings.YSettingsCatalog` / `YSettingDescriptor` / `YSettingsSection` /
  `YSettingsCategory` — declarative settings metadata (type, choices, slider range/step/unit,
  dependencies, status/conflict, favorite/pinned, module override, notice, keywords).
- `com.yagay.common.compose.YCommonSettingsScreen` — search, category/favorite chips, dependency and
  unavailable states, bulk enable/disable with select-all/clear, save failure retry, `writeGuard`,
  read-only reason, `valueFormatter`, choice/text dialogs and slider rows.
- `YCommonSettingsPanel` / `YCommonPanelState` — bottom/center/full-height panel policy, drag resize,
  remembered height, scrim and outside dismissal (`YCommonPanelPreferences`).
- `YAppearancePreferences` + `YCommonAppearance.metrics()` — runtime font scale, three density
  levels and nine layout dimensions exposed through `LocalYCommonMetrics`.

Hosts own keys, defaults, validations, persistence and feature state. Compose screens use `YPage`,
`YSection`, `YCard`, `YActionRow`, `YSettingSwitch`, `YSettingAction`, `YSearchField`,
`YCollapsibleSection`, `YHostedAccordion`, `YAppearanceSettings` and the hosted components from
`docs/HOSTED-UI.md`; the shared theme, metrics (`yCommonMetrics()`) and appearance
(`YCommonAppearance`) keep cards and rows aligned.

The old `UiTheme.pageSummary` / `CommonUiComponents.card` native alignment contract was removed with
the native View UI. Compose card content uses `yCommonMetrics()` values (default:
`YCommonUiTokens.CardPaddingH` / `CardPaddingV`) and `Arrangement.spacedBy(metrics.cardGap.dp)` for
consistent spacing.
