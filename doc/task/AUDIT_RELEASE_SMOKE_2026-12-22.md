# Signed release smoke and AdMob audit, 2026-12-22

Scope: `productionRelease` APK 2026.12.22 (code 20261222) built from `67f51154`, installed on TECNO KJ7 over the debug build (data backup saved first, owner approved the uninstall).

## Smoke result

- APK: signed with scheme v2, not debuggable, AdMob app id is the real one, the Google sample id appears in none of the three dex files.
- Cold start, `ActSettings`, `ActHome` and the VIP screen (opened from the Get VIP chip; `ActVipManagement` is not exported, so `am start` is refused by design) opened with no crash, ANR or `FATAL EXCEPTION`.
- Banners show the "Test Ad" label because TECNO is an owner test device; real users are unaffected.
- Not covered: interstitial, rewarded and a real VIP user.

## Defect found: full-screen App Open ad after every recreate

- Cause: `ActSettings.onCreate` always called `checkShowAd()`, which ran the consent flow and `startSplash`. Night mode and language changes call `recreate()`, so the splash ran again.
- Evidence (before the fix, TECNO): Night Mode Light to Dark, then `com.google.android.gms.ads.AdActivity` started within 1.5 s and covered the screen with a video ad.
- Fix: `checkShowAd(..., showSplash)`, `ActSettings` passes `savedInstanceState == null`; consent still resolves and the banner still loads. Commits `2911c8f8`, `16120713`.
- Evidence (after the fix, TECNO): choosing English in the language sheet and Light in the night-mode dialog started no `AdActivity`, no crash, banner loaded.
- Mutation check: forcing the splash back on turns `aRecreatedActivityResolvesConsentWithoutStartingTheAppOpenSplash` red.

## Related low-risk item fixed

- A VIP user went through the splash and its overlay although no ad is served. `showSplash && !ads.isVip()` now skips it. Commits `a3db8542`, `2089afcb`. The older test `vipUserNeverGetsABannerAndTheContainerIsHidden` no longer calls the splash callback because the splash is no longer started for VIP.
- Not verified on a device: the TECNO test device is not a VIP.

## Other audit findings (no change)

- No programmatic clicks; the open-app overlay is hidden outside the splash window; the banner is reused across resume.
- `TestDeviceHelper` registers only the owner hashes and the emulator id.
- Rewarded VIP days are granted from a single callback, no double grant.
- Every activity of the app is in `appOpenExcludedActivities()`.

## Preference hardening in the same round

- `SharedPreferences` reads outside `UtilSettings` (`VipPrefs`, `LocaleHelper`, `SearchHistoryStore`, `PermissionAskedFlags`, `rateAppInApp`) now go through `util/SafePrefs.kt`, so a wrong-typed value reads like a missing key instead of throwing (the locale read runs in `attachBaseContext`). Commits `b9165f9f`, `a6a6b3ac`, `381026da`.
- Left as is: `LensLockStore` (already guarded) and `ResetStore` (reads `.all`, no typed getter).

## Verification

- `testDevDebugUnitTest` on the touched classes (`SettingsAdVip*`, `ActSettings*`, `SafePrefsWrongTypeTest`, `Locale*`, `SearchHistory*`, `PermissionAsked*`, `Vip*`, `UtilSettings*`): BUILD SUCCESSFUL. `lintDevDebug`: BUILD SUCCESSFUL. `git diff --check`: clean.
- No full connected suite was run (owner decision).
- The AAB under `app/build/outputs/bundle/productionRelease` predates these fixes and must be rebuilt.
