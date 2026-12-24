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

## The crash: UiAutomation "already registered" (cause not found; the thermal-override reading is withdrawn)

First run: `IllegalStateException: UiAutomationService ... already registered!`, 3 of 3 times, thrown from `ThermalNormalRule.before()` (`ThermalNormalRule.kt:36`, `cmd thermalservice override-status 0`), which the class installs as a rule. I first read it as a `withAnimatorScale` problem and the owner picked "remove uiAutomation from withAnimatorScale"; the stack trace shows that would not have helped, so no code was changed for it. Another class that also calls `instrumentation.uiAutomation` (`AppAdapterFolderDialogWidgetTest`) passed in the same session.

After `adb shell cmd thermalservice reset` the same single method passed, and then the whole class passed (40 tests, the number of `@Test` methods in the file; my earlier "54" counted helper functions). So the earlier crash coincided with a thermal override left locked by the previous instrumentation (the rule's own comment warns that a killed process leaves the lock behind, and external runners must reset it). Only the order "override locked, then rule starts" is evidenced; why UiAutomation reported "already registered" in that state is not explained.

`ThermalNormalRuleTest` fails on this device both before and after the reset (`lens motion must be allowed inside the rule`); the device reports thermal status 1 at about 44 C, so this looks like a device-state assertion rather than a repository defect, but it was not investigated further.

Addendum, later the same day: the same `UiAutomationService ... already registered!` crash came back with no thermal override locked (`dumpsys thermalservice` showed `IsStatusOverride: false`). It hit `ThermalNormalRuleTest` and `AppAdapterFolderDialogWidgetTest#folderDialog_underReducedMotion_stillAppliesInstantly`, both reproducibly in 6 of 6 runs over about 10 minutes, after earlier runs of the same classes had passed. Waiting 60 s, `force-stop` of both packages, `uiautomator dump` and `cmd thermalservice reset` did not clear it. So the thermal override is not the cause; the earlier "reset fixed it" was a coincidence in time. The cause is unknown and the A50s needs a reboot (not done, owner decision) to see whether it clears. Classes that never call `instrumentation.uiAutomation` (`LensSettingsActivityWidgetTest`, 9 of 9 in 3 runs) are unaffected.

`ThermalNormalRuleTest` assert at line 42 (`lens motion must be allowed inside the rule`): inside the rule the thermal status was 0 (line 41 passed), so another input of `shouldReduceLensMotion` was true. The device has `animator_duration_scale`, `window_animation_scale` and `transition_animation_scale` all at `0.0`, and `~/lens-launcher-device-backups/a50s-20261114-183017/state.txt` shows the same values on 2026-11-14, so it is a standing device setting, not a test leftover. That is why the test fails here; it is a device precondition (animations off), not a defect in the rule.

Practical rule for this device: reset the thermal override after a killed run; do not rely on it to cure the UiAutomation crash.

## Test residue (found by diffing app data against the backup)

(Fixed afterwards, see TEST-011.) `LensSettingsActivityWidgetTest` leaves a lens `ui033-widget` ("Work") and two `APP_PERSISTENT` rows (`com.ui033.seed-Main`, `pkg.folder.test-pkg.folder.testActivity`) in the app database; the class has no teardown that removes them. On a device used for real, that is visible as an extra lens. With the owner's approval these three rows were deleted from the device database (pulled, edited with SQLite, integrity check ok, pushed back); afterwards `LENS_WORKSPACE` and `APP_PERSISTENT` match the backup row for row.

`com.royt93.coloring.uitest` and `.uitest.test` appeared on the device after the backup; they are not part of this repository and were left alone.

## TECNO KJ7 run of the TEST-011 and API 30 loading fixes, 2026-12-24 (API 34)

Debug build 2026.12.24 plus test APK, `am instrument` per class (no Gradle `connected*`). Logs: `evidence/androidtest/tecno_*.log`.

- `DeviceStateGuardRoomRowsTest`: OK (1).
- `DeviceStateGuardTest`: OK (9), including the per-app locale test through `AppLocaleProbe`.
- After both classes the app database holds only lens `default`, 73 app rows, none added by a test.

Limits: API 34 loads `LocaleManager`, so this does not prove the API 30 loading fix; that stays checked by bytecode only. The TECNO release build (2026.12.22) had to be uninstalled because the debug build has a different signature; the same signed APK was reinstalled afterwards (sha256 checked, copy in `~/lens-launcher-device-backups/tecno-20261224-pre-androidtest/`). Its app data (not debuggable, not backed up by `run-as`) was lost with the owner's approval.
