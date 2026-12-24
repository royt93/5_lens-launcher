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

## Update 2026-12-24: not reproduced from Home

- Pixel `2B051FDH3006MU`, debug build. App backgrounded, `onTrimMemory` ran at 14:55:54 and evicted Maps, Messenger and Mock Locations from `BitmapCache` (logcat `BitmapCache: Trimmed cache to 50%`).
- Dialog opened from the Home long-press menu ("Chọn ứng dụng cho thấu kính này"), list scrolled to those rows: all three showed their real icons. Screenshots `icon004_03..05` in `audit_report/lens-launcher_20261224/evidence/` (also in myKeyStore `audits/lens-launcher/20261224/`).
- Likely reason (not proven): `LensView` on Home reloads missing icons while drawing, so the cache was refilled before the dialog opened.
- Still open: the second entry, `LensSettingsActivity` (opened from `LensManagementActivity`, no Home drawing in between). Reproduce there with a trim while that screen is visible, or close the story as not reachable.
- No code was changed. Per the loop rules, no fix without a failing reproduction.

## Update 2026-12-24 (later): second entry not tried

- The path to `LensSettingsActivity` is Home long-press menu, "Quản lý nhóm" (`LensMenuCoordinator.java:255`, `ID_MANAGE_GROUP`), then a lens, then its settings. `LensManagementActivity` is not exported, so `am start` cannot open it.
- On the Pixel the long-press menu opened once, then 5 further adb long presses (900 to 1000 ms, several spots) showed no menu. The second entry was therefore NOT exercised. Status stays unproven.
- Next try: use `uiautomator` to long-press the lens name view `tvLensName` (`LensViewHolder.java:87` opens management on a normal tap), then pick the lens, open its settings, send `RUNNING_LOW` while that screen is visible, and scroll the picker.

## Update 2026-12-24 (final): reproduced on the LensSettingsActivity path, fixed, after-fix device proof missing

- Before the fix (Pixel, debug): Home long-press, "Quản lý nhóm", lens options, "Cài đặt", then `am send-trim-memory ... RUNNING_CRITICAL` while `LensSettingsActivity` was on top (log `BitmapCache: Trimmed cache to 50%`, Messenger and Mock Locations evicted). "Chọn ứng dụng cho thấu kính này" then showed the cat launcher mark on Life360, Listick Fake GPS, Lock screen, Lịch, Maps, Messenger and Mock Locations; the other rows were correct. Screenshot `icon004_07_lenssettings_picker.png`. The Home-menu path did not show it because `LensView` refills the cache.
- Root cause: `LensAppChoiceAdapter.getView` read the cache once and fell back to `mipmap/ic_launcher`; no reload, unlike `AppAdapter`, `LensView` and `SearchResultAdapter`.
- Fix: reuse `AppIconReloader`; `row.tag` holds the cache key so a late icon never lands on a recycled row. `LensAppChoiceAdapterIconReloadTest` (2 tests). Mutations: never calling the reload turns both tests red; replacing the tag guard with `true` turns the recycling test red. `adt.*` 53 tests, 0 failures; `lintDevDebug` 0 errors, 9 warnings.
- Not proven: the same device steps on the fixed build. Three attempts to force the trim again failed (the command was refused for a foreground process, then accepted without any `onTrimMemory` log). The fixed debug build is installed on the Pixel and starts without a crash.
- Self-score 8/10, below the 9 needed to close. Left in `todo/`; commits are local and NOT pushed.
- To finish: repeat the steps above on the fixed build when a trim can be forced, and expect real icons on the seven rows.

## Result 2026-12-24 (final): fixed and proven on the Pixel

- First fix (patch the requesting row view) passed unit tests but failed on the device: after the same trim every row stayed on the cat mark except the first (screenshot `icon004_12_prefix_build_all_cat.png` shows the pre-fix build; an intermediate build kept only row 1 correct). ListView reuses and re-measures row views, so the requesting view is not the one on screen.
- Final fix: the reload callback calls `notifyDataSetChanged()` and `getView` reads the icon from the cache. `LensAppChoiceAdapterIconReloadTest` (2 tests, real `BitmapCache`); removing the reload call fails both, removing the notify fails the first.
- Device run, debug build installed at 15:52 (APK 15:52, source 15:51): Home long-press, "Quản lý nhóm", lens options, "Cài đặt", `RUNNING_CRITICAL` while `LensSettingsActivity` was on top (55 apps evicted), open "Chọn ứng dụng cho thấu kính này". All visible rows show real icons: top of list `icon004_18_fixed_top.png`, Life360 to Máy ảnh including Maps, Messenger, Mock Locations and Lịch in `icon004_19_fixed_scrolled.png`. Crash buffer 0, no ad on top.
- Earlier mistake, recorded: one device run used a stale APK because a combined Gradle command failed at lint and the build step was skipped; the install timestamp (15:29) exposed it.
- Host: 1990 tests, 0 failures, 0 skipped; `lintDevDebug` 0 errors, 9 warnings; `git diff --check` and `scripts/check-secrets.sh` clean. Self-score 9/10 (other entry, `LensMenuCoordinator` dialog, shares the adapter but was not run on the device).

## Addendum 2026-12-24: Home-menu entry checked

- Pixel, fixed debug build, fresh process: Home long-press, trim `RUNNING_CRITICAL` with the menu open (55 apps evicted), then "Chọn ứng dụng cho thấu kính này". Rows show real icons (`home_dialog_after_trim_3s.png`). That path did not reproduce before the fix either (Home redraws and refills the cache), so this shows no regression rather than a fix. Closes the "not re-run" note above.

## Addendum 2026-12-24: second device, Samsung A50s (Android 11)

- Owner switched the test device to the A50s `R58MA6WYRPE` (Pixel no longer attached). Same debug build, fresh start, Home long-press, "Manage group", lens options, "Settings", `RUNNING_CRITICAL` while `LensSettingsActivity` was on top (33 apps evicted, trim accepted), then "Choose apps for this lens".
- All visible rows show real icons 4 s after opening and after scrolling (`a50s_03_picker_after_trim.png`, `a50s_04_picker_scrolled.png`). Crash buffer 0, no fullscreen ad (a banner Test Ad only).
- Limit: this run only shows the fixed build; the unfixed behaviour was reproduced on the Pixel, not on the A50s.
