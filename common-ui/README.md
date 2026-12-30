# common-ui

`common-ui` is the View-free shared foundation for the Compose UI stack. It contains no
`android.view.View` / `android.widget` UI, Material Components or RecyclerView dependencies.

## Shared models and data

- `com.yagay.common.hosted`: `YHostedTone`, `YHostedModels` (`YHostedMetric`, `YHostedKeyValue`,
  `YHostedAction`, `YHostedListItem`, `YHostedFormField`, `YHostedPickerOption`, `YHostedFormat`),
  `YHostedV2Models` (navigation, media grid, schema form, permissions, charts, logs, evidence,
  file/download/backup/update models).
- `com.yagay.common.ui`: `CommonIcons` path registry (`ids`, `supports`, `pathData`, `resolvedPath`,
  `notificationIcon`), `UiPalette`, `CommonCatalogPresentation`, `CommonCategories`,
  `CatalogStateHolder`, `CatalogSearchEngine`, `CatalogSearchIndex`, `CommonDetailDialogs`
  (`Detail`/`Option` data models only).
- `com.yagay.common`: `YCommonAppearance`, `YAppearancePreferences`, `YCommonUiTokens`,
  `CommonDiagnosticExport`, `CommonModuleNotification`, settings/backup/diagnostic/evidence logic.

## Appearance and icons

`YCommonAppearance.from(context, prefs)` resolves theme mode, compact density, palette/custom
accent, semantic colors and derived soft/outline colors. `YAppearancePreferences` is the single
persisted preference owner. `CommonIcons` stores the 24-unit, 1.8-stroke SVG path data rendered by
Compose `YIcon` via `PathParser` + `Canvas`; notification resources `yc_notice_*` remain for
system notifications.

## Images

`YImageLoader` provides pure Bitmap/disk caching (`loadSync`, `fetchBytes`, `clearMemory`,
`clearDisk`, `cachedCount`) with memory LRU, 128 MiB/30-day disk quota, URL de-duplication and
size sampling. `YAppIconLoader.loadBitmap` returns app icon bitmaps. Compose `YHostedImage` owns
the async UI state; there are no ImageView/crop/preview View classes in this artifact.

## Localization and resources

`common-ui` ships the 10-language `yc_hosted_*` string catalog and monochrome notification/nav
drawables. Compose components consume the same string resources; the module no longer ships
native dialog, settings-page, dashboard, system-bar or theme `UiTheme` implementations.
