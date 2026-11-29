# I18N-001 — Import confirmation still says absent apps stay hidden

| Field | Value |
|---|---|
| Type | fix |
| Status | done 2026-11-29 |
| Priority | P2 |
| Evidence | confirmed (source + screenshot on S24U release build) |
| Epic | Workspace backup |
| Estimate | 2 SP |
| Risk | Low |
| Dependencies | S2 (2384551c) |

## Context and evidence
`layout_import_workspace_preview_message` exists in `values/` and 17 `values-*` files and ends with "apps absent from this backup stay hidden on the default lens". Since S2 (owner "hybrid" rule) an installed app absent from a v2 backup stays VISIBLE; only uninstalled apps are parked. Screenshot 2026-11-28 shows the Vietnamese dialog with the old sentence. The user is told the opposite of what happens.

## Acceptance criteria
- [ ] New sentence in all 17 locales (written by me, noted "AI translation" in the audit): installed apps keep their place, apps no longer installed are kept out of sight.
- [ ] A unit test over every locale file fails if the old "hidden" meaning key text is reintroduced or the key is blank (extend the existing locale-key test style, `T9SearchStringsTest`).
- [ ] Test is red on HEAD, green after.

## Result (2026-11-29)
- Test `WorkspaceBackupStringsTest#importPreviewNoLongerContainsTheOldHiddenSentence` carries the exact old sentence of each of the 17 locales. RED on the old strings (`values-ru: the old 'absent apps stay hidden' sentence is back`, 1 of 3 failed), GREEN on the new ones (3 of 3). It proves the old promise is gone; it does not prove the new sentence is true, that is the job of the S2 import tests.
- New sentence in 17 locales: apps installed now but absent from the backup stay visible, apps no longer installed stay out of sight. **AI translation**, no native review (owner rule 2026-11-14).
- Host: `testDevDebugUnitTest lintDevDebug --rerun-tasks` 1879 tests, 0 failures, lint 16 baseline warnings, 0 errors.
- Not done: no phone run (host test only, as the owner chose); the dialog text on a device was last seen on the S24U with the OLD sentence.
