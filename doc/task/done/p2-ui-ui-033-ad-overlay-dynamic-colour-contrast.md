# UI-033 — Open-app ad overlay text is 3.80:1 on the S24U dynamic colour

| Field | Value |
|---|---|
| Type | decision, then fix |
| Status | done 2026-11-29 on host + Pixel; NOT verified on the S24U where the failure was seen |
| Priority | P2 |
| Evidence | confirmed (device test message: `light text 3.800479517707855:1 over #ff387aff`, same on S24U in the 2026-11-24 and 2026-11-28 runs) |
| Epic | Ads UI (display only) |
| Estimate | 2 SP |
| Risk | Low |
| Dependencies | UI-027 |

## Context and evidence
`flAdOpenApp` (act_settings.xml) paints spinner and disclosure text with `?attr/colorOnPrimary` over `?attr/colorPrimary`. The S24U resolves a dynamic `colorPrimary` of #387aff; white on it is 3.80:1 (< 4.5:1 WCAG for text). The overlay exists only while an ad-consent/open-app ad loads. `AdOverlayContrastWidgetTest#inLight...` is red on this phone and green on the Pixel/KJ7/A50s.

## Acceptance criteria
- [ ] Owner decision: pick the on-colour from the real contrast (black or white, whichever is >= 4.5:1) or keep and mark the test as device-dependent.
- [ ] If fixed: the same test green on the S24U, still green on the other phones; no ads/monetization behaviour touched (declined scope).

## Result (2026-11-29)
- Owner chose "pick the text colour from the real contrast". New `util/ReadableOnColor.over(background, preferred)`: keeps the theme's `colorOnPrimary` when it already reaches 4.5:1, otherwise the better of white and black. `ActSettings.applyReadableAdOverlayColors()` applies it to the overlay's text and spinner right after `flAdOpenApp` is found; layout is unchanged.
- Host tests `ReadableOnColorTest` (5): the S24U pair (#387AFF with a tinted-white on-colour is 3.80:1, below 4.5) is repaired to black; a colour that already reads well is kept; light/dark primaries; a sweep of 216 backgrounds never loses to the best of white/black unless 4.5:1 is reached; translucent backgrounds treated as opaque. Host total 1888 tests, 0 failures, lint 16 baseline.
- Pixel (owner lock): `AdOverlayContrastWidgetTest` 3/3 OK twice, restore DATA-IDENTICAL 151 files, APK 134ba042. **That test was already green on the Pixel before this change** (its primary reads well), so the Pixel run only shows no regression, not that the fix works.
- NOT done: the test that was red on the S24U (`inLightTheTextAndTheSpinnerAreReadableOverThePrimaryColour`) was not run on the S24U (not on adb). The host test uses `#FFFBFF`, which reproduces 3.798 against the device's 3.8005; the device's exact on-colour tint is not recorded, so the match is close, not exact. Next time the S24U is on adb: run that class there first (expect green now) - tracked in OPS-001.
- Overlay timing/behaviour untouched; no ads or consent logic changed (declined scope).
