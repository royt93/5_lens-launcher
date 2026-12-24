# ICON-004: reload icons in the lens app-choice dialogs

- Priority: P2. Status: todo. Type: bug. Source: audit 2026-12-24 (`audit_report/lens-launcher_20261224/ISSUES_AND_FIX_PLAN.md`).

## Context and evidence

`adt/LensAppChoiceAdapter.kt:21` falls back to `app.icon`, which is null for snapshot apps (`services/TaskUpdateApps.kt:47`), then draws `mipmap/ic_launcher`. After `BitmapCache` is trimmed the dialog can show the launcher mark, the same class as the list bug fixed in `a9afad13`. Not reproduced yet.

## Acceptance

- [ ] Reproduce on the Pixel: `am send-trim-memory com.mckimquyen.lenslauncher BACKGROUND` (app must be in background), open the dialog from `LensSettingsActivity` or the lens menu, keep a screenshot.
- [ ] Reuse `AppIconReloader`; the row shows the real icon after the load.
- [ ] Robolectric test with an empty cache.

## Prompt Loop Feature

```
Work on ICON-004 in /Users/loitran/AndroidStudioProjects/@mckimquyen/@playstore/@prodution/@ad/260620_lens-launcher, branch dev only.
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
