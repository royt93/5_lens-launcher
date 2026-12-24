# TEST-009: test the AppAdapter icon rebind guard

- Priority: P2. Status: todo. Type: test. Source: audit 2026-12-24 (`audit_report/lens-launcher_20261224/ISSUES_AND_FIX_PLAN.md`).

## Context and evidence

`adt/AppAdapter.java:87,536` wires `AppIconReloader`; only the reloader is unit tested. The guard `key.equals(mApp.getIconCacheKey())` that protects a recycled row has no test.

## Acceptance

- [ ] Robolectric test: bind row to app A, rebind the same holder to app B, finish A's load, assert B's icon view is unchanged.
- [ ] Mutation: remove the guard, the test must go red.

## Prompt Loop Feature

```
Work on TEST-009 in /Users/loitran/AndroidStudioProjects/@mckimquyen/@playstore/@prodution/@ad/260620_lens-launcher, branch dev only.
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

## Result 2026-12-24

- `AppAdapterIconReloadTest` (2 tests, Robolectric sdk 34): a late icon for app A never lands on a holder rebound to app B; the matching icon is shown.
- Mutation: replacing `key.equals(mApp.getIconCacheKey())` with `mApp != null` made the first test fail (`AppAdapterIconReloadTest.kt:46`); code restored, `git diff` clean.
- `com.mckimquyen.adt.*`: 49 tests, 0 failures; `lintDevDebug` BUILD SUCCESSFUL.
- Device smoke not applicable: test-only change, no production code touched. Self-score 9/10 (the test sets the reloader by reflection because the field is private).
