# CORE-013 — Findings from the 2026-12-28 read-only audit

| Field | Value |
|---|---|
| Type | probe, then fix if proven |
| Status | done 2026-12-28 |
| Priority | P3 |
| Evidence | E1: code reading only; fixes proven by host tests that fail without them |
| Epic | Robustness |
| Estimate | 3 SP |
| Risk | Low |
| Dependencies | none |

## Context and evidence
- `util/PolaroidExportHelper.kt`: only `Exception` was caught around `renderFrame`, so an `OutOfMemoryError` on a large lens ended the process. Fixed in `63e97d81` (`runExportGuarded`, 3 tests).
- `model/LensWorkspace.kt`: create, rename, delete and seed ran Room on `ApplicationScope` with no catch. Fixed in `d5cada07` via `AppPersistent.runGuarded`; `LensWorkspaceGuardedTest` (5 tests, 4 fail without the guard).
- `util/UtilIconPackManager.java`: a failed pack load left `mLoaded` false, so every app icon retried the parse, and a pack removed mid-scan left `mIconPackRes` null (NPE in `tryLoadFromComponentName`). Fixed in `415ac363`; `UtilIconPackManagerLoadTest` fails without the fix.
- `UtilIconPackManager.java` asset branch returned a parser bound to a stream the try-with-resources had already closed. **Not reproduced**: the host test with a strict stream stays green on the old code. The fix (read the asset fully before closing) is kept as a defensive change only.
- `util/UtilLauncher.kt` fallback re-disables `ActFakeLauncher` right after `startActivity`. **Skipped**: enable, start HOME, disable is the common trick for forcing the launcher chooser, the system resolves the intent inside `startActivity`, and there is no device evidence it fails. Revisit only with a failing device run.

## Round 2 (ui, search, services, adt)
- `search/SearchResultAdapter.kt`: icon and shortcut loaders had no catch and freed their key after the load. Fixed in `797bd193` (`loadReleasingKey`, 3 tests).
- `model/LensWorkspace.kt` `loadAll` unguarded, `FrmApps` lens picker could `show()` while finishing. Fixed in `6b1d927c`. `LensViewHolder.refreshLensList` callback has no finishing check: not changed, no failing scenario found.
- `ui/FrmSettings.kt`: binding saved values fired `notifyAppsEdited` and the badge event. Reproduced with 3 events before, 0 after (`FrmSettingsBindNoEventTest`). Fixed in `4c777403`.
- `adt/AppDiffCallback.kt` ignored `userId`. Fixed in `3fb78b4d`.
- `LensManagementActivity` group assign/ungroup swallowed `CancellationException`. Fixed in `62107fde` by reusing `runGuarded`; no activity-level host test (cancellation semantics covered by `SafeLaunchTest`).
- Hardcoded "Select Wallpaper" chooser title. Fixed in `45c776bc` (16 locales, AI translation).

## Round 3 (views, services, model, ActHome, vip, adt)
- `ui/ActHome.java` `isSameAppList` ignored `lensId` and `iconCacheKey`, so a switch to a duplicated lens skipped the update and later pin, hide and lock writes went to the previous lens. Fixed in `c5e088c6` (`ActHomeSameAppListTest`, 2 of 3 fail without it).
- App lock was written and read per lens, so a lens with no row or an older copy launched a locked app without the biometric prompt. Owner chose a global lock: `e9c7b103` writes every lens row and overlays any lock in `mergeLensPersistence` (`AppLockAcrossLensesTest`, 2 of 2 fail without it). Existing per-lens locks now apply everywhere.
- `SuperWebViewActivity.onReceivedError` hid the page for subresource failures. Fixed in `89b719db` via `shouldShowErrorLayout` (JVM test; the Robolectric WebView is unsupported).
- `LensView.requestIconReload` re-decoded an unloadable icon on every frame. Fixed in `2d8f9630` (failed keys cleared by `setApps`, 1 of 3 fails without it).
- `UtilAppSorter` lower-cased labels instead of using a collator (accented and Turkish labels misplaced): `2b8559a5`.
- VIP dates used a fixed `dd/MM/yyyy HH:mm`: `a41e77c6`. The 3-day progress fallback when `grantedAt` is missing was not changed (speculative).
- Four hardcoded English snackbars in `AppAdapter`: `6be84440` (17 locales, AI translation, `AppRowSnackbarStringsTest`).
- Measured on TECNO KJ7 (dev debug, 73 launcher apps), no fix needed: with `lastShells` icons dropped, PSS stayed in the same noise band (293-298 MB vs 297-304 MB, native heap 90 MB both), so the retained full-size icons are not a real cost at this scale. `replaceSnapshot` on the main thread took 26-30 ms for 73 apps, about two frames; it would need roughly 300 apps to reach 120 ms. Cold start on the debug build skips 89-116 frames (4 runs) and shows ActHome after 1.25-1.7 s. The log timeline puts it between Application ready and the first frame (activity inflation, no baseline profile in debug), so it is the normal first-frame cost of an unoptimized debug build, not a regression. Release numbers (`ColdStartupBenchmark`, `productionBenchmarkRelease` on KJ7, 10 iterations, median): baseline profile required 352.8 ms to first frame and 1,888.9 ms to full display, no compilation 423.5 ms and 2,009.2 ms. So release shows the first frame in about 0.35-0.42 s against 1.25-1.7 s on debug, and the profile does not regress (it is 16.7 percent faster to first frame). Full display is dominated by the app scan, as in PERF-004. The benchmark needed the dev debug build removed from KJ7 (different signature, no backup by owner decision) and dev debug was reinstalled afterwards, so the lens layout on KJ7 is back to defaults.
- Smoke on KJ7: Apps tab hide toggle showed the localized-resource snackbar "1.1.1.1 is now hidden" (English locale only), app restored to visible, 0 FATAL in the crash buffer. Duplicated-lens pin, app lock prompt and non-English snackbars were not run on device.
- Second smoke on KJ7 (13:22-13:29): "Add lens" copied Lens 1 into Lens 2; pinning 1.1.1.1 to the first zone in Lens 2 wrote `PINNED_ZONE=START` on the Lens 2 row only (Lens 1 row stayed `NONE`, read from the pulled Room DB). Vietnamese locale (`cmd locale set-app-locales`) showed "1.1.1.1 đã được ẩn" and "đã hiện lại". Locking 1.1.1.1 (owner authenticated the BiometricPrompt) wrote `APP_OPENED=0` on both the default and the duplicated lens rows; launching it from the duplicated lens opened the BiometricPrompt, cancelled with Back so the app did not start. Unlocked and the extra lens deleted afterwards (`APP_OPENED=1`, 1 lens, 0 FATAL). Lens 2 deleted and English restored afterwards.- Full host suite 2207 tests, 0 failures; `lintDevDebug` 0 errors.

## Round 4 (receivers, backup, search, intents)
Read-only audit, 10 candidates; 7 fixed with host tests, 3 left.
- `ActHome.consumeAutoExportExtra` called `Intent.removeExtra`, which unparcels the extras on API 30 and below, so a hostile Intent crashed the exported activity. Fixed in `9d8f3684` (`SafeIntentExtras.remove`; the helper is tested, the `ActHome` call site is not).
- `ContactSearchEngine`: `nhan` was listed before `nhan tin`, and the prefix was cut by its normalized length. Fixed in `8794781f` (the new `ContactSearchEngineTest` assertions failed before).
- `LayoutBackupIo.exportAsync` opened the destination in plain write mode, which may keep the tail of a longer old file. Now `wt` through `writeJson`, `5db5d430` (mock `ContentResolver` test).
- Import copied `appOpened` from the file into every row, so an older or edited backup unlocked apps without the prompt. Owner chose: an import can add a lock, never lift one. `replaceWorkspace` fixed and tested (red first), `b58c082a`; the v1 path in `WorkspaceBackupRoomStore.applyLegacyV1` got the same overlay by reading, no host test builds that store with a real Room.
- v2 import capped entries and text, not `selectedAppIds` and `temporarilyHiddenAppIds`. Capped at `MAX_IMPORT_ENTRIES_PER_LENS` in `5a9092be` (1 test, fails without it).
- `AppsUpdatedReceiver` rescanned on `PACKAGE_CHANGED` for our own package, raised by the `ActFakeLauncher` toggle. Skipped for that action only in `62e8fcdb` (`OwnPackageChangedTest`, 1 of 3 fails without it; `PACKAGE_REPLACED` still rescans).
- `RApplication.onCreate` launched `bootstrapWorkspace` before assigning `appRefreshPipeline`, so the startup import recovery, built on an IO thread, could read a null pipeline and not restart an in-flight scan. Fixed by moving the call after the pipelines (source-order test `RApplicationStartupOrderTest`, red before; the thread race itself is not reproducible on the JVM).
- Left alone: lens locks missing from a restored backup (owner: keep `lens_access_prefs` device-local, so this stays a documented limit), orphaned per-lens prefs after an import (UUID keys, harmless; the cleanup would race the rollback snapshot), the flashlight state (unverified at runtime).
- Full host suite 2216 tests, 0 failures; `lintDevDebug` 0 errors.
- Smoke on KJ7 (dev debug, fresh install): Export layout through the system picker wrote a valid v2 file (1 lens, 23,715 bytes, 0 FATAL); the file was deleted afterwards. This proves the `wt` export path works, not the truncation: no existing longer file was overwritten on the device, so the stale-tail case rests on the mock test. During this run keystrokes meant for the picker also reached a Coloring UI test that another session had running on the same device; the shared-device use was reported to the owner.

## Round 5 (services, adapters, ActHome, organization)
Read-only audit, 7 candidates; 4 fixed with host tests, 3 left (2 unreproduced, 1 unverified).
- `ActHome.isSameAppList` ignored favourite, folder, pinned zone, order and palette colour, so after a change that left the sort order alone the lens kept a stale `App` and a later pin wrote the old favourite and folder back. Fixed in `32b908e8` (5 new cases in `ActHomeSameAppListTest`, all fail without it).
- `AppOrganizationRules.normalizeFolder` accepted a zero-width space as a folder name and could end a truncated name in a space. Fixed in `2d244b6c` (2 tests, both fail without it).
- `TaskUpdateApps` committed a scan result with no check that the singleton had moved while the scan read Room, so a pin, hide or lock made during the scan reverted until the next rescan. Owner chose to fix it: the scan now re-reads Room over its scanned shells (a full scan when it has none) up to 3 times if `snapshotVersion` moved (2 new tests, both fail without it). Partial by design: `AppPersistent.setOrganization` updates the singleton first and writes Room asynchronously, so a re-read that lands before that write still sees the old row. The scan takes about 2 s on KJ7 and the write takes milliseconds, so the window is small, not closed.
- `TaskSortApps` logged and dropped a sort that lost 3 commits to a badge burst. It now waits 1 s and runs one more batch (2 new tests; the old bounded-retries test now expects 6 calls). Still bounded, so a burst longer than both batches still drops the sort.
- KJ7 check of the two pipeline fixes (dev debug): 4 cold starts `TotalTime` 1,237-1,369 ms, inside the earlier 1.25-1.7 s debug range, 0 FATAL. The pin-during-scan race itself was not exercised on the device: a Coloring UI test from another session started on KJ7 mid-check, so the pin tap was not sent. Covered by the host tests only.
- Left alone: unfreeze lens calls `switchLens` before the fire-and-forget `clearOrderForLens` write finishes, and the generation counters are incremented outside `jobLock`. Neither reproduced and the second window is nanoseconds.
- Not changed: the accessibility snackbar being dismissed by a second `onResume` (depends on Material's consecutive-dismiss behaviour, unverified).

## Round 6 (leftovers from round 5, plus feature, util, search)
- KJ7 check of the round 5 scan fix: pinning 1.1.1.1 to the first zone while `com.android.egg` was being disabled (a package change forces a rescan) kept `PINNED_ZONE=START` in Room, 0 FATAL; unpinned and the package re-enabled afterwards. The log gives no timestamps for the scan, so overlap of the tap with the scan is not proven; a pass here is weak evidence.
- `TaskUpdateApps.launchGuarded` and `TaskSortApps.execute` took their generation number before the lock, so two threads could launch in the opposite order and the older job cancelled the newer one, leaving no commit. Number is now taken inside `jobLock`. Two stress tests (2 threads, 100 rounds each); both fail without the change (round 36 and round 68 in the runs).
- Unfreezing a lens called `switchLens` right after a fire-and-forget `clearOrderForLens`, so the reload could read the old order. `AppPersistent.clearOrderForLens(lensId, onDone)` now runs the reload after the write (`ClearOrderForLensTest`; the old signature did not exist, so it is red by compilation only).
- Read-only audit, 6 candidates, none fixed: the default-lens delete (`deleteLensSettings` wiping its lock) is unreachable because both menus disable Delete for `default`; VIP code lookup in Turkish locale is wrong because Kotlin `uppercase()` uses `Locale.ROOT`; blank lens names cannot come from import (line 448 of `LayoutBackup` rejects them); the fake launcher enable/disable without `finally` cannot throw while this app's own `ActHome` answers HOME. The confetti animator after `onPause` and `SearchHistoryStore` reads that write are real but minor and left as is.
- Full host suite 2231 tests, 0 failures; `lintDevDebug` 0 errors.

## Round 7 (leftovers from round 6, plus ActSettings, FrmLens, FrmApps, shortcuts, LensView, LensPagerAdapter, BitmapCache, UtilSettings)
- `ActVipManagement`: the confetti end listener called `startAnimators` even when the screen was paused, so the crown animators ran in the background until the next resume. Now it checks the lifecycle is RESUMED (`ActVipManagementConfettiTest`, the paused case fails without it).
- `LensPagerAdapter.getItemId` used `id.hashCode()`, so two distinct lens ids with equal hashes (an edited backup, for example `Aa` and `BB`) got one stable id. Now a counter per id (`LensPagerAdapterStableIdTest`, 1 of 2 fails without it). Whether RecyclerView actually crashes on the duplicate was not traced, so this is defensive.
- `SearchHistoryStore` writing on read: left as is, the TTL cleanup on read is tested on purpose and the write is needed to pin the clock of legacy entries.
- Read-only audit, 6 candidates, 5 not defects (`ActHome` `removeExtra` runs after the safe read, `LensShortcuts` blank label blocked at create and import, `FrmLens` interface cleared in `ActSettings.onDestroy`, `BitmapCache` check-then-put harmless, `LensView` horizontal swipe cancel handled). No app widgets found.
- KJ7 check of the round 6 unfreeze fix (dev debug): freezing state had 73 rows with an order, after Unfreeze the `default` lens had 0 rows with an order (`ORDER_NUMBER=-1`), 0 FATAL. Not a proof of the reload ordering: the same end state is reached with the old code, only the order of the reload differs, which the host test covers.
- Full host suite 2235 tests, 0 failures; `lintDevDebug` 0 errors.

## Round 8 (open items from rounds 5 and 4)
- Scan vs pending Room write (round 5 partial fix): `AppPersistent.persist` now tracks its jobs and `awaitPendingWrites()` joins them; `TaskUpdateApps` calls it before the first Room read and before every re-read, so a pin, hide or lock written just before the read is seen. `AwaitPendingWritesTest` fails without the join (20 rounds, row missing). The call in `TaskUpdateApps` itself has no host test (the loader there is a lambda); the join is covered at `AppPersistent`.
- Flashlight: `HomeQuickActionDelegate` kept `flashlightOn = false` on every start, so after a recreate or a switch from the system tile the first tap re-sent the same state. It now mirrors `CameraManager.TorchCallback` (registered in `attach`, unregistered in `onDestroy`). `HomeQuickActionTorchStateTest` (2 of 3 fail without it). KJ7 (dev debug, CAMERA granted by `pm grant`, revoked afterwards): torch on from the row, rotated portrait to landscape and back, the row still showed On, one tap logged "Torch for camera id 0 turned off" in `dumpsys media.camera`, 0 FATAL. Not proven on the device that the activity was recreated (the restored search text suggests it was), and the old code was not run there.
- Accessibility snackbar: `ActHome.checkA11ySuggestion` ran on every resume, and a second Snackbar dismissed the first as CONSECUTIVE, which the callback saved as the user declining. It now skips while its snackbar is shown (`ActHomeA11ySuggestionTest`, 1 of 2 fails without it). Host test only: no screen reader was turned on on the device, and `ActHome.onResume` cannot run under Robolectric, so the test calls `checkA11ySuggestion` twice.
- Still open: lens locks absent from backup (owner decision), orphaned per-lens prefs after import (harmless).
- Full host suite 2242 tests, 0 failures; `lintDevDebug` 0 errors.

## Round 9 (LensManagementActivity, ActAbout, search, BadgeCountReceiver, UtilApp, migrations, LocaleHelper)
- Read-only audit, 4 candidates; 2 fixed, 2 left. Migrations 7 to 14 were compared with `app/schemas` `9.json`, `10.json`, `13.json`, `14.json` and match; `11.json` and `12.json` were not compared.
- `UtilApp.mergeLensPersistence` read the badge only from the current lens row, while `setNotificationCount` inserts a row for the default lens only. A badge sent while another lens was open vanished on the next rescan or lens switch, and a pin in a lens with no row hid it. Fixed in `3ccb02af` with `getGlobalNotificationCounts` (MAX per identifier, same as open count); `NotificationCountAcrossLensesTest` (2 of 3 fail without it). Not seen on the device: it needs a real badge broadcast from another app.
- `LensManagementActivity`: the delete callback skipped all follow-up when the screen was destroyed, so a rotation between the confirm tap and the Room write left the lens prefs, the shortcut and the active lens id behind. Cleanup now always runs, only the drawing is skipped (`LensManagementDeleteCleanupTest`, 1 of 2 fails without it). The window is milliseconds and the dialog tap path itself has no host test: the test calls `onLensDeleted` on a destroyed activity.
- Left alone: `finishLensDeletion` wiping the survivor's settings when `deleteLensIfMoreThanOne` returned false (needs two stale deletes confirmed within milliseconds; the menu blocks the last lens); `ActAbout` card collapse then expand on one `ViewPropertyAnimator` may leave the content hidden, cosmetic and not checked against the platform source.
- KJ7 check of the round 8 accessibility snackbar fix (dev debug, TalkBack switched on through `settings put secure`, switched off afterwards): the snackbar showed on the first open and was still shown after Home and a second open, and `a11y_list_mode_suggestion_dismissed` was not written to the preferences, 0 FATAL. The old code was not run on the device, so this shows the new behaviour, not the difference.

## Acceptance criteria
- [x] Polaroid OOM: red test, catch in `runExportGuarded`.
- [x] Lens workspace DB failure: red test, guarded create/rename/delete/seed, `onDone` not called after a failure.
- [x] Icon pack: failed load memoized, null resources guarded, parsers closed.
- [ ] Not done by decision: asset-stream claim (not reproduced) and the fake launcher chooser (no evidence).
