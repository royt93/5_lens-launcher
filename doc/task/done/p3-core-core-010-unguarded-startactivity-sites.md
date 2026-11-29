# CORE-010 — Two startActivity sites without a guard (read, not reproduced)

| Field | Value |
|---|---|
| Type | fix |
| Status | done 2026-11-29 (host tests; one call site has no test of its own) |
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

## Result (2026-11-29)
- New `SettingsIntentHelper.startSafely(Context, Intent)` (same contract as `startIfResolvable`: false when nothing resolves, or on `ActivityNotFoundException` / `SecurityException`).
- `Context.launchSystemSetting` now returns Boolean through it. It has NO caller in `app/src/main` (only a test used it), so this is a hardening of unused code, not a user-visible fix.
- `ActVipManagement` privacy link goes through it and shows `error_app_not_found` when it fails. This is the only user-facing change.
- Tests (`SettingsIntentHelperTest`, 4 new, Robolectric): handler exists / none / refuses, plus `launchSystemSetting` with no handler. RED on the old body of `launchSystemSetting` (`expected:<false> but was:<true>`), GREEN after; the old `launchSystemSetting` test in `ActivityKtUriTest` had to register a handler because the function now checks first.
- Host: `testDevDebugUnitTest lintDevDebug --rerun-tasks` 1883 tests, 0 failures, lint 16 baseline warnings.
- NOT covered: the `ActVipManagement` privacy link itself has no test (the Activity calls `AdManager` in `onCreate`, so a Robolectric launch was not attempted); it relies on the helper being tested. No phone run.
