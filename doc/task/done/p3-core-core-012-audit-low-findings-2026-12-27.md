# CORE-012 — Four low-severity findings from the 2026-12-27 read-only audit

| Field | Value |
|---|---|
| Type | probe, then fix if proven |
| Status | done 2026-12-27 |
| Priority | P3 |
| Evidence | E1: code reading only, none reproduced |
| Epic | Robustness |
| Estimate | 3 SP |
| Risk | Low |
| Dependencies | none |

## Context and evidence
- `services/BadgeCountReceiver.kt:43-45` drops a badge broadcast when the process cold-starts, because `RAppsSingleton.apps` is empty until the first scan commits; no `goAsync()`.
- `ActSettings.java:585,589` and `LensSettingsActivity.kt:337,357` call `ActivityResultLauncher.launch` for the document picker with no `ActivityNotFoundException` guard (other intents use `SettingsIntentHelper.startSafely`).
- `LensSettingsActivity.kt:446-470,363-375,259-266` run Room queries inside `lifecycleScope` with no exception handler; a `SQLiteException` ends the app.
- `LayoutBackup.kt:396-402` `parseV1` does not dedupe, so a hand-edited v1 file with a repeated app aborts the whole import on the unique `(LENS_ID, IDENTIFIER)` index.

## Acceptance criteria
- [x] v1 duplicate app: red test, `distinctBy` identifier in `parseV1`.
- [x] Missing document picker: `SettingsIntentHelper.launchPickerSafely` around the four launches, covered by `SafeLaunchTest`.
- [x] DB exception in lens settings: `runGuarded` and generic catches, covered by `SafeLaunchTest`; the activity wiring itself has no host test.
- [x] Badge cold start: PackageManager fallback when the snapshot is empty, helper covered by `BadgeCountColdStartTest`; `onReceive` wiring has no host test (Room write is async).
