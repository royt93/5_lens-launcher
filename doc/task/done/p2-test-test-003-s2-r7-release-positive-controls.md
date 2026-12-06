# TEST-003 — S2 import and R7 permission prompt on a release build, with positive controls

| Field | Value |
|---|---|
| Type | verification |
| Status | S2 and R7 deny/persist/reset measured on Pixel release; later debug upgrade and local bmgr file-level exclusion measured. Correction 2026-12-06: post-restore UI NOT verified; Play-signed upgrade and cloud/device-transfer checks missing. |
| Priority | P2 |
| Evidence | S2 release: 101 apps before/after and imported favorite applied; R7 release deny/restart/reset observed. Later restore file reads valid, post-restore row screenshot invalid; see corrected R7 restore story. |
| Epic | Release confidence |
| Estimate | 3 SP |
| Risk | Medium |
| Dependencies | I18N-001 |

## Context and evidence
2026-11-28 S24U: imported a 1-entry v2 file, home search then read "274 apps". I never read the count before the import and saw no completion toast, so the number does not show the import ran. R7 (permission-asked marker) was never reached on a release APK. Favorites filtering after an import is untested.

## Acceptance criteria
- [ ] Before the import: record the app count and favorites; make the file differ (a favorite and a folder that the phone does not have yet); after: read the toast/log line of the import result AND the favorite/folder in the Apps tab (positive control).
- [ ] A backup that lists 1 app plus an UNINSTALLED package: the uninstalled one stays out of sight, the 274 stay visible.
- [ ] R7: deny the Wi-Fi/flashlight permission once on a fresh install, restart, read that it asks again only per the marker rule; no crash.

## Result (2026-11-29, Pixel 7 Pro, productionRelease apk 2509b9187460c9e4 built from 93e6a26f)
Control file: a v2 backup with 1 lens and 2 entries, `com.google.android.calculator` (installed) favorite and `com.example.uninstalled.ghost` (not installed) favorite. Same app, same phone, numbers read BEFORE and AFTER:
- Before the import: All chip "101 ứng dụng", Calculator first in the list; Favorites chip with the query "may tinh": "Không tìm thấy ứng dụng" (no favorites).
- Confirmation dialog (read): "1 thấu kính và 2 mục bố cục ứng dụng. Ứng dụng đang cài nhưng không có trong bản sao lưu này vẫn được hiển thị; ứng dụng đã gỡ cài đặt sẽ tiếp tục bị ẩn." This is the new I18N-001 text on a real screen.
- OK pressed: toast "Đã nhập bố cục" (positive control that the import ran), focus stayed in the app, 0 crash lines, 0 FATAL.
- After the import: Favorites chip lists exactly 1 app, Máy tính (the imported favorite); All chip still "101 ứng dụng". So the 100 installed apps absent from the backup stayed visible (the old rule would have left 1) and the favorite from the file was applied.
- The uninstalled ghost does not appear anywhere (1 favorite, not 2); its parked-row side was not read from the database.
- Restore verified directly afterwards: main APK 134ba042, test APK a48a5efd, data-hash diff 0 lines over 151 files, display 1440x3120 accel 1 rot 0, launcher focus.
NOT done: (1) R7 (permission-asked marker after deny and restart) was not exercised; (2) folders and pinned zones were not part of the control file; (3) the Favorites filter after import is now tested on the Pixel only; (4) the S24U run of the same file is not done (phone not on adb).
Lesson kept from the first attempt: my first two "before" reads were taken with the first-launch language sheet still open over the screen and returned nothing; a count is evidence only when the screen showing it is the one expected.

## R7 addendum (2026-11-29, Pixel, productionRelease 2509b918, clean install, location NOT granted at start)
Read in order, each with its screen:
1. Query "wifi name": row "wifi name - Chạm để cho phép" shown (permission missing, not asked yet).
2. Tap: the real system dialog "Cho phép Fisheye Launcher truy cập vào thông tin vị trí" (focus `permissioncontroller...GrantPermissionsActivity`). Pressed "Không cho phép".
3. Back in the app, same query: the permission row is GONE ("Không tìm thấy ứng dụng" only). That is the visible effect of a recorded denial (the row hides only when not granted and asked). I did NOT read the permission state or the flag itself: the release build is not debuggable.
4. Force-stop (pid gone), relaunch, same query: row still gone, so the denial survives a process restart.
5. Settings, "Hỏi lại các quyền hành động nhanh": my first tap's toast was missed (screenshot 2.5 s later, toast already gone). A second tap showed "Không có yêu cầu quyền nào để đặt lại" (nothing to reset). After that the row was back, also after a second force-stop and relaunch. The "nothing to reset" on the second tap is consistent with the first tap having cleared the flags; the first toast was NOT seen, so that is an inference.
6. 0 crash lines, 0 FATAL. Pixel restored and verified directly: APKs 134ba042 / a48a5efd, data-hash diff 0 over 151 files, 1440x3120, launcher focus.
NOT measured: (a) a flag restored from a backup (flag set, no marker) being ignored: needs a real backup restore, covered only by the unit test `a flag restored from a backup without this installs marker does not count as asked`; (b) the upgrade from 2026.10.07 for a user who had denied (asked once more): needs the old APK on a phone; (c) flashlight and contacts rows; (d) the S24U.


## Follow-up: backup / old APK attempt (2026-11-29)
- The saved 2026.10.07 APK is versionCode 20261007, but signing cert `e653e983...` differs from the current release cert `dac2ea69...`; Android cannot upgrade in place. No uninstall or data-loss workaround was attempted.
- A debug-only attempt to write a legacy raw flag without a local marker hung at `run-as` while reading shared_prefs. I stopped it, gated, restored, and verified the Pixel baseline directly (main/test APKs 134ba042/a48a5efd, data hashes identical 151/151, rotation 0, Nexus Launcher). No result was taken from that attempt.
- Both the backup-restored-marker branch and upgrade from a prior signed version remain open. Current Pixel baseline is clean.


## Closing round (2026-11-29, owner picked: host test + real bmgr + accept the risk and close)
- Host test added: `PermissionAskedFlagsTest#wifi row shows for a restored flag and hides only after a real denial on this install`. It uses the Wi-Fi row on the same engine call the screen uses and has a positive control (row hidden once the install-local marker exists). Class 17/17 green. Mutant that makes `isAsked` ignore the marker: 3 tests go red (this one, the flashlight restore test, the three-engine restore test), then the source was restored (`git diff -- app/src/main` empty).
- Real backup attempt on the Pixel (debug build, `com.android.localtransport` selected, read before running; no cloud account touched): `bmgr backupnow` answered `Package com.mckimquyen.lenslauncher with result: Backup is not allowed`. The debug build is `DEBUGGABLE`, and `dumpsys package` lists `ALLOW_BACKUP`, so I do not know why the framework refused; I did not look further or force it. No restore step was run. The legacy flag had been planted by `run-as` (1 occurrence read back), and the Pixel was then restored: APKs 134ba042 / a48a5efd, data-hash diff 0 over 151 files, rotation 0, Nexus Launcher focus, local transport still the selected one.
- So the marker-after-restore branch is verified only by the host test and its mutant, NOT by a real Android backup/restore. The upgrade from a build signed with the old certificate is still not measured. Both are accepted as known limits by the owner's choice.
