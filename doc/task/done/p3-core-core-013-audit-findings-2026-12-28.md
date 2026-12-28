# CORE-013 — Findings from the 2026-12-28 read-only audit

| Field | Value |
|---|---|
| Type | probe, then fix if proven |
| Status | done 2026-12-28 |
| Priority | P3 |
| Evidence | E1: code reading only; fixes proven by host tests that fail without them |
| Epic | Robustness |
| Estimate | 3 SP |
| Risk | Low |
| Dependencies | none |

## Context and evidence
- `util/PolaroidExportHelper.kt`: only `Exception` was caught around `renderFrame`, so an `OutOfMemoryError` on a large lens ended the process. Fixed in `63e97d81` (`runExportGuarded`, 3 tests).
- `model/LensWorkspace.kt`: create, rename, delete and seed ran Room on `ApplicationScope` with no catch. Fixed in `d5cada07` via `AppPersistent.runGuarded`; `LensWorkspaceGuardedTest` (5 tests, 4 fail without the guard).
- `util/UtilIconPackManager.java`: a failed pack load left `mLoaded` false, so every app icon retried the parse, and a pack removed mid-scan left `mIconPackRes` null (NPE in `tryLoadFromComponentName`). Fixed in `415ac363`; `UtilIconPackManagerLoadTest` fails without the fix.
- `UtilIconPackManager.java` asset branch returned a parser bound to a stream the try-with-resources had already closed. **Not reproduced**: the host test with a strict stream stays green on the old code. The fix (read the asset fully before closing) is kept as a defensive change only.
- `util/UtilLauncher.kt` fallback re-disables `ActFakeLauncher` right after `startActivity`. **Skipped**: enable, start HOME, disable is the common trick for forcing the launcher chooser, the system resolves the intent inside `startActivity`, and there is no device evidence it fails. Revisit only with a failing device run.

## Round 2 (ui, search, services, adt)
- `search/SearchResultAdapter.kt`: icon and shortcut loaders had no catch and freed their key after the load. Fixed in `797bd193` (`loadReleasingKey`, 3 tests).
- `model/LensWorkspace.kt` `loadAll` unguarded, `FrmApps` lens picker could `show()` while finishing. Fixed in `6b1d927c`. `LensViewHolder.refreshLensList` callback has no finishing check: not changed, no failing scenario found.
- `ui/FrmSettings.kt`: binding saved values fired `notifyAppsEdited` and the badge event. Reproduced with 3 events before, 0 after (`FrmSettingsBindNoEventTest`). Fixed in `4c777403`.
- `adt/AppDiffCallback.kt` ignored `userId`. Fixed in `3fb78b4d`.
- `LensManagementActivity` group assign/ungroup swallowed `CancellationException`. Fixed in `62107fde` by reusing `runGuarded`; no activity-level host test (cancellation semantics covered by `SafeLaunchTest`).
- Hardcoded "Select Wallpaper" chooser title. Fixed in `45c776bc` (16 locales, AI translation).

## Acceptance criteria
- [x] Polaroid OOM: red test, catch in `runExportGuarded`.
- [x] Lens workspace DB failure: red test, guarded create/rename/delete/seed, `onDone` not called after a failure.
- [x] Icon pack: failed load memoized, null resources guarded, parsers closed.
- [ ] Not done by decision: asset-stream claim (not reproduced) and the fake launcher chooser (no evidence).
