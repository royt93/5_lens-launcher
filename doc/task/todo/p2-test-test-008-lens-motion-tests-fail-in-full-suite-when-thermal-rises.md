# TEST-008 — 26–32 lens motion tests fail in the full connected suite when the device warms up

| Field | Value |
|---|---|
| Type | investigate — test environment dependency, cause not proven |
| Status | todo — owner decision pending |
| Priority | P2 |
| Evidence | `doc/task/evidence/test-008-thermal-full-suite-2026-12-07.txt` |
| Risk | Full connected suite is not green on a warm device; product impact only if real users hit thermal 2 (lens effects switch off by design) |
| Dependencies | none |

## Observation

- Full suite on Pixel `2B051FDH3006MU`, commit `411ab45d`: run A 32 fail, run C 26 fail (all in A), 32/32 pass when rerun alone at thermal 0.
- Runs at thermal 0–1 on 2026-12-06 showed none of these failures. Both 2026-12-07 runs reached thermal 2.

## Why thermal is the lead (not a conclusion)

- `LensPhysicsPolicy.shouldReduceLensMotion` is true at thermal >= 2, which turns off inertia, hover magnify, cluster haptics and the warp. The failing assertions say exactly that (lag 0.0, pulses 0, nothing magnified).
- Counter-evidence: five `ActHomeTiltWidgetTest` and one `BaseActivityRefreshRateWidgetTest` failures in run A did not repeat in run C at the same level.

## Next step if the owner wants it

1. Controlled A/B on the Pixel with `cmd thermalservice override-status 2` vs `0` on the 26 failing tests alone, then `cmd thermalservice reset`. Changes device state, needs owner approval.
2. If confirmed: make the affected tests force a known thermal/animator state (as `FrmSettingsHapticIntensityWidgetTest` does for animator scale) instead of reading the device, and add one test proving the guard.
3. No product change until confirmed.

## Done when

- [ ] Cause measured (thermal override A/B), or owner records acceptance of this specific risk.
- [ ] Full suite green at thermal 0–2, or documented as thermal-dependent.
