# Issues and fix plan, lens-launcher 2026-12-24

Source: HEAD `a9afad13` on `dev`. Every row below was read in source or produced by a command; logs are in `evidence/`.

## [CRIT-01] Old release keystore and signing passwords sit in public git history
- Place: commit `67e7f810` (2023-03-21) added `app/keystore.jks`; `KS_PW`/`KS_ALIAS` appear in 2 commits touching `gradle.properties`. Reachable from `origin/dev`, `origin/master` and 8 `origin/release*` branches. Repo `royt93/5_lens-launcher` is PUBLIC.
- Root cause: key was tracked before it was moved to `myKeyStore`. HEAD is clean (`git grep KS_PW HEAD` = 0 files, key not tracked).
- Fact: the 2023 blob (sha256 `c67b4bbcb0f0...`) differs from the key now used for signing (`df9798291...`). Whether the 2023 key is still a Play upload or app-signing key is NOT VERIFIED.
- Impact: if still valid, anyone can sign an update that Play accepts as yours.
- Fix (owner side, already designed): `scripts/purge-keystore-history.sh`, Play Console key check, rotation. Story `doc/task/inprogress/p0-sec-sec-001-rotate-release-signing.md`. Nothing changed in this audit.
- Check: `git log --all --oneline -- app/keystore.jks`, `bash scripts/check-secrets.sh` (HEAD only).
- Evidence: `evidence/history_secret_exposure.log`.

## [MED-01] Lens-choice dialogs can show the launcher mark after a memory trim
- Place: `adt/LensAppChoiceAdapter.kt:21`, used by `ui/LensSettingsActivity.kt:253` and `ui/home/LensMenuCoordinator.java:629,666`.
- Root cause: reads `RAppsSingleton.getAppIcon(key) ?: app.icon`. `services/TaskUpdateApps.kt:47` stores `app.copy(icon = null)`, so the fallback is null once `BitmapCache` is trimmed, then `R.mipmap.ic_launcher` is drawn. Same class as the list-mode bug fixed in `a9afad13`.
- Status: from code only. Home-menu path NOT reproduced on the Pixel (icons correct after trim, see ICON-004 update); `LensSettingsActivity` path untested. CHUA XAC MINH.
- Fix: reuse `AppIconReloader` (`adt/AppIconReloader.kt`) in `getView` and refresh the row's drawable on load.
- Check: Robolectric test with an empty cache, like `AppIconReloaderTest`; then device: `am send-trim-memory ... BACKGROUND`, open the dialog.

## [MED-02] Icon-reload wiring in `AppAdapter` has no adapter-level test
- Place: `adt/AppAdapter.java:87,536`. `AppIconReloaderTest` (6 tests) covers the reloader, not the rebind guard `key.equals(mApp.getIconCacheKey())`.
- Fix: one Robolectric test that binds a row, recycles it to another app, then completes the load and asserts the first row's view is untouched.

## [LOW-01] Ad runtime paths still unproven on a device
- Late interstitial guard `isGone` (commit `605478c7`) and `InFlightGate` holding across a slow load: `doc/task/todo/p3-ads-ads-001-device-proof-of-in-flight-gate.md`. SDK bytecode shows the slow-load case is unreachable (`AdManager.showInterstitial` never waits).

## [LOW-02] No coverage report
- `app/build.gradle` has no jacoco setup, so there is no coverage number. Enabling needs a gradle edit (ask first, R20).

## [LOW-03] Lint: 20 warnings, 0 errors
- IconLauncherShape 5, CutPasteId 4 (`ui/LensSettingsActivity.kt:213,215`), UseKtx 3, NotifyDataSetChanged 2, others 1 each. Evidence `evidence/lint-results-devDebug.xml`.

## Checked, no defect
- `POST_NOTIFICATIONS` is declared and no code posts a notification. Owner decided to keep it (2026-12-14). Not a new finding; Data Safety/Play review remains the owner's call.
- Home widget does not exist (no `AppWidgetProvider`), nothing to test. `ActFakeLauncher` is toggled in `util/UtilLauncher.kt:80`.
- Test devices: `util/TestDeviceHelper.kt` registers 34 owner hashes plus the emulator id through `AdSdkInitializer.kt:53`, in every build type; hashes are not removed. `TestDeviceHelperTest` 7/7 pass.
