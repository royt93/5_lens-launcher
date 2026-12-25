# TEST-004 — Four device tests that fail once and pass alone

| Field | Value |
|---|---|
| Type | test stability |
| Status | todo, kept open by owner: not reproduced in 12 runs (10 TECNO, 2 Pixel `ui`); reopen work only if it fails again |
| Priority | P3 |
| Evidence | confirmed flake pattern, cause NOT found |
| Epic | Test trust |
| Estimate | 3 SP |
| Risk | Low |
| Dependencies | none |

## Context and evidence
2026-11-28: KJ7 `ActHomeFocusLockLifecycleTest#aPendingFirstTapDoesNotSurviveAPause` failed once in the `ui` package, 3/3 green alone. S24U: `ActHomeFullyDrawnIntegrationTest#coldStartPipeline_reportsFullyDrawnOnceAppsLoaded_andIsIdempotentOnSubsequentEvents` (first written here as `ActHomeFullyDrawnWidgetTest`, a different class) and two `ResetDefaultsWidgetTest` tests (the exact two were not recorded; the class has 3 tests) failed in the package run, 3/3 green alone each. Package-run order or leftover state is the suspect; not shown.

## Acceptance criteria
- [x] Run the four classes in the recorded order before `ActHomeFullyDrawnIntegrationTest` 3 times on Pixel: no failure; full Pixel `ui` package twice: 596 OK / 1 skipped each.
- [x] 2026-12-25, KJ7 (TECNO, API 34, debug 2026.12.24): the three suspect classes (`ActHomeFocusLockLifecycleTest`, `ActHomeFullyDrawnIntegrationTest`, `ResetDefaultsWidgetTest`, 6 tests) in the recorded order, one instrumentation per iteration, 10 iterations: 10/10 OK, no fullscreen ad window after any iteration. Logs: `audit_report/lens-launcher_20261224/evidence/test004/`. The earlier failures happened inside a package run of about 600 tests; these 10 runs do not rule that out.
- [x] 2026-12-25, Pixel 7 Pro (owner picked the Pixel), debug 2026.12.24, whole `ui` package in one `am instrument`: 608 tests, 1 failure, 17 min 39 s, no ad window seen. The four TEST-004 suspect classes all passed in that run, so the flake did not reproduce. Logs: `evidence/test004/pixel_ui_package_run1.log`.
- [x] 2026-12-25 third whole-`ui` run on Pixel 7 Pro (owner picked it, debug 2026.12.24, `am instrument -r -w -e package com.mckimquyen.ui`): OK (608 tests), 0 failures, 20 min 1 s, no ad window seen by a 30 s focus watcher. The contrast failure of the earlier runs no longer fails, so three package runs now agree with the 12 earlier ones: the flake did not reproduce on the Pixel. Log: `evidence/test004/pixel_ui_package_run2.log`. Story stays open: the original flake was device-specific (TECNO/S24U).
- The one failure is NOT the TEST-004 flake: `SystemChromeContrastWidgetTest#navigationIconsContrastWithTheActualBottomInsetBackground` fails 4 of 4 times (1 package run, 3 alone) with `ActSettings mode=2 bottom=fff9b6af darkIcons=false ratio=1.70` (and `ActVipManagement`, same). It is deterministic on this Pixel, not a flake. The test reads the theme's icon flag, not the rendered handle; the captured screenshot (`evidence/test004/pixel_ActSettings_mode2_contrast.png`) shows a dark handle on the pink strip, so what the user sees is probably readable, but I did not measure the rendered pixels. Cause NOT verified (candidate: Material You wallpaper colour on this Pixel, night mode). Not changed.
- 2026-12-25 second whole-`ui` run on the Pixel: 608 tests, same 1 failure again (5 of 5 for that test), no ad window. The four suspect classes passed again: the TEST-004 flake did not reproduce in 2 package runs.
- The contrast failure is a real defect, found with 3-button navigation on the Pixel (night mode, `ActSettings`): white navigation icons on a salmon strip (`fff9b6af`), measured 1.70:1, screenshot `evidence/test004/pixel_ActSettings_night_3button_bottom.png`. Gesture navigation hides it because the handle adapts. Cause read from code, not yet fixed: `act_settings.xml` paints the root with `colorPrimary` (light pink in night mode) and that colour shows under the bottom inset, while `UIUtils.applyPrimaryBarContrast` picks the navigation icon colour from `colorSurface` (dark), so it asks for light icons. Fixed on the owner's pick: `UIUtils.applyPrimaryBarContrast` now takes the icon colour from `colorPrimary`. `UIUtilsNavigationBarContrastTest` was made to measure that strip and was red (1.69) before, green after; host 2037/0, lint clean. Pixel: `SystemChromeContrastWidgetTest` OK (2) after the fix, and the 3-button night screenshot now shows dark icons (`evidence/test004/pixel_ActSettings_night_3button_bottom_after_fix.png`). Navigation mode on the Pixel was put back to gestural. Checked both screens (`ActSettings`, `ActVipManagement`) in light and night with 3-button navigation: white icons on the dark-red strip in light mode, dark icons on the pink strip in night mode (`evidence/test004/fixcheck/pixel_3button_both_screens_light_night_after_fix.png`).
- [ ] Reproduce and bisect on KJ7 or S24U when the owner permits those devices again; identify the leaked state. Pixel run does not rule out a vendor/device-only flake.
- [ ] Only fix if a cause is reproduced; do not add sleeps or retries to mask it.
