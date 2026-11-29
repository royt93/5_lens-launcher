# I18N-001 — Import confirmation still says absent apps stay hidden

| Field | Value |
|---|---|
| Type | fix |
| Status | todo |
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
