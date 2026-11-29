# UI-032 — Search panel side insets (E1) and system-bar icons on a dark wallpaper (E6)

| Field | Value |
|---|---|
| Type | probe, then fix if proven |
| Status | todo |
| Priority | P3 |
| Evidence | E1: code true, no visible effect measured; E6: not reproduced on light/floral wallpaper |
| Epic | Edge-to-edge |
| Estimate | 3 SP |
| Risk | Low |
| Dependencies | none |

## Context and evidence
E1: `searchContent` spans the full width (no side padding); in landscape the first row icon starts ~48 px from the left edge and the camera hole is at y 521-560 while the first row is at y ~632-772: no overlap seen. E6: `HomeTheme` has no `windowLightNavigationBar` (AppTheme has it); on the S24U with night + 3-button nav over a floral Live Wallpaper the bars stayed readable before and after search. A STATIC DARK wallpaper was not tested (owner chose to keep the Live Wallpaper on the S24U).

## Acceptance criteria
- [ ] E6 needs a dark wallpaper: ask the owner for permission to change it on a phone (or use the TECNO KJ7 with its own restore); read bar icon luminance vs wallpaper luminance in 3 frames.
- [ ] E1: a phone whose cutout or navigation bar is on a side is not available; say so, close with the measured limit instead of guessing.
