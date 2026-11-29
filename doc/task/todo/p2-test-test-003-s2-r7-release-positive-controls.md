# TEST-003 — S2 import and R7 permission prompt on a release build, with positive controls

| Field | Value |
|---|---|
| Type | verification |
| Status | todo |
| Priority | P2 |
| Evidence | S2: unproven on release (no before-count, no completion signal); R7: not exercised (wrong tap order) |
| Epic | Release confidence |
| Estimate | 3 SP |
| Risk | Medium |
| Dependencies | I18N-001 |

## Context and evidence
2026-11-28 S24U: imported a 1-entry v2 file, home search then read "274 apps". I never read the count before the import and saw no completion toast, so the number does not show the import ran. R7 (permission-asked marker) was never reached on a release APK. Favorites filtering after an import is untested.

## Acceptance criteria
- [ ] Before the import: record the app count and favorites; make the file differ (a favorite and a folder that the phone does not have yet); after: read the toast/log line of the import result AND the favorite/folder in the Apps tab (positive control).
- [ ] A backup that lists 1 app plus an UNINSTALLED package: the uninstalled one stays out of sight, the 274 stay visible.
- [ ] R7: deny the Wi-Fi/flashlight permission once on a fresh install, restart, read that it asks again only per the marker rule; no crash.
