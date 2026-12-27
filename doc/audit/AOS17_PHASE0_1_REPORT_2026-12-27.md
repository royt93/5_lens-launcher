# aos17 audit, phase 0 and 1 (2026-12-27), plus phase 2 and 3 results below

Scope set by `doc/audit/aos17.MD`: identify the project and map the risks, then stop for the owner's confirmation. Nothing in the app was changed. Every figure below comes from a command run on this checkout (`dev`, `c79b9fdd` plus doc commits) or from the S24U; where a number is my own approximation I say so.

## Phase 0, project identity

| Item | Value | Evidence |
|---|---|---|
| Branch | A, Android native (Kotlin and Java) | no `pubspec.yaml`; `settings.gradle`, `app/build.gradle` |
| compileSdk / targetSdk / minSdk | 37 / 37 / 25 | `app/build.gradle:92,109,107` |
| AGP / Gradle / Kotlin plugin | 8.13.0 / 8.14.6 / 2.0.20 (compiler 2.0.21) | `build.gradle:8-9`, wrapper, `gradlew --version` |
| R8 | on in release: `minifyEnabled true`, `shrinkResources true`, `proguard-android-optimize.txt` | `app/build.gradle:176-180`; debug uses the non-optimize file with minify off (line 220-221) |
| App type | normal app, not a game; no sign-in | no login code or account SDK found |
| Test device on Android 17 | Samsung S24 Ultra, Android 17, API 37.0, 1080x2340 | `getprop` |

Stale text found: the comment at `app/build.gradle:109` says `targetSdkVersion 37 // Android 14`. The number is right, the comment is wrong.

## Phase 1, risk map by milestone

### 15/02/2027, R8 at least 25 percent, memory

- **R8 numbers (approximation, not Google's metric).** `analyzeReleaseR8Config` does not exist in AGP 8.13 (the only R8 task is `minifyProductionReleaseWithR8`), so I computed proxies from the release outputs of that task:
  - Class names renamed: 3082 of 12336 kept classes = **24.98 percent**. This is 3 classes short of 25.00 percent. For the app's own `com.mckimquyen` classes it is 394 of 575 (68.5 percent), and 99.2 percent of the 351986 listed methods are renamed.
  - Shrinking: `usage.txt` lists 9004 removed classes against 12336 kept, so 42.2 percent of classes were removed.
  - Optimization: no proxy computed; I do not have a way to measure it from these files. Treat as NOT MEASURED.
  - I have no pre-change build to compare against, so "before and after" does not exist yet.
- **What holds the obfuscation share down (one contributor, not the whole cause).** `app/proguard-rules.pro:28-29,33` keep three SDK trees with all members: `com.google.android.gms.ads.**`, `com.google.android.gms.common.**`, `com.applovin.**`. In the release mapping those three trees hold 2573 unrenamed classes (670 + 579 + 1324), which is 28 percent of the 9254 unrenamed classes. The other 6681 unrenamed classes are kept by something else (SDK consumer rules, or R8 decisions I did not trace), so dropping these three rules would NOT by itself give a clean result. If SDK rules did not re-keep them, the best case would be 5655 of 12336 renamed (about 45.8 percent); that is an upper bound, not a prediction.
- These three rules are broad keeps of third-party code, the pattern rule 2 of `aos17.MD` warns about (it names `-keep class ** { *; }`; these are narrower but similar in spirit).
- **Risk of touching them.** `aos17.MD` says to stop before changing rules that could break AdMob or AppLovin. Both SDKs ship their own consumer rules, so these three lines may be redundant, but that is not proven. A change needs a release build and ad smoke on a device (test ads only).
- **Merged config.** `configuration.txt` has 307 `-keep` lines and no `-dontobfuscate`, `-dontshrink`, `-dontoptimize`, `-keep class **` or `-keep class kotlin.**`.
- **DEX size.** release dex files: 1.42, 7.75 and 0.46 MB (about 9.6 MB in total), under the 10 MB line for an app.
- **ApplicationExitInfo.** No use of `ApplicationExitInfo`, `REASON_MEMORY_LIMITER` or the `MemoryLimiter` string anywhere in `app/src/main`. Not done.
- **Cache release when the app leaves the screen.** `RApplication.onTrimMemory` clears or trims `BitmapCache` by level (`RApplication.java:111-124`). `BitmapCache` is an `LruCache` with `sizeOf` in KB (`BitmapCache.kt:78-86`), which is the byte-based form the plan asks for. There is no `ProcessLifecycleOwner` `ON_STOP` cache clear: `ProcessLifecycleOwner` is only used to observe app-list events (`RApplication.java:~287`). The plan says `onTrimMemory(UI_HIDDEN)` alone is not enough, so this is a gap, not yet proven to matter for this app.
- **Bitmaps.** Icon decode uses `ARGB_8888` (`UtilBitmap.kt:43`); no `RGB_565`, no `Bitmap.Config.HARDWARE`, no `ImageDecoder`.
- **Reflection and Gson.** No Gson, `@SerializedName`, Moshi or `System.load`. `Class.forName` appears three times, only to detect `androidx.test` (`Activity.kt:177`, `ActHome.java:649`, `RApplication.java:89`).
- **Leaks.** `SuperWebViewActivity.onDestroy` destroys the WebView (`:237-243`). Other leak classes were not re-audited here; the earlier audit covers them.

### 04/2027, large screens and sign-in

- **Orientation locks.** `AndroidManifest.xml` declares no `screenOrientation` and no `resizeableActivity`. Code sets `requestedOrientation` only in three extension functions in `ext/Activity.kt:97-112` (`toggleScreenOrientation`, `changeScreenPortrait`, `changeScreenLandscape`); I found **no caller** in `app/src`, so they are dead code and no lock is applied.
- **Config changes.** Several activities declare `configChanges="orientation|screenSize|screenLayout|smallestScreenSize"` (manifest lines 157, 178, 199, 211, 237), so a rotation or fold does not recreate them. The plan asks that state also survive a recreate; that is NOT verified on a device here.
- **Responsive layout / state.** Not audited in this pass (needs `WindowSizeClass` style checks and device screenshots).
- **Tier 3 foldable quality with screenshots.** NOT DONE; needs a fold or large-screen device or emulator. The S24U is a slab phone, not a foldable.
- **Soft keyboard after rotation.** `windowSoftInputMode` is not declared in the manifest. Not examined for the search field behaviour.
- **Zero-Tap Sign-In.** Not applicable: no account or login in the app.

### 08/2027, targetSdk 37

- **Already met in the build:** `compileSdk 37` and `targetSdk 37`. That also means the "only when targetSdk is 37" group of Android 17 changes already applies to the current build, so these are live now, not future:
  - `ACCESS_LOCAL_NETWORK`: no `Socket`, `DatagramSocket`, `NsdManager`, `192.168` or `10.0.` use in `app/src/main`; the WebView only loads an HTTPS allowlist. The ad SDKs could still talk to the LAN; I cannot see that from this source.
  - SMS OTP: no `READ_SMS`, `RECEIVE_SMS` or `SMS_RECEIVED`. Not affected.
  - Bluetooth RFCOMM: no `BluetoothSocket` or RFCOMM read loop; only an intent to open Bluetooth settings (`QuickActionEngine.kt:291`). Not affected.
  - Reflection on `static final`: none found in app code.
  - Large-screen orientation locks being ignored: no locks are applied (see above).
- **Permissions declared:** `REQUEST_DELETE_PACKAGES`, `AD_ID`, `POST_NOTIFICATIONS`, `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `CAMERA`, `ACCESS_WIFI_STATE`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `READ_CONTACTS`. None of the new Android 17 permission rules applies to them as far as the plan lists; I did not check each against Play's own policy pages.

## Status table

| Milestone | Status | Why |
|---|---|---|
| 15/02/2027 R8 at least 25 percent | CORRECTED in round 2: not enforced below the 10 MB DEX floor (9.63 MB now); real `r8.json` suggests about 26 percent | first-half wording said AT RISK from a hand-made proxy; see section B |
| 15/02/2027 memory | PARTLY | byte-based LruCache and onTrimMemory exist; no ApplicationExitInfo, no ON_STOP cache clear |
| 04/2027 large screens | NOT VERIFIED | no locks in source, but no device or screenshot proof; Tier 3 needs a foldable |
| 04/2027 Zero-Tap Sign-In | NOT APPLICABLE | no login |
| 08/2027 targetSdk 37 | MET in build | already 37; no LAN, SMS or RFCOMM use in app code |

## Decisions the owner must make before phase 2

1. Narrow or drop the three SDK keep rules (`proguard-rules.pro:28-29,33`)? It is the one obvious lever on the R8 number (28 percent of what stays unrenamed), but not the only one, and it touches AdMob and AppLovin, which `aos17.MD` lists as a stop point. It needs a release build plus a test-ad smoke on a device.
2. Add `ApplicationExitInfo` logging on start (with a `last_seen` guard) and a `ProcessLifecycleOwner` `ON_STOP` cache clear? Small code, new behaviour in production.
3. Remove the three dead orientation functions, or leave them?
4. Is a foldable or large-screen emulator available for the Tier 3 evidence?

I stop here, as the plan requires, until one of these is confirmed.

---

# Owner picks and results (2026-12-27)

The owner confirmed two items: try narrowing the three SDK keep rules and re-measure R8, and add `ApplicationExitInfo` reporting plus a cache cut on `ON_STOP`.

## 1. R8 keep rules: no effect, change reverted

- I removed the three keeps (`gms.ads.**`, `gms.common.**`, `applovin.**`) from `app/proguard-rules.pro`, rebuilt `minifyProductionReleaseWithR8` and compared: **identical** (12336 classes kept, 3082 renamed, 9004 removed, same DEX size). To make sure this was not a cached build, I looked at the merged `configuration.txt`.
- Reason: the same three keeps come back from the libraries' own consumer rules. `AdmobApplovinWrapper-1.8.5/proguard.txt` carries `-keep class com.google.android.gms.ads.** { *; }` and the `gms.common.**` one; `applovin-sdk-13.6.3/proguard.txt` carries `-keep class com.applovin.** { *; }`. An app cannot un-keep what a library keeps, so the app's copy was redundant and removing it changes nothing. I restored the file; no change shipped.
- Where the real lever is: the wrapper's own `admob-wrapper-sdk/consumer-rules.pro` lines 65-69 (a separate repo, `royt93/AdmobApplovinWrapper`). Even there, AppLovin's own rule keeps 1324 `com.applovin` classes, which only the vendor can change. Narrowing the wrapper's rules is an SDK release plus an ad smoke test, and `aos17.MD` lists AdMob and AppLovin as a stop point, so I did not start it.
- Proxy after the new code (see item 2): 3085 of 12341 renamed = **24.998 percent**, still 2 classes short of 25.000. Adding the new classes moved it by 0.014 points; this is not an improvement in any meaningful sense and I did not tune classes to cross the line. The proxy is my own count of renamed class names, not Google's metric, and optimization is still not measured.

## 2. ApplicationExitInfo reporting and cache trim

- `util/ProcessExitReporter.kt`: at start, off the main thread and only on API 30+, reads the app's own exit history, recognises both Android 17 forms (`REASON_MEMORY_LIMITER` = 17, or `REASON_OTHER` = 13 with "MemoryLimiter" in the description), reports each exit once through a last-seen mark kept in `process_exit_state.xml`, and logs importance and RSS in MB. That prefs file is excluded from cloud backup, legacy backup and device transfer (both rule files and `BackupRulesTest`).
- No analytics or crash SDK exists in the app, so the only sink is logcat (`Log.w`). Nothing reaches the owner remotely; adding Crashlytics would be a new dependency and a separate decision.
- `util/BackgroundCacheTrimmer.kt`, registered on `ProcessLifecycleOwner` in `RApplication.onCreate`: when the whole process stops it trims `BitmapCache` to 50 percent. I chose half, not a full clear, because a launcher is left and re-entered constantly and a full clear would reload every visible icon on each return. The saving is modest: on the S24U the cache held about 8.4 MB and went to 4.2 MB.
- Tests: `ProcessExitReporterTest` 7, `BackgroundCacheTrimmerTest` 3 (includes a check that the default trimmer really shrinks the real cache), `BackupRulesTest` 5 (2 went red when the new rule was withheld). Six mutations (drop reason 17, drop the description check, drop the last-seen filter, never save the mark, never trim, trim to zero) each turned tests red.
- Lint found a real defect on the way: the API 30 call was reachable on `minSdk` 25. Fixed with `@RequiresApi`; lint is back to 0 issues.

## 3. Checks on the S24U (Android 17, API 37.0)

- Cache trim on a real device: leaving the app logged `Trimmed cache to 50% (4196KB / 32768KB)` after the process stopped.
- Exit history on a real device: after a force-stop and restart, `last_seen_ms` was written and matched the stop time (7 seconds before the read); no errors; no memory-limiter line, correctly.
- **Memory-limiter kill NOT reproduced.** `am memory-limiter status` reports `disabled` on this phone, and a 1 percent manual limit on the app's own PID did not kill it. So the path "limiter kills the app, next start logs it" is covered by the unit tests only, not by a real kill.
- Correction to `aos17.MD` line 96: the command is `am memory-limiter manual <PID> <PERCENT|none>`; the example `manual 200` is missing the PID and the percent range is 1 to 99.

## Status after this round

| Milestone | Status |
|---|---|
| 15/02/2027 R8 at least 25 percent | CORRECTED in round 2 (section B): below the DEX floor, so not enforced now; margins are thin (0.37 MB of DEX, about 1 point of score) |
| 15/02/2027 memory | IMPROVED: exit reporting and process-stop trim added and tested; real limiter kill not reproduced |
| 04/2027 large screens | NOT VERIFIED (unchanged) |
| 08/2027 targetSdk 37 | MET (unchanged) |

Host gate after the change: 2139 tests, 0 failures, lint 0 issues, secret scan exit 0.

---

# Round 2 (2026-12-27): official sources, real r8.json, large-screen and state checks

## A. What the official pages say (fetched today)

- **R8 floor** (`developer.android.com/google/play/vitals/code-optimization`, `support.google.com/googleplay/android-developer/answer/17492799`): from 15 Feb 2027 each of shrinking, optimization and obfuscation must reach 25 percent, but the "bad behavior" threshold applies only when the uploaded artifact has at least **10 MB of uncompressed DEX (apps)** or 50 MB (games). Below that floor Play Console shows informational recommendations only.
- **How Play scores it:** for bundles built with a patched AGP (8.11.2+, 8.12.3+, 8.13.0+, 9.0.0+) Play reads the percentages from the `r8.json` inside the bundle. This project uses AGP 8.13.0, so it is in that group.
- **Other dates**, per the same pages and the adaptive-quality blog post: April 2027 Tier 3 large-screen quality (with foldable screenshots at submission) and Zero-Tap Sign-In for apps with a sign-in; August 2027 new and updated apps must target API 37.
- **Orientation locks:** with targetSdk 37, orientation, resizability and aspect-ratio restrictions no longer apply on screens of at least sw600dp; exceptions are games and screens below sw600dp.
- **Memory limiter:** Android 17.0 and 17 QPR1 return `REASON_OTHER` with `MemoryLimiter:AnonSwap` in the description; 17 QPR2 (API 37.2) returns `REASON_MEMORY_LIMITER` (17). The code matches both (it looks for the substring `MemoryLimiter`, which contains the documented string).
- **Correction to my round-1 text:** the official page gives the test command as `am memory-limiter manual <pid> <limit>|max|none`, with the limit as an integer number of **MB**. The S24U's own `am help` printed a percentage (1 to 99). The two disagree; I cannot tell which is right for which build. My earlier "1 percent limit did not kill the app" therefore proves nothing either way.
- **Not found on official pages in this pass:** `analyzeReleaseR8Config` is documented only for AGP 9.3.0 and later (the project is on 8.13.0, so its absence is expected). The Android CLI command `android analyze` that Google says matches Play's numbers is not installed here (the `android` binary on this machine is the old SDK tool).

## B. Real numbers from the release bundle (replaces the hand-made proxy)

Built locally with `bundleProductionRelease` (signed with the existing release key, not uploaded), then read from `BUNDLE-METADATA/com.android.tools/r8.json` (R8 8.13.6):

| Item | Value |
|---|---|
| Uncompressed DEX in the bundle | 1.42 + 7.75 + 0.46 = **9.63 MB** (floor for apps: 10 MB) |
| `stats/noShrinkingPercentage` | 73.48 |
| `stats/noOptimizationPercentage` | 74.04 |
| `stats/noObfuscationPercentage` | 73.75 |
| shrinking, optimization, obfuscation all enabled | yes (`options`) |

Reading these: the documentation does not define the `no...Percentage` fields. The most natural reading is "share of the code that is NOT subject to the step", which gives scores of about 26.5, 26.0 and 26.3 percent. That reading agrees with my own class-rename count (24.98 percent of class names, a stricter measure than fields and methods) and with the page's description of the scores as "percentage subject to". Treat it as an inference until confirmed with `android analyze` on the bundle you actually upload.

**Corrected status of the 15/02/2027 R8 milestone:** NOT ENFORCED AT PRESENT, and the scores look to be above 25 percent anyway. Two things keep it from being "safe":

- the DEX is only 0.37 MB under the 10 MB floor, so a few new libraries could cross it, and from then on the 25 percent line applies; the margin on the scores is about one point;
- this bundle is my local build, not the one you upload, and the scores come from an inference about field meaning.

My round-1 wording "AT RISK" overstated it; so did the aos17 table row in the first half of this file.

## C. Large screens and state (host evidence, Robolectric)

- `LargeScreenOrientationGuardTest` (4 tests): the manifest contains no `screenOrientation`, `resizeableActivity`, `minAspectRatio` or `maxAspectRatio`, and no source file under `app/src/main/java` uses an orientation-lock API outside a comment; the scanner itself is tested on sample inputs. Deleting the three helper functions made the guard's mutation (restoring them) go red.
- `ActHomeAdaptiveSearchStateTest` (2 tests): with the search open and a query typed, growing the window to 840x600 dp and back (the manifest handles those changes, so the same activity stays) and a real activity recreation both keep the query and keep the search open. A mutation that clears the field on a configuration change turned it red.
- Existing device tests that already cover rotation: `AdaptiveOrientationWidgetTest`, `AdaptiveMultiWindowIntegrationTest`.
- **Not verified:** none of this ran on an Android 17 device or a foldable; Robolectric is an emulation of the framework. Tier 3 needs screenshots from a large-screen device or emulator, and the S24U is a slab phone. The device was not connected during this round (only the Pixel was attached, which the owner told me not to use), so no S24U run was made.
- Android 17 also stops restoring the on-screen keyboard after a configuration change the app does not handle itself. ActHome handles its own, so it does not recreate on rotation or fold; the activities without `configChanges` (`LensManagementActivity`, `LensSettingsActivity`, `SplashAct`) would lose the keyboard after a rotation. Whether that matters (do they have a text field the user is typing in?) is not checked.

---

# Round 3 (2026-12-27): S24U on Android 17, the three activities, DEX margin

## D. Device runs on the S24U (Android 17, API 37.0, 1080x2340), debug build

- Four existing device test classes about rotation and recreation passed: `LensManagementStateRestorationTest` 3, `AdaptiveOrientationWidgetTest` 3, `AdaptiveMultiWindowIntegrationTest` 2, `LanguageSheetSurvivesRecreateTest` 2 (all `OK`; logs in `evidence/aos17/`). No ad window appeared during them.
- What this proves: those flows work on a real Android 17 phone. What it does not: they run on a phone-sized screen, so the Android 17 behaviour that ignores locks on sw600dp and wider screens, and Tier 3 foldable quality, are still not exercised.

## E. The three activities without `configChanges`

- `SplashAct`, `LensManagementActivity` and `LensSettingsActivity` recreate on rotation. None of their three layouts contains a text field. The only text input reachable from them is the lens rename and group-name dialog (`LensDialogs.textInput`), which `LensManagementActivity` already restores with its draft after a recreate (UI-032; covered by `LensManagementStateRestorationTest`, passing above).
- Android 17 no longer restores the soft keyboard after a configuration change the app does not handle. I measured what that costs here with a throwaway probe test (since deleted): open the rename dialog, then recreate the activity. Result on the S24U, three runs, identical: the keyboard was not shown before the recreate (the dialog does not ask for it) and not shown after; the dialog and its draft were restored. So there is no keyboard to lose and the Android 17 change does not make this screen worse. The user taps the field to type, before and after.
- Not measured: whether a keyboard that the user had opened by tapping the field comes back; the probe did not tap the field.

## F. Memory limiter on a real device

- `am memory-limiter status` prints `Memory limiter disabled` on this phone. Google's page says the `ignore`, `manual` and `status` commands "have no effect on a device which does not impose memory limits". I set `manual <pid> 30` (the page's unit is MB) on the app's process, which holds about 580 MB (debug build, 267 apps); the process stayed alive after 10 s, which is what the page predicts. So a real memory-limiter kill cannot be reproduced on this phone, and the code path stays covered by unit tests only.
- The `ApplicationExitInfo` history on the phone (reasons 10 "user requested" and 3 force-stop only) contains no limiter entry, as expected.

## G. DEX margin check

- New `scripts/check_r8_margin.py` (documented in `CLAUDE.md`, 11 tests in `scripts/test_check_r8_margin.py`, mutations red): reads a release bundle, prints uncompressed DEX and the three scores (100 minus the share in `r8.json`), exit 0 fine, 1 a score under 25, 2 thin margin (DEX at least 9.0 MB since round 6, was 9.5, or a score under 26), 3 unreadable.
- On the bundle built here: DEX 9.63 MB (floor 10, not enforced), scores shrinking 26.52, optimization 25.96, obfuscation 26.25. Exit 2, WARN: the optimization score is 0.96 point above the line, the DEX 0.37 MB under the floor.
- It is a script outside the Gradle gate, on purpose: it needs a release bundle (a minutes-long R8 build) and a signing key, which the host gate does not have.

---

# Round 4 (2026-12-27): raising the optimization margin, and the sign-in requirement

## H. What actually moves the R8 scores (local experiments, nothing committed)

All numbers come from `scripts/check_r8_margin.py` on a locally built `bundleProductionRelease`. The baseline was built twice and gave identical numbers, so the builds are deterministic.

| Experiment | DEX | shrinking | optimization | obfuscation |
|---|---|---|---|---|
| Baseline (HEAD) | 9.63 MB | 26.52 | 25.96 | 26.25 |
| Remove the app's three Room keep rules | 9.56 MB | 26.43 | 25.88 | 26.16 |
| Ignore the wrapper's own rules (`optimization.keepRules.ignoreFrom`) and re-add them minus the five broad Google keeps | 8.41 MB | 60.12 | 59.23 | 59.60 |

- The app's own rules are not the lever: its 183 unrenamed classes are 1.5 percent of the output, mostly Room and manifest components. Removing the Room rules changed nothing useful (all three scores moved down by 0.08 to 0.09, cause not investigated), so they stay.
- The lever is the wrapper's `consumer-rules.pro`. Dropping five lines (`com.google.android.gms.ads.**`, `com.google.ads.**`, `com.google.android.gms.internal.ads.**`, `com.google.android.gms.common.**`, `com.google.android.gms.ads.identifier.**`) takes each score from about 26 to about 60 percent and shrinks the DEX by 1.2 MB. My round-2 "upper bound" of 35 percent counted class names only; Play's score also counts fields and methods, which is why the real figure is higher.
- Official wording on the field meaning (a search result and a GitHub issue that quotes it, since the Android pages do not define it): `noXPercentage` is the share of code not processed and Play's score is 100 minus it. This supports the inference used so far.

## I. Does an ad SDK that lost those keeps still work? (S24U, Android 17, test ads only)

- Built a debug variant with minification on and the narrowed wrapper rules, installed it over the existing debug app on the S24U (same signature, data kept), and used it. Everything below was a Google test ad (each carried the "Quảng cáo thử nghiệm" label), closed with Back as you asked.
- App Open: a test ad appeared at launch. Banner: a 468x60 test banner loaded on the home screen. Rewarded: the "watch ad for 3 days VIP" flow showed a test video ad, its countdown ended, and the log shows `grantVipDays ✅ 3 days`.
- No crash in the crash buffer, no `NoSuchMethodError`, `NoSuchFieldError`, `AbstractMethodError` or `IllegalAccessError` from the app in the session. Log noise from `com.bytedance.*` `ClassNotFoundException` lines (optional Pangle classes inside the ad SDKs) is there; I did not compare it with an unmodified build, so I cannot say whether it is new.
- NOT covered: the interstitial (no screen triggered one), the UMP consent form, the AppLovin provider (the build uses AdMob, `IS_ENABLE_ADMOB=true`), a minified release build on a device, and the AppLovin MAX path. Minified debug is a good smoke test but is not the shipped artifact.
- Afterwards: the test VIP grant was removed from the SDK ledger (no VIP keys left), the app was reinstalled as the normal debug build, `build.gradle` and `proguard-rules.pro` were restored (git shows no change), and temp files were deleted.

### I2. Round 5 additions (S24U, Android 17)

- Interstitial test ad now covered (About button): shown, closed, About opened, no crash. See `WRAPPER_R8_PROPOSAL_2026-12-27.md`, round 5.
- Keyboard after a tap, then recreate: in the language sheet's search field (`etSearch`) the keyboard was shown (`mInputShown=true`, screenshot as positive control). Switching night mode recreated `ActSettings`; the sheet was restored but the keyboard was gone and the field had no focus. So on Android 17 an unhandled recreate drops the keyboard of a field the user was typing in. Not a crash. Cause: the field is already unfocused when the sheet's state is saved (after `onStop`), so nothing remembered it. Fixed in `LanguageBottomSheetDialogFragment` (focus read in `onPause`, saved, then focus and IME requested again after restore). Device test `LanguageSheetKeyboardAfterRecreateTest` was red before the fix (focus not restored) and is green after; the four existing language sheet device tests still pass (10 tests, S24U).


### I3. Round 6: large screen simulated on the S24U

- Method: `wm density 240` (720dp wide, 1560dp tall) and `wm size 2340x1080` (1560x720dp), then reset to the original `480` density and no size override (checked afterwards). Not a real foldable.
- `ActSettings`: tabs centred, more toolbar icons visible, the language sheet is narrower than the screen. `ActHome`: the search bar and the icon grid use the wide window. In both orientations the app sat at the full simulated size, so no orientation lock is in the way.
- Not covered: posture changes, split screen, real hinge devices.

### I4. Round 6: minified release on the S24U

- With the owner's approval the debug app was uninstalled (its data is gone) and the signed `production` release APK (same bundle numbers: DEX 8.41 MB, about 60 percent) was installed and run on the S24U, Android 17.
- Terms accepted, language chosen, banner and interstitial shown; every ad carried the "Quảng cáo thử nghiệm" label (the device is a registered test device even for the release build). Closed with Back, never tapped. About opened after the interstitial.
- No crash, nothing in the crash buffer, no `NoSuchMethodError`, `NoSuchFieldError`, `NoClassDefFoundError`, `AbstractMethodError`, `IllegalAccessError` or `ClassCastException`, 0 `ClassNotFoundException`.
- Afterwards the release app was removed and the normal debug build reinstalled (clean app data).
- Still not covered: UMP form (no EEA), AppLovin (deferred), rewarded and App Open ads on the release build.

### I5. Round 6: UMP form attempt on an OPPO CPH1989 (Android 11), inconclusive

- The S24U dropped off adb, so with the owner's word ("dùng device đang cắm usb") the plugged OPPO CPH1989 (serial recorded in memory only) was used.
- A temporary local patch (`umpDebugGeography = "EEA"` plus this device's UMP hash from the log) went into a minified debug build with the repo's R8 rules; both source patches were reverted afterwards and `git status` is clean.
- Result: the UMP log still showed `IABTCF_gdprApplies 0` and no form appeared, so the simulated EEA region was not applied. Cause not found (possible: the hash was not forwarded to UMP as a debug device, or the wrapper ignores the geography). The 2026-12-14 proof on the S24U devDebug stands; nothing new is proven about the form under the narrowed rules.
- Device state left behind: the temporary EEA-patched debug app is still installed on the OPPO (adb dropped before it could be removed), plus an old `com.mckimquyen.lenslauncher.test` package that was there before.

### I6. Round 6: rewarded and App Open on the OPPO, UMP retry (owner: use the OPPO)

- Device: OPPO CPH1989, Android 11, shared with another session (a `com.royt93.coloring` screen appeared once); my taps stayed inside the launcher.
- Minified debug build with the repo's R8 rules: banner and rewarded test ads worked; the log showed the reward earned and `grantVipDays` for 3 days; App Open appeared earlier on the same device with the same rules. No `NoSuchMethodError`, `NoClassDefFoundError`, `ClassCastException` from the app.
- Signed `production` release APK on the same device: the banner and rewarded ad were labelled "Quảng cáo thử nghiệm", the reward was granted (VIP screen showed the ad-free state), crash buffer empty for the app. Release logs are stripped, so only the screen proves the reward.
- UMP retry with the temporary EEA patch: no form again and no consent lines in the log of that run, so the cause is still unknown. From the wrapper bytecode: `ConsentBridge` builds debug settings only when the geography is not `DISABLED` or a hash list is non-empty, and maps `EEA`, `NOT_EEA`, `US_STATE`. Patches were reverted, `git status` is clean.
- Cleanup: the launcher app was removed from the OPPO; the older `com.mckimquyen.lenslauncher.test` package that was already there was left alone.

### I7. Round 6: UMP root cause of the failed attempts

- Wrapper bytecode: `ConsentBridge` takes the geography from `umpDebugGeography` and the device hashes from the separate `umpTestDeviceHashedIds` config field. Earlier attempts put the hash into the AdMob test-device list, so the log said `testDevices=0` and UMP ignored the debug settings.
- Retest on the OPPO with both fields in the DSL (temporary patch, reverted): the log shows `UMP DEBUG geography=EEA, testDevices=1`, UMP writes `IABTCF_gdprApplies 1`, then `consent form completed or not needed` and `canRequestAds=true`. A screenshot sequence showed no form.
- So EEA is applied, but the form did not appear on this run. Likely cause: no published GDPR message for this app in the AdMob account, or an already-obtained state; not confirmed. The 2026-12-14 S24U proof of the form stays the reference.

### I8. Round 6: UMP rerun on the OPPO (owner: use the OPPO for every session)

- Both fields set correctly (`umpDebugGeography = "EEA"`, `umpTestDeviceHashedIds` with this device's hash, temporary patch, reverted): log `UMP DEBUG geography=EEA, testDevices=1`, `IABTCF_gdprApplies 1`, `consent fetch OK`, then `consent form completed or not needed`, `canRequestAds=true`.
- UMP then logged `Wall html loaded` and `load_complete status ok` (the form page itself loads) and a `ViewConfiguration` warning about a non-visual context inside the UMP SDK; screenshots every 2 s showed no form on screen.
- Reading: the wrapper reports the form as not needed before UMP finishes loading it. Whether that is the wrapper's call order or a missing GDPR message in the AdMob account cannot be told from the app side, and the wrapper is out of scope. Still not proven under the narrowed rules; the 2026-12-14 S24U proof remains the reference.
- Guard added: `UmpDebugSettingsGuardTest` fails if either UMP field is committed to app code (checked red by mutation).

### I9. Round 7: UMP form shown and AppLovin test ads verified (OPPO CPH1989, Android 11, unminified devDebug)

- UMP root cause found: the hash in `umpTestDeviceHashedIds` was wrong. UMP prints the right one on the first request (`Use new ConsentDebugSettings.Builder().addTestDeviceHashedId("...")`); a hash that does not match this device is ignored, so UMP wrote `gdprApplies 0` and showed nothing. The I5 to I8 conclusion "wrapper order or unpublished AdMob message" is withdrawn.
- With the hash from the log (temporary patch, reverted): `UMP DEBUG geography=EEA, testDevices=1`, `gdprApplies 1`, the Google test consent form (Consent / Do not consent / Manage options) appeared after the Terms dialog and stayed until answered. Tapping Consent logged `dismiss CONSENT_SIGNAL_SUFFICIENT`, then ads loaded and a banner test ad showed.
- AppLovin (temporary `isEnableAdmob = false`, reverted): init OK, `Test Mode - enabled`, interstitial, App Open and rewarded loaded, interstitial shown (labelled test ad) and closed, About opened, next interstitial reloaded. Banner failed with code 204 (no fill). The build is unminified.
- AppLovin test interstitial: Back is ignored on its end card; the invisible close area at the top right closes it.
- Not covered: AppLovin on a minified build, AppLovin rewarded shown, UMP form on a minified or release build. The app was removed from the OPPO and `git status` was clean apart from this file.

### I10. Round 7: UMP on a minified debug build (Pixel 7 Pro, Android 17, AdMob test ads only; owner: use the Pixel)

- Build: `assembleDevDebug` with a throwaway init script that turns on R8 for debug with the release rules (`proguard-rules.pro`, `proguard-ads-wrapper.pro`, wrapper consumer rules ignored); no tracked file changed apart from the temporary UMP patch below. `mapping.txt` shows the build is minified.
- Temporary patch (reverted): `umpDebugGeography = "EEA"` and the hash this Pixel printed in logcat.
- Result: `gdprApplies 1`, `Wall html loaded`, the Google test consent form appeared; Consent logged `dismiss CONSENT_SIGNAL_SUFFICIENT` and `complete`, the provider initialised, App Open, interstitial and rewarded loaded, and a labelled test App Open ad showed and closed with Back. No `FATAL EXCEPTION`, no `ClassNotFoundException`, `NoSuchMethodError` or `NoClassDefFoundError`.
- Pixel state: app prefs and databases were saved before the test and restored after (`gdprApplies 0` again), a clean `devDebug` was installed over the test build, `com.royt93.coloring` was not touched.
- Still not covered: AppLovin on a minified build, AppLovin rewarded shown, a signed release build on a device.

## J. Options for the owner (the build change touches `build.gradle`, so it is yours to approve)

1. **Fix it in the wrapper repo** (Google's own guidance prefers this over filtering): narrow `consumer-rules.pro`, publish a new tag, bump the launcher, Compass and Watermark one at a time. Cleanest, slowest. Proposal: `WRAPPER_R8_PROPOSAL_2026-12-27.md`.
2. **Filter locally in the launcher now**: `optimization { keepRules { ignoreFrom('com.github.royt93:AdmobApplovinWrapper') } }` plus a copy of the wrapper's rules without the five broad lines. Works today (measured above). Cost: you now maintain a copy of the wrapper's rules and a wrapper update that adds a needed keep will not reach the app (Google's page warns about exactly this).
3. **Do nothing**: the margin is thin but not enforced while the DEX stays under 10 MB. A new library could change that.

## K. Zero-Tap Sign-In (April 2027)

- Applies to apps that support sign-in; games and apps with no account are out of scope (support.google.com answer 17492799, per the round-2 source check).
- The launcher has no sign-in: no credentials, auth, Google Sign-In or Firebase Auth artifact anywhere in the dependency verification list, no `GET_ACCOUNTS` or similar permission in the merged release manifest, no login or account code, and no sign-in string. VIP is a local entitlement (redeem code, rewarded ad) held in the ad SDK's own storage.
- Conclusion: NOT APPLICABLE for the launcher. Compass and Watermark were not re-audited for this in this round.

