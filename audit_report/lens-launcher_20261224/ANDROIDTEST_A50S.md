# Related androidTest on the Samsung A50s, 2026-12-24

Device `R58MA6WYRPE` (SM-A507FN, Android 11), debug build 2026.12.24 installed in place, test APK installed with `-t` and removed afterwards. App data was backed up first (`~/lens-launcher-device-backups/a50s-20261224-pre-androidtest/`). Logs: `evidence/androidtest/`.

## Results

| Class | Result |
|---|---|
| `views.LensViewIconReloadWidgetTest` | OK (1) |
| `adt.AppAdapterWidgetTest` | OK (11) |
| `adt.AppAdapterNotificationBadgeWidgetTest` | OK (3) |
| `adt.AppAdapterFolderDialogWidgetTest` | OK (7) |
| `adt.LensPagerAdapterLockWidgetTest` | OK (2) |
| `ui.LensSettingsActivityWidgetTest` | OK (9) |
| `ui.LensManagementActivityWidgetTest` | NOT RUN: process crashed in `setUp`, 54 methods unverified |

33 tests passed, 0 failed, none of the 54 methods of the last class ran. No fullscreen ad appeared during the runs (checked after each class).

## The crash

`IllegalStateException: UiAutomationService ... already registered!`, thrown at the first method of `LensManagementActivityWidgetTest`, 3 of 3 times, also with each method alone and after force-stopping both packages. Other classes ran fine in the same session. Cause not established: the test calls `instrumentation.uiAutomation` (in `withAnimatorScale`), and an accessibility service is enabled on the device (`PowerMenuService`, screen-mirroring), which may collide. Not reproduced elsewhere, so treat as a device-specific blocker, not as a product defect.

## Test residue (found by diffing app data against the backup)

`LensSettingsActivityWidgetTest` leaves a lens `ui033-widget` ("Work") and two `APP_PERSISTENT` rows (`com.ui033.seed-Main`, `pkg.folder.test-pkg.folder.testActivity`) in the app database; the class has no teardown that removes them. On a device used for real, that is visible as an extra lens. With the owner's approval these three rows were deleted from the device database (pulled, edited with SQLite, integrity check ok, pushed back); afterwards `LENS_WORKSPACE` and `APP_PERSISTENT` match the backup row for row.

`com.royt93.coloring.uitest` and `.uitest.test` appeared on the device after the backup; they are not part of this repository and were left alone.
