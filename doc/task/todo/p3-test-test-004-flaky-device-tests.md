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
2026-11-28: KJ7 `ActHomeFocusLockLifecycleTest#aPendingFirstTapDoesNotSurviveAPause` failed once in the `ui` package, 3/3 green alone. S24U: `ActHomeFullyDrawnWidgetTest` and two `ResetDefaultsWidgetTest` failed in the package run, 3/3 green alone each. Package-run order or leftover state is the suspect; not shown.

## Acceptance criteria
- [ ] Reproduce in the package run twice, then bisect by class order; name the leaked state (prefs, singleton, window focus).
- [ ] Fix the leak or make the test own its state; package run green twice on one phone.
