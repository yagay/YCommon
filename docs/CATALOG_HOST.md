# Common catalog host 0.1.30
Uses Xhongguo-style category pages, CommonGroupRenderer/scroll anchors, continuous cards and SettingsSectionRenderer, CommonSearchResults, CommonSettingsExplanation, CommonSettingsEditors, favorites and CommonSettingsTransactions. Host retains keys and validations. Existing catalog views persist across navigation. Legacy group API retained. Async save serializes writes and commits changed keys only; host calls flushDraft when leaving.

### Shared card notes

Use `UiTheme.pageSummary(text)` as a direct child of `CommonUiComponents.card(parent)` to align it with the card's action rows. Only the first child, if it is a summary, gets 6 dp of top padding. Font size, line spacing and bottom padding are unchanged. Notes outside a shared card keep their original spacing, and explicit padding overrides take precedence on their respective axes.
