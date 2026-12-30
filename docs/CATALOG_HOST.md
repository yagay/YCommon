# Common catalog presentation (Compose)

rc.17 removes the native `CommonCatalogHost` / dashboard View implementation. The reusable,
View-free pieces remain in `common-ui` and are consumed by Compose screens in `common-compose`:

- `CommonCategories` — canonical category titles, icons, sections and `validate(routes, expected)`.
- `CommonCatalogPresentation` — checkbox eligibility, detail text composition and stable icon aliases.
- `CatalogStateHolder` — committed/draft values, dirty state and edit revision.
- `CatalogSearchEngine` / `CatalogSearchIndex` — query matching over lightweight text entries.
- `SettingsPosition`, `SettingsTools`, `CommonSettingsTransactions`, `CommonSettingSchema`,
  `CommonSettingsPolicy`, `CommonSettingsStore` — route ordering, matching, transactions and storage.

Hosts own keys, defaults, validations, persistence and feature state. Compose screens should use
`YPage`, `YSection`, `YCard`, `YActionRow`, `YSettingSwitch`, `YSettingAction`, `YSearchField`,
`YAppearanceSettings` and the hosted components from `docs/HOSTED-UI.md`; the shared theme,
spacing tokens (`YCommonUiTokens`) and appearance (`YCommonAppearance`) keep cards and rows aligned.

The old `UiTheme.pageSummary` / `CommonUiComponents.card` native alignment contract was removed with
the native View UI. Compose card content uses `YCommonUiTokens.CardPaddingH` / `CardPaddingV` and
`Arrangement.spacedBy(YCommonUiTokens.CardGap.dp)` for consistent spacing.
