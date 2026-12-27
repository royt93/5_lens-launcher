# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Android home-screen launcher ("Fisheye Launcher" / "Lens Launcher"). Package `com.mckimquyen`, applicationId `com.mckimquyen.lenslauncher`. Mixed Kotlin + Java codebase (newer code is Kotlin; several core classes — `RApplication`, `ActHome`, `ActSettings`, `ActAbout`, `AppAdapter`, `UtilIconPackManager`, `UtilAppSorter`, `UtilCalculator`, `Logger` — are still Java). minSdk 25, target/compileSdk 37.

Two product flavors (dimension `type`): `dev` and `production` (app name differs: "Fisheye Launcher DEV" vs "Fisheye Launcher"). Build types: `debug` (AdMob test ad unit IDs, unminified) and `release` (real AdMob IDs, minified/shrunk, requires signing). This gives variants like `devDebug`, `productionRelease`, etc.

## Build / test / lint

```bash
./gradlew assembleDevDebug              # build a debug APK, no signing needed
./gradlew assembleProductionRelease     # release build — fails fast if signing isn't configured (see below)

./gradlew testDevDebugUnitTest          # JVM unit tests (Robolectric + JUnit4 + Mockito)
./gradlew createDevDebugUnitTestCoverageReport  # same tests plus JaCoCo (~80 s); report in app/build/reports/coverage/test/dev/debug/
./gradlew test --tests BitmapCacheTest  # single test class
./run_tests.sh                          # wrapper: runs `./gradlew clean` first, then `./gradlew test`, tees to test_output.log

./gradlew connectedDevDebugAndroidTest  # instrumentation tests, needs a connected device/emulator
./gradlew lintDevDebug                  # Android Lint
python3 scripts/test_release_signing_contract.py   # checks the release-signing contract above
python3 scripts/check_r8_margin.py [bundle.aab]       # DEX size and R8 scores of a release bundle against Play's 10 MB / 25 percent thresholds (exit 2 = thin margin)
```

The only CI is `.github/workflows/secret-scan.yml` (gitleaks on push/PR to `dev`/`master`; `scripts/check-secrets.sh` is the local equivalent). There is no build/test CI by owner decision. Branches: work on `dev`, PRs target `master`.

`:baselineprofile` is a second Gradle module (macrobenchmark, minSdk 28, always targets the `production` flavor) that generates the baseline profile and measures cold start; it is not shipped.

Release signing (`assemble*Release`, `bundle*Release`) reads `ANDROID_RELEASE_STORE_FILE` / `_STORE_PASSWORD` / `_KEY_ALIAS` / `_KEY_PASSWORD` from the environment first, falling back to an untracked `keystore.properties` (copy `keystore.properties.example`). A release-artifact task throws a `GradleException` at configuration time if none of this is present; debug builds never need it.

Release R8 ignores the ad wrapper's own consumer rules (`optimization.keepRules.ignoreFrom` in `app/build.gradle`) and uses `app/proguard-ads-wrapper.pro`, a copy of them without five blanket Google keeps (Play's R8 metric, measured 26 to 60 percent). When bumping `AdmobApplovinWrapper`, re-copy its AAR `proguard.txt` into that file and update `WRAPPER_VERSION`; `AdsWrapperKeepRulesCopyTest` fails until you do.

Dependency verification is enabled (`gradle/verification-metadata.xml`, checksums + signatures): adding or bumping a dependency fails the build until its entry is regenerated there (`./gradlew --write-verification-metadata sha256 <task>`), per `doc/task/done/p2-build-build-001-reproducible-dependencies.md`.

## Architecture

**Single source of truth for app data** is `app/RAppsSingleton` (Kotlin `object`-style singleton, lazily created, all mutation synchronized). It holds the current `List<App>` snapshot; app icons live separately in `util/BitmapCache` (an `LruCache`), keyed by `App.iconCacheKey` — a composite of component name + package version + icon-pack identity, not the bare package name, so icon-pack switches and app updates invalidate correctly (see `doc/task/done/p1-core-core-002-icon-cache-invalidation.md`).

**Refresh pipeline**: `services/TaskUpdateApps` queries `PackageManager` off the main thread (coroutines, not AsyncTask), builds a full apps+icons generation, and commits it atomically via `RAppsSingleton.replaceSnapshot(apps, icons)` — this is generation-guarded so a stale in-flight scan can't clobber a newer one. `services/TaskSortApps` re-sorts the current snapshot when the user changes sort settings. Both are triggered from `app/RApplication` (the `Application` subclass), which also dynamically registers the `services/BroadcastReceivers` inner receivers (apps edited / visibility changed / lock changed / loaded / background changed / night mode changed) — these are *not* declared as implicit manifest broadcasts because Android 8+ ignores those; `RApplication` registers them programmatically instead.

**Eventing**: `services/AppEventManager` exposes these as LiveData; observe it directly. (The `services/*Observable.kt` backward-compat wrapper classes that used to sit in front of it — `EditedObservable`, `LoadedObservable`, etc. — were removed once an audit confirmed every call site had already migrated to `AppEventManager`.)

**Persistence**: Room (`model/AppDatabase`, `model/AppPersistent`, `model/AppPersistentDao`) stores per-app user state that must survive process death and isn't re-derivable from `PackageManager` — visibility, lock, favorite/folder/pinned-zone organization (`model/AppOrganizationRules`, `model/PinnedZone`), open count, custom order. `AppPersistent` rows are keyed by `(LENS_ID, IDENTIFIER)` — see multi-lens workspaces below — with `OPEN_COUNT`/palette color staying global across lenses by design. Schema is at version 14 with `exportSchema = true` (JSON snapshots in `app/schemas/`, written by the `room.schemaLocation` kapt arg) — a schema bump needs a migration plus the new snapshot committed. Backup is deliberately split: `res/xml/backup_rules.xml` (API < 31) and `data_extraction_rules.xml` (API 31+) keep Room/layout data but exclude entitlement (`vip_screen_prefs`), search history and `app_preferences` as device-local; keep both files in sync when adding a prefs file. All DB access is async; `model/App` itself is an immutable data class with `copyWith*` methods used to apply DB/organization updates onto the in-memory snapshot without mutating shared references.

**UI shell**: `ui/ActSettings` (Java) is the `LAUNCHER`-category entry point; it hosts three tabs — `ui/FrmLens`, `ui/FrmApps`, `ui/FrmSettings` — via `adt/FragmentPagerAdapter` behind a `ViewPager2` + `TabLayoutMediator`. Each fragment casts its `context`/`activity` back to `ActSettings` to reach interfaces defined in `itf/` (`LensInterface`, `AppsInterface`, `SettingsInterface`) rather than holding a direct dependency. `ui/ActHome` is the separate `HOME`-category activity (what the OS launches when this app is set as the default launcher); `ui/ActFakeLauncher` is a disabled-by-default decoy activity toggled on/off at runtime purely to force the system's "choose default launcher" dialog. `ui/BaseActivity`/`ui/ActBase` centralize locale override (`util/LocaleHelper`, applied in `attachBaseContext`) and adaptive refresh-rate selection (API 30+).

**Rendering**: `views/LensView` draws the fisheye-style app grid; `views/LensGridCache` precomputes and caches per-cell grid geometry (base `RectF`s) so the hot `onDraw` path (continuous while dragging) reuses geometry and a single scratch `RectF` instead of reallocating every frame (`doc/task/done/p2-perf-perf-001-lens-render-hot-path.md`). `util/SmartFocusArranger` (opt-in, `FISH-006`) only reorders which app sits in which cell, ranked by open-count proximity to grid center — geometry stays untouched so the render cache stays valid.

**Multi-lens workspaces** (`FISH-008`): a user can have several independent "lenses", each with its own layout. `ui/ActHome` pages between them with a `ViewPager2` (`lensPager`) + `adt/LensPagerAdapter`, one recycled `LensView` per page, a `TabLayout` dot indicator (hidden for a single lens), and a long-press menu to add/rename/delete lenses. `model/LensWorkspace` (table `LENS_WORKSPACE`) owns the lens list; new installs seed the `default` lens from `RApplication`, existing installs get it for free from Room migration v11. Distortion factor and the Smart Focus toggle are per-lens but live in `util/UtilSettings` as SharedPreferences keys suffixed `_<lensId>`, not Room — a lens with no override inherits the shared unsuffixed key, so pre-multi-lens installs are unaffected.

**Search**: `search/AppSearchEngine` does local/offline ranked matching over the current app snapshot; `search/SearchHistoryStore` persists recent queries; `search/SearchResultAdapter` renders results. No network or IME-suggestion dependency for matching/ranking itself. The one exception (SEARCH-006) is the web-search fallback shown only when local results are empty: `ActHome` fires `Intent.ACTION_WEB_SEARCH` with the typed query, handing the request off entirely to the user's own default browser/search app — this app itself still makes no network call.

**VIP/ads**: `feature/vip/` (`ActVipManagement`, `VipPrefs`, `VipKeys`, `AdKeys`) gates ad-related behavior; AdMob + AppLovin ad unit IDs are wired through `BuildConfig` fields set per build type in `app/build.gradle`, not hardcoded in source.

**WebView**: `views/SuperWebViewActivity` / `util/WebViewSecurity` enforce an exact HTTPS host allowlist for both initial load and in-page navigation, reject dangerous URI schemes, and disable file/content access and mixed content — don't loosen this without checking `doc/task/done/p1-sec-sec-003-harden-webview-components.md`.

## Working with the backlog

`doc/task/README.md` is the source of truth for product/engineering backlog and owner decisions (scope, device policy, deferred/declined work). Stories move as whole files `doc/task/todo/` → `inprogress/` → `done/`, named `{priority}-{domain}-{id}-{slug}.md`. Read that file before assuming a feature is missing or a decision is still open — several things (CI gates, `store-assets` hardening) have been explicitly declined or deferred by the owner and should not be re-proposed without being asked.

`doc/feature.md` tracks feature-idea status (Implemented / In progress / Picked / Deferred / Skipped / Ideas) and is updated right after each owner decision. Older `doc/*.md` files (`FIX_SUMMARY`, `UNIT_TEST_SUMMARY`, `memory_leak`, …) are superseded historical snapshots — don't trust them over `doc/task/README.md`.

## store-assets/

A separate Next.js + Bun tool (`store-assets/`) for composing Play Store screenshots; it is not part of the shipped Android app and is out of scope for the launcher's product loop by owner decision. Build with `bun run build` inside that directory if you need to touch it.
