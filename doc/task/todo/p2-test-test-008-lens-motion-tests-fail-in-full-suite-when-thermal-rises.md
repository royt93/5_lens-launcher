# TEST-008 — 26–32 lens motion tests fail in the full connected suite when the device warms up

| Field | Value |
|---|---|
| Type | investigate — test environment dependency, cause not proven |
| Status | inprogress — fix committed on dev (`d6d7c65d`, 2026-12-07), awaiting owner review; later S24U full suite 1196/1196 on 2026-12-22 |
| Priority | P2 |
| Evidence | `doc/task/evidence/test-008-thermal-full-suite-2026-12-07.txt` |
| Risk | Full connected suite is not green on a warm device; product impact only if real users hit thermal 2 (lens effects switch off by design) |
| Dependencies | none |

## Observation

- Full suite on Pixel `2B051FDH3006MU`, commit `411ab45d`: run A 32 fail, run C 26 fail (all in A), 32/32 pass when rerun alone at thermal 0.
- Runs at thermal 0–1 on 2026-12-06 showed none of these failures. Both 2026-12-07 runs reached thermal 2.

## Cause (measured 2026-12-07)

Thermal override A/B, 3 interleaved pairs on the 26 tests: level 0 = 0 fail, level 2 = 26 fail, every time. Tests read the live device thermal state; the product is behaving as designed (`shouldReduceLensMotion` is true at thermal >= 2). Not a product bug.

Six more failures of run A (5 `ActHomeTiltWidgetTest`, 1 `BaseActivityRefreshRateWidgetTest`) were not in the A/B set; likely the same cause, unmeasured.

## Why thermal was the lead


- `LensPhysicsPolicy.shouldReduceLensMotion` is true at thermal >= 2, which turns off inertia, hover magnify, cluster haptics and the warp. The failing assertions say exactly that (lag 0.0, pulses 0, nothing magnified).
- Run C failures repeat run A except the Tilt/RefreshRate six (see above).

## Next step if the owner wants it

1. Done: controlled A/B (above).
2. Done: `testing/ThermalNormalRule` on 17 classes + `ThermalNormalRuleTest`; full suite green.
3. No product change.

## Done when

- [x] Cause measured (thermal override A/B, 2026-12-07).
- [x] Full suite green with the rule at natural thermal 0–2 (1170 OK, 0 fail, 2026-12-07).
- [ ] Owner review; then move this file to `done/`.
- Residual: 6 failures of run A (Tilt/RefreshRate) were never A/B-measured; they pass with the rule, cause assumed thermal.
