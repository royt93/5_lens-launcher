# TEST-004 — Four device tests that fail once and pass alone

| Field | Value |
|---|---|
| Type | test stability |
| Status | todo |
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
- [ ] Reproduce and bisect on KJ7 or S24U when the owner permits those devices again; identify the leaked state. Pixel run does not rule out a vendor/device-only flake.
- [ ] Only fix if a cause is reproduced; do not add sleeps or retries to mask it.
