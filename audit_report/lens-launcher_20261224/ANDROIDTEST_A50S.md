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
| `ui.LensManagementActivityWidgetTest` | first run: process crashed (see below); rerun after resetting the thermal override: OK (40) |

73 tests passed (33 + 40), 0 failed. No fullscreen ad appeared during the runs (checked after each class).

## The crash: a leftover thermal override, not UiAutomation

First run: `IllegalStateException: UiAutomationService ... already registered!`, 3 of 3 times, thrown from `ThermalNormalRule.before()` (`ThermalNormalRule.kt:36`, `cmd thermalservice override-status 0`), which the class installs as a rule. I first read it as a `withAnimatorScale` problem and the owner picked "remove uiAutomation from withAnimatorScale"; the stack trace shows that would not have helped, so no code was changed for it. Another class that also calls `instrumentation.uiAutomation` (`AppAdapterFolderDialogWidgetTest`) passed in the same session.

After `adb shell cmd thermalservice reset` the same single method passed, and then the whole class passed (40 tests, the number of `@Test` methods in the file; my earlier "54" counted helper functions). So the earlier crash coincided with a thermal override left locked by the previous instrumentation (the rule's own comment warns that a killed process leaves the lock behind, and external runners must reset it). Only the order "override locked, then rule starts" is evidenced; why UiAutomation reported "already registered" in that state is not explained.

`ThermalNormalRuleTest` fails on this device both before and after the reset (`lens motion must be allowed inside the rule`); the device reports thermal status 1 at about 44 C, so this looks like a device-state assertion rather than a repository defect, but it was not investigated further.

Practical rule for this device: run `adb shell cmd thermalservice reset` before and after every instrumented run.

## Test residue (found by diffing app data against the backup)

`LensSettingsActivityWidgetTest` leaves a lens `ui033-widget` ("Work") and two `APP_PERSISTENT` rows (`com.ui033.seed-Main`, `pkg.folder.test-pkg.folder.testActivity`) in the app database; the class has no teardown that removes them. On a device used for real, that is visible as an extra lens. With the owner's approval these three rows were deleted from the device database (pulled, edited with SQLite, integrity check ok, pushed back); afterwards `LENS_WORKSPACE` and `APP_PERSISTENT` match the backup row for row.

`com.royt93.coloring.uitest` and `.uitest.test` appeared on the device after the backup; they are not part of this repository and were left alone.
