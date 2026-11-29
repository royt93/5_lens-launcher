# UI-031 — Language sheet in phone landscape (E4): prove or close

| Field | Value |
|---|---|
| Type | probe, then fix if proven |
| Status | todo |
| Priority | P2 |
| Evidence | suspicious, NOT proven |
| Epic | First launch |
| Estimate | 2 SP |
| Risk | Medium (first-run screen) |
| Dependencies | none |

## Context and evidence
S24U landscape (2340x1080, 360 dp tall): `design_bottom_sheet` = [210,843][2130,1080], 237 px; the uiautomator dump listed the sheet and its title only (search field and list absent from the dump). NOT shown: whether the user can drag the sheet up or whether the sheet starts collapsed with the list unreachable. Portrait and portrait+IME are fine (list 1080x1080 / 1080x736).

## Acceptance criteria
- [ ] Probe on the S24U (`--user 0`): in landscape, real swipe up on the handle; read the sheet bounds and `rvLanguages` bounds before and after; a positive control (portrait) in the same script.
- [ ] If the list stays unreachable: fix (expanded state / `skipCollapsed` / peek height) test-first with a device test red before, green after; if reachable: record it and close.
