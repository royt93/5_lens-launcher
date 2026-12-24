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

## Follow-up, 2026-12-23

Owner picked: document follow-up findings, smoke current HEAD, and investigate offline consent plus splash/interstitial spacing. Device policy switched to TECNO KJ7 `115333744A005844` for all sessions; Pixel is off-limits.

### Recent changes and evidence limits

- `fc2f67a4`: extracted the review interval check and added `ReviewDueTest`. A wrong-typed timestamp falls back rather than throwing. The earlier mutation check failed one of five tests when the safe read was replaced with a raw getter; this does not exercise the real Play Review UI.
- `ab18c814`: an earned rewarded callback no longer returns before granting VIP solely because the old activity is finishing/destroyed. Grant uses application context; dialogs and animations require a live activity. `RewardedOutcomeTest` covers four routing cases. It does not prove SDK callback delivery after recreation, process-death recovery, exactly-once entitlement persistence, or real rewarded playback. Those remain unverified.
- `605478c7`: late interstitial callbacks skip Home/About navigation when Settings is finishing/destroyed. Existing generic tests are not direct regression proof for either callback; device reproduction is pending.
- `77664243`, `6ad53148`: Start, Watch ad and About use a 1.5-second click debounce. This is a short tap-suppression window, NOT an in-flight ad-request lock. Requests lasting longer than that window, cross-action taps, and menu paths that bypass the Start button remain outside this guarantee. The generic listener test does not verify all real call sites.
- Earlier host runs reported related unit tests and `lintDevDebug` successful, plus clean diff/secret checks. These are historical results, not a fresh end-to-end pass for the follow-up.

### Current signed release smoke

- Source HEAD: `6ad53148`. `assembleProductionRelease`: BUILD SUCCESSFUL (1m 21s).
- Saved the installed release APK locally before upgrade. Its signing certificate matches the new artifact; `adb install --user 0 -r` succeeded, without uninstall or data clearing.
- Artifact SHA-256: `39c69ee909a6c55e84286437593db940b82cc5d09c218abdb9d5947016228396`.
- Baseline: system night mode off, font scale 1.15, auto-rotate on, user rotation 0; Transsion launcher was in foreground. No system settings changed.
- Fresh launch reached `com.google.android.gms.ads.AdActivity`. Screenshot showed an App Open ad marked Test Ad covering the app; testing stopped under R4, pending owner `done`.
- Local evidence: `/tmp/lens-tecno-smoke-20261223/01-launch.png`, `02-settings.png` (the latter contains the fullscreen ad), and `baseline-release.apk`.
- Not yet covered in this run: Settings navigation after ad dismissal, Start/About/rewarded double-taps, late interstitial callbacks, rewarded recreation, and VIP state. Do not mark these as device-verified.

### TECNO smoke result, 2026-12-23 (signed release `6ad53148`, upgraded in place)

- Fresh launch showed a fullscreen App Open Test Ad; testing stopped (R4), the owner confirmed, ads were then closed with Back or the observed close control only.
- About: interstitial shown, closed, `ActAbout` opened. No crash.
- Start: opened the system default-home chooser. Nothing was selected, HiOS Launcher stayed the Home role holder.
- Rewarded (owner approved the VIP write): the ad showed "Reward granted", the app reported VIP 3 days, VIP stayed Active after `force-stop` and relaunch with no banner and no App Open. Revoked afterwards with the owner's permission.
- A second rewarded attempt got "Could not load video advertisement" (no `AdActivity`), so the configuration change during an ad was NOT exercised; that branch is covered by `RewardedOutcomeTest` only.
- Debounce and the late-interstitial guard were not reproduced on the device; the 1.5 s debounce does not cover an ad that loads longer.
- Device baseline after the run: font 1.15, auto-rotate on, night off, HiOS default. Crash buffer: no entries for the app.
- Local evidence: `/tmp/lens-tecno-smoke-20261223/` (screenshots 01-24).

### Follow-up after the smoke

- Rewarded configuration-change during an ad was retried three times on TECNO (once after a 75 s wait); the SDK answered "Could not load video advertisement" every time, so the branch stays unproven on a device. Font scale was never changed and is back at the 1.15 baseline.
- `InFlightGate` (`6a5e55c8`, wired in `936aeb20`): Start, About and Watch ad refuse a second request until the ad callback releases the gate, with a 60 s expiry. SDK bytecode shows `showInterstitial` invokes its callback on the VIP, consent and cooldown branches too, so the gate is released on those paths. `InFlightGateTest` 5 tests; replacing the hold check with `false` made 2 of them fail. Not exercised on a device.

### Gate smoke on TECNO (release built from `db80c26f`, upgraded in place)

- Same signing certificate as the installed build, `adb install -r`, no data cleared. Cold start showed the App Open Test Ad, closed with Back; Settings opened normally.
- About tapped twice 1.7 s apart (past the 1.5 s debounce): exactly one `ActAbout` start, no extra `AdActivity`. A later About tap opened normally, so the gate is released.
- NOT proven: no interstitial was shown in either run (SDK cooldown or no fill), so the SDK callback ran at once and the gate was never held across a real ad load. The second tap also landed on the About screen, not the button. Start and rewarded not re-run in this step.
- Font 1.15 unchanged, crash buffer 0 lines for the app.
- Retry at 11:22 (device clock) and a Start run with Fisheye temporarily set as the default home (owner approved; HiOS Launcher restored afterwards and verified with `cmd role get-role-holders`): each double tap again produced exactly one `ActAbout` / one `ActHome` start and no `AdActivity`. The SDK showed no interstitial (likely the hourly fullscreen cap of 3 after the App Open, interstitial and rewarded shown earlier that hour). The second tap landed on the already opened screen, so the gate was still not held across a real ad load.
- Conclusion: the gate causes no regression and releases correctly; "holds during a real interstitial load" stays unproven on a device and rests on `InFlightGateTest`.

### Gate smoke with the network cut mid-tap (TECNO, owner approved)

- About tapped, Wi-Fi and mobile data disabled with `svc`, About tapped again within about 1 s, network re-enabled afterwards (Wi-Fi 1, data 1, connectivity verified).
- Result: one real interstitial `AdActivity` and one `ActAbout` start. The second tap did not produce a second ad request. Closed with Back, About opened once, font 1.15, crash buffer 0 lines.
- Limit: the second tap fell inside the 1.5 s debounce, so this run proves the debounce plus a normal release of the gate, not the gate alone. The gate alone (tap after 1.5 s while the ad is still loading) remains covered by `InFlightGateTest` only.

### Final read-only audit on `e96d5aef` (version 2026.12.24)

- No confirmed user-reachable defect. Owner bumped the version himself; no ad code changed in that commit.
- Late App Open (code path confirmed, ad display unproven): after the 8 s consent timeout or an offline start the overlay is already hidden, and a consent callback arriving later still runs `startSplash` (`SettingsAdVipDelegate.kt:288`). Owner decision 2026-12-23: not fixed for this release; SDK frequency caps and the 60 s fullscreen cooldown remain the only limit.
- Low, not changed: Start and About share one gate; a synchronous throw from `showInterstitial` would hold the gate up to 60 s; offline marks consent resolved but the SDK still blocks on UMP.
- Open for the owner: revoke VIP passes the device advertising ID to the SDK (`ActVipManagement.kt`); the SDK network target was not traced, so check Data Safety for device-ID collection.

### GAID trace and ADS-001 run on Pixel (debug 2026.12.24), 2026-12-24

- GAID (SDK 1.8.5 bytecode, read end to end): `getCurrentDeviceGAID`, `addVIPMember`, `deleteVIPMember` and init only keep the ID in memory and local SharedPreferences. No HTTP, Firestore or Realtime DB client is referenced in the wrapper. The ID is read at `init()` before UMP consent (local read only). The AdMob and AppLovin SDKs collect the advertising ID themselves; their network behaviour was not traced. Data Safety should still declare "Device or other IDs" because of the ad SDKs, not because of the VIP list.
- Rewarded across a configuration change (debug build, ads are test ads): with the VIP screen open, Watch ad, then font scale 1.0 to 1.30 while the ad played. The system logged `wm_relaunch_activity` for `ActVipManagement`; the SDK logged "User earned" at 13:32:25 and "DISMISSED (earned=true)" at 13:32:56; after Back the new instance showed VIP 3 days active (activated 24/12/2026 13:32). The reward was not lost.
- Limit: the first relaunches (right after the font change, before the earn) were cleared from the event log by my own command, so the order "activity destroyed, then earn callback" is inferred, not logged. A clean rerun failed because the SDK then answered "could not load video" (frequency limits). The screen was restored to Free with Revoke; font 1.0, auto-rotate on, night off, crash buffer 0.
- Gate across a slow interstitial load: still unproven; it needs a load slower than 1.5 s, which the SDK did not give.

### Signed release 2026.12.24 smoke on Pixel (2026-12-24)

- Artifact: `assembleProductionRelease` from `e96d5aef`+docs, signer SHA-256 `dac2ea69...3dbff`, not debuggable, versionCode 20261224. Installed after uninstalling the Pixel debug build (owner approved). App data of the debug build was saved first to `~/lens-launcher-device-backups/pixel-20261224-pre-release-smoke/` (tar via `run-as`, 380 entries, plus package list); the test APK and bemytester stayed installed.
- Fresh install showed the Terms dialog; the owner authorised accepting it. Settings opened, banner shown (Pixel is an owner test device, "Test Ad").
- Dark then Light night-mode change (activity recreate): no `AdActivity`, no crash.
- About: one interstitial `AdActivity` and one `ActAbout` start; closed with Back. Crash buffer 0 lines, `FATAL EXCEPTION` 0, font 1.0, auto-rotate on, night off.
- Not covered on release in this step: rewarded, Start with Fisheye as default home. Rewarded and the configuration-change case were run on the debug build earlier the same day.
- Pixel now carries the release build (fresh data); the debug build and its data were not restored.

### Rewarded on the signed release 2026.12.24, Pixel (2026-12-24)

- Release build (not debuggable), fresh Free account. Watch ad tapped at 13:44:57, `AdActivity` at 13:44:59. Font scale 1.0 to 1.30 at 13:45:01; the system logged `wm_relaunch_activity` for `ActVipManagement` at 13:45:01.283, so the screen that owns the callback was destroyed 8 s before the reward.
- 13:45:07 screenshot: the ad still said "reward in 1 second" (not earned yet). 13:45:17: "Reward granted". So the reward arrived after the relaunch, which is the case the old `isFinishing || isDestroyed` early return dropped.
- After Back the new instance showed VIP 3 days active (activated 24/12/2026 13:45). After `force-stop` and relaunch the chip read "Activated", with no banner and no App Open.
- Revoked afterwards through the in-app Revoke VIP (owner allowed it for tests); the screen shows the Free account. Font 1.0, auto-rotate on, night off, crash buffer 0, `FATAL EXCEPTION` 0.
- This closes the rewarded part of ADS-001 on a release build. The slow-load gate case and the late-interstitial guard stay unproven.

### Slow interstitial load: not a reachable case (SDK 1.8.5 bytecode, 2026-12-24)

- `AdManager.showInterstitial` never waits for a load. After the VIP, consent and safety checks it reads `AdProvider.isInterstitialReady()`: not ready (or another fullscreen ad showing) calls `onAdNotAvailable` and the callback at once; ready calls `AdProvider.showInterstitial` straight away. The ad is preloaded by `loadInterstitial` in `ActSettings`.
- So a tap more than 1.5 s after the first cannot land "while the ad is still loading": the gate is held only from tap to ad dismissal, when the user cannot tap. The gate is a safety net, not a fix for a reproducible race. AAR SHA-256 `b58ce3fc...` (re-extracted 2026-12-24).
- Late-callback guard (`isGone`): not reproduced; a retry on the Pixel at 13:51 got no interstitial (SDK hourly cap), About opened directly. It stays unproven on a device and rests on the code path only.

### Fresh host verification, 2026-12-23

- `testDevDebugUnitTest` filtered to `SettingsAdVip*`, `RewardedOutcomeTest`, `SafeClickListenerTest`, and `ReviewDueTest`: 42 tests, 0 failures/errors/skips; BUILD SUCCESSFUL.
- `lintDevDebug`: 0 errors, 20 warnings; BUILD SUCCESSFUL. No full connected suite run.
- `git diff --check`: clean. `scripts/check-secrets.sh`: exit 0.

### SDK-dependent claims: initial triage

- Offline branch in `SettingsAdVipDelegate.checkShowAd` hides the overlay, sets `isConsentResolved = true`, and calls `loadInterstitial` before the consent callback. This is confirmed app-side ordering, not yet proof that Google receives an ad request without UMP permission. Check the actual SDK consent gate before assigning severity or changing behavior.
- No app-side splash-to-interstitial interval is apparent in Settings. Actual exposure depends on SDK safety defaults and whether both formats share a fullscreen timestamp. Inspect the installed SDK implementation before adding a redundant cap.
- Investigation is read-only until the SDK evidence supports a concrete fix and the owner approves its behavior. No dependency, manifest, signing, version, or permission change is authorized by this audit.

### SDK consent gate: verified after initial triage

- SDK 1.8.5 bytecode: `AdSdkConfigBuilder` defaults `blockLoadUntilConsent` to true. The app initializer does not override that flag.
- `AdManager.getConsentAllowsAds()` requires provider initialization AND `getConsentDecisionAllowsAds()`. With the default flag, the latter invokes `consentChecker`, backed by Google's `ConsentInformation.canRequestAds()`.
- SDK interstitial/fullscreen load/show paths check that SDK gate independently of the app's `isConsentResolved` field. Therefore the offline app flag alone does not bypass UMP. The earlier wording suggesting a confirmed pre-consent ad-serving defect was too strong.
- App flag naming/visibility can still misrepresent consent completion; this is distinct from a demonstrated unauthorized SDK request. No consent-policy code changed.
- Local bytecode evidence: `/tmp/sdkaudit/AdSdkConfigBuilder.javap.txt` (constructor), `/tmp/sdkaudit/AdManager.javap.txt` (`getConsentAllowsAds`, `getConsentDecisionAllowsAds`). Cross-format spacing still needs verification of the actual App Open display callback, not only the safety-helper bodies.

### SDK fullscreen spacing: confirmed shared cooldown

- Artifact: `com.github.royt93:AdmobApplovinWrapper:1.8.5`; SHA-256 `b58ce3fc5c87118d83b0efb31fb14a581777b4d02ad5e43b138d01b88eaa04f1`, matching the pinned checksum in `gradle/verification-metadata.xml`.
- Production initializer uses `AdSafetyLimits()`; its fullscreen interval defaults to 60,000 ms. Debug uses `AdSafetyLimits.TEST`, so debug timing is not evidence for production spacing.
- Crucial caller trace: `AdMobProvider$showAppOpen$1$1.onAdShowedFullScreenContent()` calls `recordFullscreenAdShown()` followed by `recordAppOpenAdShown()`. `AppLovinProvider$loadAppOpen$7.onAdDisplayed$lambda$13` does the same.
- `recordFullscreenAdShown()` updates the shared fullscreen timestamp; subsequent interstitial display checks that timestamp through `canShowFullscreenAd`. App Open therefore DOES start the production cooldown. Looking only at the body of `recordAppOpenAdShown()` falsely suggests one-directional spacing; that interpretation is withdrawn.
- Local evidence: `/tmp/sdkaudit/AdMobProvider$showAppOpen$1$1.javap.txt`, `/tmp/sdkaudit/AppLovinProvider$loadAppOpen$7.javap.txt`, `AdSafetyConfig.javap.txt`, `AdSafetyLimits.javap.txt`.
- Resolution of both claims: SDK already provides the consent gate and shared fullscreen cooldown in the inspected configuration. No redundant app-side cap or consent-policy change added. This is static implementation verification, not a completed runtime ad-timing test; device smoke remains paused pending owner `done`.

## Verification

- `testDevDebugUnitTest` on the touched classes (`SettingsAdVip*`, `ActSettings*`, `SafePrefsWrongTypeTest`, `Locale*`, `SearchHistory*`, `PermissionAsked*`, `Vip*`, `UtilSettings*`): BUILD SUCCESSFUL. `lintDevDebug`: BUILD SUCCESSFUL. `git diff --check`: clean.
- No full connected suite was run (owner decision).
- The AAB under `app/build/outputs/bundle/productionRelease` predates these fixes and must be rebuilt.
