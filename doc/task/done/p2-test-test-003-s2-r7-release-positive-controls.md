# TEST-003 — S2 import and R7 permission prompt on a release build, with positive controls

| Field | Value |
|---|---|
| Type | verification |
| Status | S2 done 2026-11-29 on the Pixel release build; R7 NOT done |
| Priority | P2 |
| Evidence | S2: unproven on release (no before-count, no completion signal); R7: not exercised (wrong tap order) |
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
