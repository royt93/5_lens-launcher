# Issues and fix plan, lens-launcher 2026-12-24

Source: first written at `a9afad13`, updated at `15dd811d` on `dev`. Every row below was read in source or produced by a command; logs are in `evidence/`.

## [CRIT-01] Old release keystore and signing passwords sit in public git history
- Place: commit `67e7f810` (2023-03-21) added `app/keystore.jks`; `KS_PW`/`KS_ALIAS` appear in 2 commits touching `gradle.properties`. Reachable from `origin/dev`, `origin/master` and 8 `origin/release*` branches. Repo `royt93/5_lens-launcher` is PUBLIC.
- Root cause: key was tracked before it was moved to `myKeyStore`. The key file is not tracked at HEAD. CORRECTION 2026-12-25: the earlier claim "`git grep KS_PW HEAD` = 0 files" was wrong (9 files mention the name), and `scripts/keystore-history-redact-expressions.txt` was tracked on `dev`, `master` and one task branch with both old passwords in plain text. It is now untracked and kept in `~/.config/lens-launcher/`; the values stay in old commits until the rewrite. A dry-run on a temp clone also showed the old file had a bare `#` line that made `git filter-repo` replace every `#` in every file with the REMOVED marker (580 files at HEAD). Fixed: the dry-run now changes only that one file. Incident 2026-12-25: while removing the file from `master`, a failed `git checkout` was followed by a push of `HEAD:master`, so `master` fast-forwarded from `8430da6d` to `dev` `87639021` (844 commits, none lost). Owner chose to keep `master` = `dev`. The file is gone from `master` as a result.
- Fact: the 2023 blob (sha256 `c67b4bbcb0f0...`) differs from the key now used for signing (`df9798291...`). Whether the 2023 key is still a Play upload or app-signing key is NOT VERIFIED.
- Impact: if still valid, anyone can sign an update that Play accepts as yours.
- Fix (owner side, already designed): `scripts/purge-keystore-history.sh`, Play Console key check, rotation. Story `doc/task/inprogress/p0-sec-sec-001-rotate-release-signing.md`. Nothing changed in this audit.
- Check: `git log --all --oneline -- app/keystore.jks`, `bash scripts/check-secrets.sh` (HEAD only).
- Evidence: `evidence/history_secret_exposure.log`.

## [MED-01] Lens app-choice dialog shows the launcher mark after a memory trim: FIXED
- Place: `adt/LensAppChoiceAdapter.kt` (used by `ui/LensSettingsActivity.kt` and `ui/home/LensMenuCoordinator.java`).
- Root cause: `getView` read the cache once and fell back to `mipmap/ic_launcher`; no reload (same class as the list bug `a9afad13`).
- Reproduced on the Pixel from `LensSettingsActivity` after `RUNNING_CRITICAL` (7 rows on the cat mark, `evidence/icon004_07_lenssettings_picker.png`). The Home-menu entry did not show it because `LensView` refills the cache.
- Fix: `AppIconReloader` plus `notifyDataSetChanged()` after a load. The first attempt (patch the requesting row) passed unit tests and failed on the device because `ListView` reuses row views; recorded in the story.
- Proof: `LensAppChoiceAdapterIconReloadTest` (2, mutation checked) and device screenshots `evidence/icon004_18..19`. Story moved to `done/`.
- Home-menu entry of the same adapter re-run after a trim: icons correct (`evidence/home_dialog_after_trim_3s.png`).

## [MED-02] Icon-reload wiring in `AppAdapter` had no adapter-level test: FIXED
- `AppAdapterIconReloadTest` (2 tests); removing the key check fails the first. Story TEST-009 in `done/`.

## [MED-03] The two VIP redeem codes are in public git history and ship inside every build
- Found 2026-12-25 while dry-running the CRIT-01 purge. Commit `e7373ff9` (2026-06-08) put the codes in `VipKeysTest.kt` and a doc; they are still in the history of `dev`, `master` and the old release branches. The values equal the current private config, so they were never rotated. `VIP_KEY_SECRET` and `VIP_LEGACY_30D_CODE` hold the same string.
- Read from code, not run: `VipKeys.kt` builds the redeem map from `BuildConfig.VIP_LEGACY_30D_CODE` and `VIP_LEGACY_3D_CODE`, and `ActVipManagement` grants 30 or 3 days after a local lookup. No server, no per-user limit seen in this app's code. The ad SDK behaviour on repeat redemption was not tested.
- So the codes are client-side by design: anyone can extract them from any APK, whether or not the git history is purged. The history leak adds little on top of that. Impact if abused: lost ad revenue, no user data.
- SDK read (AdmobApplovinWrapper 1.8.5, bytecode via `javap`, nothing run): `isVipByKeyActive` only compares a stored expiry (`vipByKeyUntil`, max with the auto-trial expiry) with the clock. It does not look at the code again, so VIP already granted survives a code rotation.
- Same bytecode: a redeem code is checked against `vipRedeemCodes`, then recorded in a `|`-separated list in SharedPreferences, apparently to refuse a second use on the same device. That list is on the device, so clearing app data should allow another redeem. Not run.
- MEASURED 2026-12-25 on the Pixel 7 Pro (Android 17, debug build `2026.12.24`, `am instrument` with a scratch probe that was not committed): a 3-day code was redeemed, then the app was upgraded in place (`install -r`) to a build compiled with a different `VIP_KEY_SECRET`. `isVipByKeyActive` and the SDK's internal VIP gate stayed `true` with the same expiry before, after and after returning to the original secret. So changing the secret did NOT drop an active VIP. Not tested: a release build, a Play-signed upgrade, a VIP granted by an older SDK, or the secret signing that older stored values may carry. Control: with the same secret the state was read back correctly in a new process; the first probe without priming the SDK read 0, so a read needs the SDK primed (the probe does that).
- READ 2026-12-25 on the release build (`minifyProductionReleaseWithR8`, no device touched): the VIP BuildConfig fields of `production/release` and `dev/debug` hash the same (`VIP_KEY_SECRET` non-empty, 31 characters, both legacy codes), so the release build checks the same secret as the debug build that was measured. R8 keeps `com.roy.sdkadbmob.AdManager` and `isVipByKeyActive` under their own names (8 mapping hits), so the SDK's read path is not renamed away; the secret literal is present in 2 of 3 release dex files, so it ships readable (this is the same exposure MED-03 already states). Still not measured: a release APK on a device and a Play-signed upgrade. Reading shows the code path is the same, it does not prove the stored state survives.
- Left on the Pixel: an empty `shared_prefs/loitp_admob.xml` (the SDK ledger, cleared by the probe). Other prefs files identical to the backup in `~/lens-launcher-device-backups/pixel-20261225-vip-probe/`.
- Rotation advice now: rotating the two redeem codes and/or the secret keeps existing VIP on the debug path measured here. Check a release build before rotating the secret in production.
- Rotate the two redeem codes only if the secret stays the same; that way granted VIP is kept.
- Purge: 10 lines for these codes were added to the local expressions file; the dry-run found 0 commits still holding them.
- Owner side: decide whether to rotate (new codes in `app.properties`, new build, tell anyone who was given a code). Not changed here.

## [LOW-01] Ad runtime paths still unproven on a device
- Late interstitial guard `isGone` (commit `605478c7`) and `InFlightGate` holding across a slow load: `doc/task/todo/p3-ads-ads-001-device-proof-of-in-flight-gate.md`. SDK bytecode shows the slow-load case is unreachable (`AdManager.showInterstitial` never waits).

## [LOW-02] No coverage report: FIXED
- TEST-010 added JaCoCo for the debug build type. Host tests cover 39.2% of lines (`evidence/coverage_report.xml`); device tests are not counted.

## [LOW-03] Lint: 9 warnings, 0 errors (was 20)
- Cleared by LINT-010: UseKtx, CutPasteId, UnusedResources, UseCompatTextViewDrawableXml. Two `NotifyDataSetChanged` kept on purpose (all rows change) and suppressed with a reason. Left: IconLauncherShape 5, ApplySharedPref 1, AndroidGradlePluginVersion 1, UnusedTranslation 1, PluralsCandidate 1. First-run evidence `evidence/lint-results-devDebug.xml`.

## Checked, no defect
- `POST_NOTIFICATIONS` is declared and no code posts a notification. Owner decided to keep it (2026-12-14). Not a new finding; Data Safety/Play review remains the owner's call.
- Home widget does not exist (no `AppWidgetProvider`), nothing to test. `ActFakeLauncher` is toggled in `util/UtilLauncher.kt:80`.
- Test devices: `util/TestDeviceHelper.kt` registers 34 owner hashes plus the emulator id through `AdSdkInitializer.kt:53`, in every build type; hashes are not removed. `TestDeviceHelperTest` 7/7 pass.

## Follow-up notes 2026-12-24 (late)
- BUILD-006 done: `app/build.gradle` reads `lenslauncher.privateConfigDir` from the untracked `local.properties` between the env var and the two fixed paths; an explicit setting without `app.properties` still fails the build.
- Coverage went from 39.2% to 42.26% lines (7425/17571) with `UtilLauncherTest`, `UtilAppSorterTest` and a stable measurement (the figure depended on test order before because one test read the lens list before the default lens was seeded; fixed in the test, see TEST-010). `LensView` (1668 lines), `FrmSettings`, `LensMenuCoordinator` and the Activities stay near 0% on the host; they are covered only by androidTest. Big gains would need many Robolectric UI tests; not started.
- CRIT-01 is unchanged and still the only critical item (owner side).

## [LOW-04] `ext/View.kt` is dead code
- All 19 extension functions in `app/src/main/java/com/mckimquyen/ext/View.kt` (112 lines) have no caller in `app/src/main`, `app/src/test` or `app/src/androidTest`, and no Java reference to `ViewKt`. Compiling `compileDevDebugKotlin`, the Java, unit-test, android-test and `compileProductionReleaseKotlin` tasks without the file succeeds (file restored afterwards; nothing deleted).
- Impact: none at runtime; it only inflates the uncovered-line count and APK-adjacent maintenance. `ext/SafeClickListener.kt`: 1 of 1 function also has no outside reference.
- Fix: delete the file in its own commit after owner approval, then rerun the compile tasks and the full host suite.
- Also noted, not changed: the "Icon Color (Light to Dark)" sort orders by hue, not lightness (`UtilAppSorter.sortByIconColor*`); `UtilAppSorterTest` pins the current hue order.

## [LOW-05] androidTest classes leave data on the device: FIXED; a UiAutomation crash on the A50s is open
- `LensSettingsActivityWidgetTest` (no `@After`) left lens `ui033-widget` and two `APP_PERSISTENT` rows in the app database. Found by diffing the A50s database against a backup; the three rows were removed with owner approval. Fixed in `DeviceStateGuard` (rows and lenses added during a test are removed afterwards), proven by a mutation check and a 0-row database diff on the A50s. Story TEST-011.
- `UiAutomationService ... already registered` crashed `ThermalNormalRule` and `AppAdapterFolderDialogWidgetTest` on the A50s, 6 of 6 runs in the later session, with no thermal override locked. The earlier "thermal override" reading is withdrawn (`ANDROIDTEST_A50S.md`). Cause unknown; NOT VERIFIED whether a reboot clears it. The A50s is off-limits now, so this stays open in TEST-011. 2026-12-25, one owner-approved TECNO run (KJ7, API 34, debug build, git `6aee250c`): `ThermalNormalRuleTest` + `AppAdapterFolderDialogWidgetTest`, 3 runs, 9 tests OK each, no "already registered", no ad window (`evidence/low05/`). Not reproduced: the crash was on the A50s (API 30), a different Android version, so this neither explains nor clears it. Release 2026.12.22 reinstalled from backup, sha256 matches; app data of the release install was not backed up (non-debuggable) and is reset.
- `ThermalNormalRuleTest` fails on the A50s because the device has all three animation scales at 0.0 (a standing setting), not because of the rule.

## [LOW-06] ActHome reads the lens list once, with no retry if the default lens is not seeded yet
- Place: `RApplication.java:163` seeds the default lens on `Dispatchers.IO` (`LayoutBackupIo.bootstrapWorkspace`); `ActHome.onCreate` calls `refreshLensList()` (`ActHome.java:314`), which reads once through `LensWorkspace.loadAll`. An empty list binds no page and nothing reloads it (the only other caller is `onNewIntent`, line 447).
- Proven in a test, not on a device: `ActHomeSoftKeyboardFocusHookTest` hit exactly this order, so a lens page did not bind in some runs (cause of the coverage swing, TEST-010).
- User path judged by reading the code: NOT VERIFIED on a device. The window needs a first-ever process whose first activity is `ActHome` before the seed finishes. A Play install opens `ActSettings` first, a restored backup already carries the lens rows, and a later start finds the row in Room. No such path was found; a fresh-install run on a phone was not done, because it needs a data wipe.
- Fixed on the owner's request after the audit pass: `LensWorkspace.loadAllNow()` seeds the default lens when the table is empty (test `LensWorkspaceLoadAllTest`, red before, green after; host 2020/0). Device smoke on the TECNO (fresh install, `ActHome` started first with `am start -W`): the page bound with all icons, no crash, no ad (`evidence/androidtest/tecno_acthome_fresh_install.png`). One run is a smoke, not proof the race is closed; the host test is the proof. Story: `doc/task/done/p3-core-core-011-lens-list-seed-race.md`.

## [MED-04] Night mode: navigation icons are white on a mid-light bar (S24U, 1.99:1): FIXED

- Seen 2026-12-26 on the Samsung S24 Ultra (Android 17, gesture navigation, night mode, dynamic colour): `ActSettings` and `ActVipManagement` paint the strip under the navigation bar with `colorPrimary` = `#94B8FF`, and the navigation icons stay white. Measured by `SystemChromeContrastWidgetTest` (4 of 4 runs fail, ratio 1.9888) and visible in `evidence/test004/s24u_ActSettings-mode2-orientation1-font1.08.png` (white gesture handle on light blue). Same test class as the earlier Pixel 3-button defect, which was a different colour.
- Root cause: `UIUtils.applyPrimaryBarContrast` decides "light bar, dark icons" with relative luminance above 0.5 (`LIGHT_BAR_LUMINANCE` for the status bar, `MaterialColors.isColorLight` for the navigation bar). White and black icons have equal contrast at luminance about 0.179, so any bar between 0.179 and 0.5 gets the wrong icon colour. `#94B8FF` has luminance 0.478: white 1.99:1, black 10.56:1 (computed, matches the measured ratio).
- FIXED 2026-12-26 (owner picked it): `UIUtils.prefersDarkIcons` picks dark icons when black contrasts at least as much as white, used for both bars. Test `UIUtilsIconContrastChoiceTest` (5; red before as a compile failure, then green; 2 of 2 mutations red, one of them restoring the old 0.5 cut). On the S24U, `SystemChromeContrastWidgetTest` went from 4 of 4 failing to `OK (2 tests)` after reinstalling the debug build over the old one (log `evidence/test004/s24u_contrast_after_fix.log`). Not shown by a screenshot: the uiautomation capture does not draw the system gesture handle, so the proof is the app's own appearance flag measured by that test, not a picture. Side effect to know: the status-bar icons use the same rule, so a bar between luminance 0.18 and 0.5 now gets dark status icons too.

