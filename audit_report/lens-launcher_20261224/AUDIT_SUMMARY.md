# AUDIT_SUMMARY, lens-launcher (`com.mckimquyen.lenslauncher`), 2026-12-24

Source HEAD `44fcfd70` on `dev` (updated after the follow-up work; first written at `a9afad13`). Version 2026.12.24 (20261224). Judged only from source and commands; logs in `evidence/`.

## Readiness score: 74/100 (recomputed 2026-12-25)

The first pass headline said 78, but its four parts (26+14+18+13) add to 71, so 78 was not supported. The parts below are re-scored from this audit's evidence and add to the headline.

- Test health 27/30: 2145 host tests, 0 fail, 0 skip; related androidTest run on the A50s: 73 passed, 0 failed (`ANDROIDTEST_A50S.md`).
- Release security 14/30: HEAD and signing are clean, but a 2023 key and passwords stay in public history (CRIT-01).
- Ads and test devices 18/20: 34 owner hashes kept in every build type; the ad seen on the Pixel was labelled Test Ad.
- Runtime 15/20 (was 13; adds Pixel whole-`ui` package twice, A11Y-003 device classes, TECNO fresh-install smoke; still no real TalkBack session and no release-build run this pass): Pixel cold start 767 ms, no crash; ICON-004 fix proven on the device after a forced memory trim; no gesture run, no release build.
- Coverage (host tests only), rerun 2026-12-25 after the extra LensView, UtilLauncher, UtilAppSorter and layout-backup tests: 51.07% lines (9012/17646), 47.90% branches (5178/10810), one run. First pass: 42.26% lines (7425/17571), 39.7% branches (4251/10718), identical in 5 of 5 runs of `createDevDebugUnitTestCoverageReport` (about 80 s) with one shared JVM, `LensView` 233 lines each time. The earlier swing (7011 / 7387 / 7422 lines) came from `ActHomeSoftKeyboardFocusHookTest` reading the lens list before the default lens was seeded on a background thread, so no lens page bound in some orders; fixed in the test (seed first, assert a page is bound) and the `forkEvery = 1` workaround was removed. `evidence/coverage_report_stable.xml` is the older 42.04% run; `evidence/coverage_report.xml` is the first 39.2% run. Not measured: device coverage, release AAB (owner builds it; the fix `a9afad13` is in no AAB yet).

## What is not done (read this before trusting the score)

- Score was recomputed on 2026-12-25 (74/100). Security stays 14/30 until CRIT-01 is applied for real.
- CRIT-01 (2023 key and passwords in public git history): the purge script was dry-run on a throwaway clone only (0 keystore commits and 0 plaintext KS_ values left there); the real history is untouched and the force-push is the owner's step.
- Most feature rows are MOT PHAN because their androidTest classes were not run as a full suite (owner policy: related classes only). The full 1198-test suite was not run.
- API 30 loading fix of `DeviceStateGuardTest` is checked by bytecode only; no API 30 device was available.
- `UiAutomationService already registered` on the A50s is unexplained (LOW-05).


- Signing key `df9798291...` is untracked, git-ignored and identical to the copy in `myKeyStore/com.mckimquyen.lenslauncher/keystore.jks`.
- All secrets (signing, AdMob, AppLovin, VIP) are read by `app/build.gradle` from `myKeyStore/.../app.properties` (21 keys, values not printed). Env var `LENSLAUNCHER_PRIVATE_CONFIG_DIR` wins, then `lenslauncher.privateConfigDir` in the untracked `local.properties` (BUILD-006, done).
- Real AdMob IDs are not in source; the only `ca-app-pub` literals are Google's sample IDs in debug (`app/build.gradle:73,191-194`).
- `TestDeviceHelper` keeps the 34 owner hashes plus the emulator id for debug and release; none removed. `TestDeviceHelperTest`: 7/7.
- CRIT-01: old key and passwords in public history. CHUA XAC MINH whether the 2023 key is still valid. Not changed here.

## Feature tree and matrix

Status uses only evidence from this session: a passing test class (host) or a screenshot or log.

| Feature | Status | Risk | Evidence |
|---|---|---|---|
| Lens rendering (`views/LensView.kt`) | MOT PHAN | LOW | host tests pass (`LensRenderingContractTest`, `DepthOfFieldTest`); fisheye drawing not looked at in this run |
| Multi-lens workspaces | MOT PHAN | LOW | `LensWorkspaceDaoTest` pass; pager test is androidTest, not run |
| App list and ActHome | ON DINH | LOW | `AppAdapter*Test` pass; Home rendered with all icons (`smoke_pixel_03_after_ad_close.png`) |
| List icon reload | ON DINH | LOW | `AppIconReloaderTest` 6/6, `AppAdapterIconReloadTest` 2/2 with mutation check; device proof in an earlier session |
| Lens app-choice dialog icons | MOT PHAN | LOW | MED-01 reproduced and fixed in `LensSettingsActivity`; device proof `evidence/icon004_18..19`; the Home-menu entry re-run after a trim, icons correct (`evidence/home_dialog_after_trim_3s.png`) |
| Search (engine, T9, contacts, quick actions) | ON DINH | LOW | `AppSearchEngineTest`, `T9SearchEngineTest`, `ContactSearchEngineTest`, `QuickActionEngine*Test` pass |
| Settings tabs and reset | MOT PHAN | LOW | `ResetFlowTest`, `ResetPlanTest` pass; ActSettings opened on the Pixel; tab widget tests not run |
| Room persistence and migrations | ON DINH | LOW | `AppPersistentRoomTest`, `AppDatabaseMigration13To14Test` pass |
| Icon packs | ON DINH | LOW | `UtilIconPackManagerTest` pass |
| VIP and ads | MOT PHAN | MEDIUM | `VipPrefsTest`, `AdSdkInitializerPolicyTest` pass; App Open ad appeared on cold start and closed with Back; in-flight gate across a slow load unproven (ADS-001) |
| Shortcuts | MOT PHAN | LOW | `LensShortcutsTest` pass; static shortcuts test is androidTest |
| Backup and restore | MOT PHAN | LOW | `LayoutBackupIoBoundedReadTest`, `WorkspaceBackupPhysicsRoundTripTest` pass; import tests are androidTest |
| Accessibility | MOT PHAN | LOW | A11Y-003 reopened by the owner 2026-12-25: 6 host-level actions (search, previous/next lens, curvature +/-, lens menu), shared node/event label, lens-name tap label; `LensAccessibilityHelperTest` 25, `LensViewGestureActionsTest` 5, Pixel `LensGestureActionsAccessibilityTest` 2, `AccessibilityActionsIntegrationTest` 4, `LensRemoveFromLensAccessibilityIntegrationTest` 4. No real TalkBack session was run; strings are AI translation |
| Permissions (camera, location, contacts) | MOT PHAN | MEDIUM | `PermissionAskedFlagsTest` pass; location and contacts need Play declarations, owner handles Play Console |
| System bars (Settings, VIP) | ON DINH | LOW | night-mode 3-button navigation icons were 1.70:1 on the pink strip; fixed in `UIUtils` (host test red then green), Pixel `SystemChromeContrastWidgetTest` 2/2, screenshots in `evidence/test004/` |
| Home widget | N/A | KHONG | no `AppWidgetProvider` in source |
| Release signing | CO RUI RO | CRITICAL | contract test 8/8, `check-secrets.sh` exit 0, but history exposure (CRIT-01) |

## Numbers

- aos17 (Android 17 and Play 2027 milestones), 2026-12-27, full report `doc/audit/AOS17_PHASE0_1_REPORT_2026-12-27.md`:
  - R8 (15/02/2027): the release bundle had about 26 percent on each of shrinking, optimization and obfuscation (inferred as 100 minus the stored share) with a 9.63 MB DEX, under Play's 10 MB enforcement floor, so it was never enforced. After round 6 it is about 60 percent with an 8.41 MB DEX (`scripts/check_r8_margin.py`, which now warns from 9.0 MB of DEX).
  - Applied only inside the launcher (owner: no change to the wrapper or SDK): release ignores the wrapper's consumer rules and uses `app/proguard-ads-wrapper.pro` (the 1.8.5 rules minus five blanket Google keeps), guarded by `AdsWrapperKeepRulesCopyTest`. S24U with a minified debug build and the same settings: App Open and interstitial test ads worked, 14 ad integration tests passed. The signed minified release also ran on the S24U (banner and interstitial test ads, no crash, no R8-type error). Not verified: UMP form (no EEA on the device), AppLovin (deferred), rewarded and App Open ads on the release build.
  - Added: `ProcessExitReporter` (Android 17 memory-limiter kills, logged once each), `BackgroundCacheTrimmer` (icon cache halved when the process stops), `LargeScreenOrientationGuardTest`, `ActHomeAdaptiveSearchStateTest`; removed three unused orientation helpers.
  - Zero-Tap Sign-In (04/2027): not applicable, the app has no sign-in. Large screen: simulated on the S24U (density 240, so 720dp wide, portrait and 2340x1080 landscape): `ActSettings` and `ActHome` fill the width, no orientation lock; a real foldable was not available. Keyboard after a recreate (Android 17): fixed in the language sheet with a device test. A real memory-limiter kill could not be reproduced (the limiter is disabled on the S24U).

- Host unit tests: 2145 run, 0 fail (final uncached run 2026-12-27 after the aos17 work, lint 0 issues, secret scan exit 0, signing contract OK), 0 error, 0 skip (uncached rerun, 2026-12-25) after the LensView tests (`LensViewFocusLockLaunchTest` 6, `LensViewHoldDragRingTest` 5, `LensViewDrawGridCentreTest` 8, `LensViewRingCommitTest` 12, `LensViewQuickActionsMenuTest` 9 (menu entries and what each does; 5 of 6 mutations red, the survivor, dismissing the previous menu first, is not observable on the host: the old anchor is removed on attach either way, and whether the old popup window stays on screen needs a device), `LensViewDoubleTapPinTest` 6 (3 of 3 mutations red after one more test closed a gap), `UIUtilsIconContrastChoiceTest` 5 (MED-04 fix, 2 of 2 mutations red), `LensViewIconReloadTest` 2 (evicted icon reload, 2 of 2 mutations red), `LensViewLaunchIntentTest` 2 (real launcher intent, 3 of 3 mutations red), `LensViewHoverLabelDrawTest` 4 (3 of 3 red), `LensViewDecorationsDrawTest` 9 (NEW dot, notification badge, light haptic pulse, touch ring; 8 of 8 mutations red), `LensViewPinchRingTouchTest` 9 (adds the curvature HUD, 2 mutations red) with real two-finger and arc-sweep MotionEvents; all mutation-checked: 4 of 4 ring-handshake and 5 of 5 pinch/ring touch mutations went red, the one that survived (final report in the ACTION_UP branch) is equivalent because the scale detector already reports on pointer-up, and removing both report sites turns 2 tests red; the pinch class was repeated 5 times). `LensView` lines covered: 1447 of 1685 (56 of the missed lines are the 3-argument constructor `LensView(context, attrs, defStyle)`, which only a themed XML inflate calls and no test does; without it the class is covered at 1447 of 1629) (was 979). Earlier in this audit: 2050, 2018, and 1984 on `a9afad13`. The 74/100 score is rechecked and unchanged: the test component stays in the 27/30 band, so more host coverage does not move it.
- androidTest: 1198 `@Test` in source. Run this session only as 7 related classes on the A50s (`ANDROIDTEST_A50S.md`): 73 passed; `ThermalNormalRuleTest` fails there (device animation scales are 0.0) and a UiAutomation crash is unexplained (LOW-05). The TEST-011 cleanup and `DeviceStateGuardTest` passed on the TECNO (API 34, 10 tests); the API 30 loading fix is checked by bytecode only. Earlier record: S24U 1194/0 with 9 skips on `b86d4733`, historical.
- Lint: 0 errors, 9 warnings (20 before LINT-010; `evidence/lint-results-devDebug.xml` is the first run). Signing contract script: 8/8. Secret scan: exit 0.
- Smoke on the Samsung A50s `R58MA6WYRPE` (owner switched device; Pixel was no longer attached), debug build with all fixes: cold start OK, Terms accepted with the owner's OK, banner Test Ad only, no fullscreen ad, crash buffer 0. Screens `evidence/a50s_01_launch.png`, `a50s_02_after_terms.png`.
- Smoke (Pixel `2B051FDH3006MU`, debug build 2026.12.24): ActSettings 767 ms; App Open ad with "Quảng cáo thử nghiệm" label closed by Back; Home screen shown; crash buffer 0.
- No real ad seen. Banner ads ignored by owner instruction.

## Task breakdown in `doc/task/`

Done in the follow-up (moved to `done/`, commits on `dev`, pushed):

- TEST-009 AppAdapter rebind guard test, with mutation check.
- LINT-010 lint 20 to 9 (rest left on purpose, reasons in the story).
- QA-001 `scripts/pixel-smoke.sh`.
- ICON-004 app-choice dialog icon reload (first fix failed on the device, final fix proven).

- TEST-010 JaCoCo coverage (owner approved the gradle and verification changes).
- BUILD-006 `local.properties` fallback for the private config dir (owner approved; 6 real Gradle probes, contract test 9/9).
- Extra coverage: `UtilLauncherTest` (7 tests, 0 to 48 of 51 lines, two mutation checks) `UtilAppSorterTest` (12 tests, 17 to 47 of 48 lines, three mutation checks) and `LayoutBackupIoWorkspaceTest` (9 tests, 0 to 40 of 48 lines; two of three mutations survived because they are behaviour-equivalent, see the test commit).

Added after the first pass (owner picks 2026-12-24 and 25): CORE-011 lens list seed race (host test red then green, TECNO fresh-install smoke), A11Y-003 (moved to `done/` 2026-12-25 at 9.0/10: Pixel rerun of 3 classes, 10 tests OK at `28010ada`; still no real TalkBack service run), TEST-011 (moved to `done/`), TEST-004 (2026-12-26 CLOSED by the owner: reproduced on the S24U in 8 of 19 package runs across the lifecycle test, FullyDrawn and the contrast defect; the two flakes were test preconditions, an occupied tap point and a real app scan landing first, fixed in the tests; the lifecycle test then passed 11 package runs in a row, which is evidence and not proof; the Pixel never reproduced it), `LensViewAppTouchTest`, `LensViewDetachReattachTest` and `LensViewHeldTouchDrawTest` (host touch, detach and held-touch draw tests with mutation checks); `LensView` line coverage 233 to 978 of 1685 after them (run of `createDevDebugUnitTestCoverageReport`).

Still in `todo/`: IDEA-001 context lens presets (idea only), ADS-001 (loop prompt added, still unproven on a device). 20 older stories were not touched.

See `ISSUES_AND_FIX_PLAN.md`, `doc/task/` and `evidence/`.
