# TEST-010: add a JVM coverage report

- Priority: P3. Status: todo. Type: enhance. Source: audit 2026-12-24 (`audit_report/lens-launcher_20261224/ISSUES_AND_FIX_PLAN.md`).

## Context and evidence

`app/build.gradle` has no jacoco setup, so no coverage number exists. Editing gradle needs owner approval first (R20); dependency verification must stay green.

## Acceptance

- [ ] Owner approves the gradle change.
- [ ] `./gradlew testDevDebugUnitTest` plus the report task writes an HTML/XML coverage file.
- [ ] Record the overall figure in `doc/task/README.md`.

## Prompt Loop Feature

```
Work on TEST-010 in /Users/loitran/AndroidStudioProjects/@mckimquyen/@playstore/@prodution/@ad/260620_lens-launcher, branch dev only.
Rules: device = Pixel 2B051FDH3006MU only (ANDROID_SERIAL, adb -s); related tests only; commits small, English, no AI trailer; ask before touching gradle, manifest, version, signing.
Loop until the End Loop Criteria hold:
1. Reproduce or measure first and keep the output. No fix without a failing test.
2. Make the smallest change; run the related tests; run lintDevDebug.
3. Audit the diff yourself and score it out of 10.
4. Smoke on the Pixel; stop at any App Open/interstitial/rewarded covering the UI and report; banners are ignored; never a real ad.
```

### End Loop Criteria
1. Audit every code change and self-score out of 10 (write the score and the reasons).
2. Unit, widget and integration tests exist for every case in this story (or a stated reason why a layer does not apply), and the related ones pass.
3. Smoke test on the Pixel with evidence (screenshot or log path) and no real ad.
4. Only when the feature works and the score is above 9/10: commit and push, and move this file from `todo/` to `done/`.

## Update 2026-12-24: tried, blocked by dependency verification

- Experiment: `enableUnitTestCoverage true` in the `debug` build type of `app/build.gradle`, then `./gradlew createDevDebugUnitTestCoverageReport`. Reverted afterwards; nothing from it is committed.
- Result: BUILD FAILED. `:app:testDevDebugUnitTest` stops with "Dependency verification failed for configuration ':app:jacocoAgent'": `org.jacoco.agent-0.8.13.jar`, `org.jacoco.agent-0.8.13.pom` and `org.jacoco.build-0.8.13.pom` have no entry in `gradle/verification-metadata.xml`.
- So the work needs two owner-approved changes: the one-line flag, and new checksum entries for jacoco 0.8.13 via `./gradlew --write-verification-metadata sha256 createDevDebugUnitTestCoverageReport`, per `doc/task/done/p2-build-build-001-reproducible-dependencies.md`. Review the three checksums against Maven Central before committing.
- Side effect to expect: `enableUnitTestCoverage` instruments every unit test run, so the 1990-test suite will be slower.
- Not done: no coverage number exists yet.

## Result 2026-12-24 (owner approved the gradle and verification changes)

- Command: `./gradlew cleanTestDevDebugUnitTest createDevDebugUnitTestCoverageReport --no-build-cache`. Report: `app/build/reports/coverage/test/dev/debug/index.html`; raw copy `audit_report/lens-launcher_20261224/evidence/coverage_report.xml`.
- Run: 1990 tests, 0 failures, 0 skipped, BUILD SUCCESSFUL in 31 s. Lint 0 errors, 9 warnings; signing contract 8/8; secret scan clean.
- Host-test coverage: lines 39.2% (6933/17687), branches 38.2%, methods 50.0%, classes 72.0%.
- `ui`: 402/3255 lines (12%)
- `util`: 2132/2956 lines (72%)
- `views`: 483/2404 lines (20%)
- `databinding`: 0/2064 lines (0%)
- `model`: 1709/2032 lines (84%)
- `ui/home`: 424/1374 lines (31%)
- `search`: 649/889 lines (73%)
- Device (androidTest) coverage is NOT included. `LensView` is 0% here because no host test constructs it (99 androidTest files use it), and `databinding` is generated code.
- Two traps found on the way: (1) a first run reported 8.3% lines because Robolectric loads classes through its own loader (UtilSettings showed 0 of 484 lines despite 33 test classes); `includeNoLocationClasses = true` fixed it (465/484). (2) Verification failed twice, on the `org.jacoco.agent` jar and then on `org.jacoco.build` pom, because both carry signatures from a key that was not trusted; the first success was a cached UP-TO-DATE run that hid the second failure.
- Changes: `app/build.gradle` (+8: `enableUnitTestCoverage` on debug, jacoco options), `gradle/verification-metadata.xml` (+43: 5 jacoco components, `asm-bom` 9.8 pom, one trusted key scoped to group org.jacoco 0.8.13). All 7 new SHA-256 values equal Maven Central's; the key belongs to Evgeny Mandrikov, jacoco/jacoco's second-largest contributor (983 commits). Gradle's own rewrite of the AppLovin trusted-key block was reverted to keep the diff minimal. Release builds untouched.
- Self-score 9/10. Not measured: how much slower a coverage run is than before (only the 31 s cached-build figure is known).

## Addendum 2026-12-24: the coverage figure depends on test order

- Three identical full runs gave 7387, 7387 and 7011 covered lines (41.8% vs 39.6%). The difference is `views/LensView` (232 lines recorded or 0) plus related classes.
- Narrowed with filtered runs (`--tests` must sit on `testDevDebugUnitTest`; on the coverage task it is rejected and a stale report is left behind, which misled two of my earlier readings, now withdrawn):
  - `ActHomeSoftKeyboardFocusHookTest` alone: `LensView` 233.
  - plus the three tests of `ui.settings.*`, `ui.dialog.*`, `ui.home.*`, `AllActivitiesExtendBaseActivityTest`, `ActSettingsOverflowContrastTest`, `SuperWebViewNavigationContrastTest`: still 233.
  - plus `ActAboutNavigationContrastTest`: 0 in 5 of 5 runs where it ran first; one earlier repeat gave 232 (order not logged).
- Not established: why. The About test uses `qualifiers = "night"` and `application = Application::class`; a Robolectric sandbox/JaCoCo interaction is plausible but unproven. Candidate fixes (not tried, they change test configuration and runtime): `forkEvery = 1`, or running that class in its own fork.
- Superseded by the fix below: use 42.04%.

## Fix 2026-12-24: one JVM per test class for the coverage task

- `forkEvery = 1` inside `unitTests.all`, applied only when a requested task name contains "coverage" (`gradle.startParameter.taskNames`). A plain `testDevDebugUnitTest` stays at about 31 s; the coverage task takes about 388 s (6.5 min).
- Result: the failing pair (`ActHomeSoftKeyboardFocusHookTest` + `ActAboutNavigationContrastTest`) gave `LensView` 233 in 3 of 3 runs (was 0 in 5 of 5); two full runs gave 7386/17571 lines (42.04%; 42.24% after the later `LayoutBackupIo` tests), branches 39.6%, identical; the conditional version gave the same figures again. 2009 tests, 0 failures. `LensView` 0 to 233 lines is the only large change.
- Totals are 17571 lines now, not 17687: `ext/View.kt` was deleted (nothing referenced it).
- Limit: the mechanism is still unknown; the fix works around shared state between test classes in one JVM. The IDE does not pass task names this way, so a coverage run started from Android Studio keeps the shared JVM.
- Evidence: `evidence/coverage_report_stable.xml`.

## Mechanism search 2026-12-24 (narrowed, not solved)

Read the JaCoCo exec file directly (`org.jacoco.core` 0.8.13 `ExecutionDataReader`, tool kept out of the repo) after plain `testDevDebugUnitTest --tests ...` runs, same JVM, class `views/LensView`:

| Classes in the run | `LensView` in exec |
|---|---|
| `ActHomeSoftKeyboardFocusHookTest` alone | present, 174 of 2008 probes hit; `ActHome` 165 hit |
| `ActAboutNavigationContrastTest` then `ActHomeSoftKeyboardFocusHookTest` | absent; `ActHome` only 150 hit |
| `ActAboutNavigationContrastTest` + `LensViewFreezeTest` | 1 probe hit (class init only) |

- Class id in the exec equals the CRC64 of the compiled `LensView.class` on disk (`ed3afe96681fffa2`), so it is not an instrumentation or id mismatch: the code really did not run.
- The ActAbout test (qualifier `night`, writes `KEY_NIGHT_MODE`) leaves something in the shared JVM that changes what the later ActHome test executes (15 fewer `ActHome` probes, no `LensView` built). Calling `AppCompatDelegate.setDefaultNightMode(FOLLOW_SYSTEM)` after it did not restore `LensView` (tried, reverted).
- So the 0 is a test-isolation effect, not a JaCoCo defect. Still unknown which static state; `forkEvery = 1` stays as the workaround. Next step if wanted: diff `ActHome` probe hits between the two orders with a report to see which branch is skipped.

### Second pass the same day: bisect of the failing pair (`ActAboutNavigationContrastTest` then `ActHomeSoftKeyboardFocusHookTest`)

Each variant was one temporary edit, run as the same two classes, `LensView` read from the exec file, edit reverted afterwards. "Bad" = `LensView` absent (`ActHome` lines 380-387, 1148-1158, 1194-1197 not run, i.e. no lens page was ever bound); "good" = 174 probes hit.

| Variant | Result |
|---|---|
| ActAbout test as committed | bad |
| no `KEY_NIGHT_MODE` write; `setDefaultNightMode` reset after; `Locale` restored after; animator scale 0 during | bad |
| activity only constructed (`buildActivity(...).get()`), or only touch `AppEventManager` | good |
| `create()` only; explicit `destroy()`; `ActAbout.onCreate` cut to `super.onCreate`; `attachBaseContext` without `LocaleHelper` or without `applyOverrideConfiguration` | bad |
| Hook test rig waits up to 5 s for `activeLensView() != null` before continuing | good (174) |

Reading: creating any `ActBase` activity earlier in the same JVM is enough; none of the individual statics in `ActAbout`, `LocaleHelper` or the prefs explains it. The only change that made the pair good is giving the Hook test time, which points to the lens page binding in `ActHome` being timing-dependent (the printed probe: the first rig built in the JVM was not bound after 5 s, the next three were bound at 0 ms; the same output appeared with and without the earlier ActAbout test, so the wait only changes what the exec file records, not whether a page binds). The Hook test never asserts that a lens is bound, so the swing is invisible to it. Root cause of why an earlier activity changes that timing is still not found. Cheapest real fix if wanted: make the rig wait for the lens page (or assert it), which is a test-only change; `forkEvery = 1` stays until then.

## Root cause and final fix 2026-12-24 (supersedes the "mechanism unknown" notes above)

- Cause: `ActHome` loads the lens list from Room once; the default lens is seeded by `LayoutBackupIo.bootstrapWorkspace` on a background thread (`ApplicationScope`, `Dispatchers.IO`). In `ActHomeSoftKeyboardFocusHookTest` the first `ActHome` could read the list before the seed finished, got no lens, and bound no `LensView` page, so `LensView` never ran (0 lines). Which side of the race won depended on timing and on what ran earlier in the JVM, which is why the order of classes seemed to matter. The Hook test never asserted a bound page, so it passed either way.
- Fix (test only): the rig seeds the default lens synchronously before building `ActHome`, waits up to 5 s and asserts `activeLensView() != null`. Mutation: without the seed line the first Hook test fails.
- With that, `forkEvery = 1` was removed from `app/build.gradle`. Five coverage runs in a shared JVM gave 7425/17571 lines, 4251/10718 branches, `LensView` 233, each time; the run takes about 80 s instead of 388 s. Host tests 2018, 0 failures; lint clean.
- Possible production angle, not checked: on a fresh install `ActHome` may read the lens list before the seed finishes. Not reproduced, not looked at on a device, not changed.
