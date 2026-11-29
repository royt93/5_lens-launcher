# CORE-010 — Two startActivity sites without a guard (read, not reproduced)

| Field | Value |
|---|---|
| Type | fix |
| Status | todo |
| Priority | P3 |
| Evidence | by reading only; no crash reproduced |
| Epic | Robustness |
| Estimate | 1 SP |
| Risk | Low |
| Dependencies | none |

## Context and evidence
`ext/Context.kt:42` (`launchSystemSetting`) and `feature/vip/ActVipManagement.kt:208` (privacy policy link) call `startActivity` with no `try`; the sibling `openUrlInBrowser` and `AppAdapter` rows already catch. Same class of defect as the timer crash (`SecurityException` / `ActivityNotFoundException`), but these need a phone with no settings/browser handler or a refusing one. `SettingsIntentHelper.startIfResolvable` (d31c6842) is the existing helper.

## Acceptance criteria
- [ ] Route both through the helper (or a try/catch) with the "app not found" toast.
- [ ] Robolectric test with a refusing host, red before, green after (pattern of `SettingsIntentHelperTest`).
