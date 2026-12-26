# aos17 audit, phase 0 and 1 (2026-12-27)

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
| 15/02/2027 R8 at least 25 percent | AT RISK | name obfuscation proxy is 24.98 percent; optimization not measured; official metric unknown |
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
