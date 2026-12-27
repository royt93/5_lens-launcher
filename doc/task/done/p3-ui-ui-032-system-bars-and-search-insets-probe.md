# UI-032 — Search panel side insets (E1) and system-bar icons on a dark wallpaper (E6)

| Field | Value |
|---|---|
| Type | probe, then fix if proven |
| Status | done 2026-12-27 (E6 measured, E1 closed with a measured limit) |
| Priority | P3 |
| Evidence | E1: code true, no visible effect measured; E6: not reproduced on light/floral wallpaper |
| Epic | Edge-to-edge |
| Estimate | 3 SP |
| Risk | Low |
| Dependencies | none |

## Context and evidence
E1: `searchContent` spans the full width (no side padding); in landscape the first row icon starts ~48 px from the left edge and the camera hole is at y 521-560 while the first row is at y ~632-772: no overlap seen. E6: `HomeTheme` has no `windowLightNavigationBar` (AppTheme has it); on the S24U with night + 3-button nav over a floral Live Wallpaper the bars stayed readable before and after search. A STATIC DARK wallpaper was not tested (owner chose to keep the Live Wallpaper on the S24U).

## Result (Pixel 7, Android 17, night off, 3-button-free gesture nav, 2026-12-27)
Dark background made with `cmd wallpaper set-dim-amount 1.0` (wallpaper pixels fully dimmed, original image untouched), reset to `0.0` afterwards and read back as `0.0`. Contrast computed from the real screenshots (WCAG relative luminance, bar strip vs its own background).

| Frame | Status bar icons | Navigation pill |
|---|---|---|
| ActHome grid on dark | 21.0:1 (white on black) | 17.6:1 |
| Search open | 17.1:1 (dark on light panel) | 5.5:1 |
| Search with query and keyboard | 17.1:1 | 5.5:1 |

Bars flip to dark icons when the light search panel is shown, so no unreadable state was found. No fix needed.

## Acceptance criteria
- [x] E6: 3 frames measured on a dark background, all above 4.5:1. Not a static dark image: the dim method was used because the Pixel's static wallpaper cannot be read back for restore without root.
- [x] E1: no phone with a side cutout or side navigation bar is available; limit recorded, not guessed.
