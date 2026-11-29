# UI-031 — Language sheet in phone landscape (E4): prove or close

| Field | Value |
|---|---|
| Type | probe, then fix if proven |
| Status | closed 2026-11-29, NOT a defect on the Pixel; S24U landscape not re-run |
| Priority | P2 |
| Evidence | probed: reachable by dragging up (Pixel) |
| Epic | First launch |
| Estimate | 2 SP |
| Risk | Medium (first-run screen) |
| Dependencies | none |

## Context and evidence
S24U landscape (2340x1080, 360 dp tall): `design_bottom_sheet` = [210,843][2130,1080], 237 px; the uiautomator dump listed the sheet and its title only (search field and list absent from the dump). NOT shown: whether the user can drag the sheet up or whether the sheet starts collapsed with the list unreachable. Portrait and portrait+IME are fine (list 1080x1080 / 1080x736).

## Acceptance criteria
- [ ] Probe on the S24U (`--user 0`): in landscape, real swipe up on the handle; read the sheet bounds and `rvLanguages` bounds before and after; a positive control (portrait) in the same script.
- [ ] If the list stays unreachable: fix (expanded state / `skipCollapsed` / peek height) test-first with a device test red before, green after; if reachable: record it and close.

## Result (2026-11-29, Pixel 7 Pro, productionRelease 2509b918, owner lock)
- Control, portrait (1440x3120): sheet [0,1224][1440,3120], search field [224,1566][1328,1734], list [0,1776][1440,3036].
- Landscape (rotation 1, 3120x1440): the sheet opens collapsed at [440,1132][2680,1440] (308 px); the dump holds the title only, no search field and no list rows (rows_in_dump = 0). This is the same shape the S24U dump showed (237 px, title only).
- A first drag-up that started at y=1830 (BELOW the 1440 px screen bottom) changed nothing: my coordinates were wrong, not the app. Repeated with a swipe from y=1250 (inside the sheet) to y=150: the sheet became [440,0][2680,1440], search field [664,440][2568,608], list [440,650][2680,1356] with 3 rows in the dump (Tiếng Việt, Thai, Chinese) and the screenshot shows the full sheet with a visible list and the check mark on the current language.
- So in phone landscape the first-launch language sheet starts collapsed but one upward drag makes the whole list usable. It is the standard BottomSheet peek behaviour, not a trapped screen. Closed as not a defect.
- Limits: one phone; a user must know to drag the sheet (a handle is drawn at its top); the S24U landscape drag was not repeated (not on adb), but its dump matched the Pixel's collapsed state, so the same result is expected, not measured. A skip-collapsed/expanded start would be a UX choice, not a fix, and was not proposed.
- Rotation was put back (accel 1, rot 0); Pixel restored and verified directly: main APK 134ba042, test APK a48a5efd, data-hash diff 0 lines over 151 files, 1440x3120, launcher in focus.
