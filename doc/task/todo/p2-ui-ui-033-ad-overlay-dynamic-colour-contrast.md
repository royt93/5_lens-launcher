# UI-033 — Open-app ad overlay text is 3.80:1 on the S24U dynamic colour

| Field | Value |
|---|---|
| Type | decision, then fix |
| Status | todo |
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
