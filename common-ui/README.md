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
- `com.yagay.common`: `YCommonAppearance`, `YAppearancePreferences` (including JSON export/import
  and layout/font/density prefs), `YCommonUiTokens`, `CommonDiagnosticExport`,
  `CommonModuleNotification`, `YCommonModuleUpdater` (View-free release manifest/verification/
  download/installer controller), `YCommonModuleEntry` (notification/launcher entry controller),
  `YCommonPanelKeys` / `YCommonPanelPreferences`, `com.yagay.common.settings.YCommonSettingsCatalog`
  (`YSettingDescriptor` / `YSettingsCatalog`), backup/diagnostic/evidence/settings logic.

## Appearance and icons

`YCommonAppearance.from(context, prefs)` resolves theme mode, three density levels (compact/
standard/comfortable), palette/custom accent, semantic colors, font scale and nine layout
dimensions (`pagePadding`, `cardGap`, `cardPaddingH/V`, `rowHeight`, `buttonHeight`, `iconSize`,
`cardRadius`, `controlRadius`) with clamping. `YAppearancePreferences` is the single persisted
preference owner and supports validation-safe `exportJson`/`importJson`. `CommonIcons` stores the
24-unit, 1.8-stroke SVG path data rendered by Compose `YIcon` via `PathParser` + `Canvas`;
notification resources `yc_notice_*` remain for system notifications.

## Module entry and updater

`YCommonModuleUpdater` validates public GitHub release manifests (package/channel/version/tag/
size/SHA-256/signer), validates repository/asset names through `CommonReleaseValidation`, checks
at most every six hours automatically with the timestamp persisted in `ycommon_module_updater`,
downloads to `cache/module-update/`, verifies the APK with `CommonReleaseValidation.verifyArchive`,
and hands the verified APK to the system installer through the host's
`${applicationId}.update_files` FileProvider. Failures are exposed as stable
`YCommonUpdateError` codes; action failures are reported in `State.actionError` without replacing
the current phase. `YCommonModuleEntry` manages the optional notification quick entry
(settings/toggle/restart), permission forwarding with a pending-request guard, observable
listener notifications and launcher-alias visibility without View classes or dialogs; Compose
screens in `common-compose` own confirmation and feedback UI.

## Images

`YImageLoader` provides pure Bitmap/disk caching (`loadSync`, `fetchBytes`, `clearMemory`,
`clearDisk`, `cachedCount`) with memory LRU, 128 MiB/30-day disk quota, URL de-duplication and
size sampling. `YAppIconLoader.loadBitmap` returns app icon bitmaps. Compose `YHostedImage` owns
the async UI state; there are no ImageView/crop/preview View classes in this artifact.

## Localization and resources

`common-ui` ships the 10-language `yc_hosted_*` string catalog and monochrome notification/nav
drawables. Compose components consume the same string resources; the module no longer ships
native dialog, settings-page, dashboard, system-bar or theme `UiTheme` implementations.
