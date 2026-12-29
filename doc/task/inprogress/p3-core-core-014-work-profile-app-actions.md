# CORE-014 — Work-profile rows act on the personal app

| Field | Value |
|---|---|
| Type | bug, plan before code (R16) |
| Status | todo, waiting for the owner's choice below |
| Priority | P3 |
| Evidence | E1: code reading in round 15 of `doc/task/done/p3-core-core-013-audit-findings-2026-12-28.md`; no work profile available to reproduce on a device |
| Epic | Robustness |
| Estimate | 3 SP |
| Risk | Medium (changes what Uninstall and App info do for work apps) |
| Dependencies | none |

## Context and evidence

FEAT-012 lists apps of the work profile in the same lens, each `App` carries `userId` and `isWorkProfile`. Three actions ignore it:

- `util/UtilApp.kt` `appInfoIntent(packageName)` and `uninstallIntent(packageName)` build `package:<name>` with no user, so the system acts on the personal copy. Callers: `adt/AppAdapter.java:1049,1061`, `search/SearchResultAdapter.kt:274,278`, `views/LensView.kt:1253,1257`, `ui/FrmApps.kt:313` (bulk uninstall, which also removes duplicates by package name).
- `search/AppShortcutsProvider.kt` `shortcutsFor` and `startShortcut` use `Process.myUserHandle()`; `search/SearchResultAdapter.kt:190-205` caches the chips by package name only.

Failure: the same package in both profiles, tap Uninstall on the work row, the system asks about the personal app; tap a shortcut chip on the work row, the personal app's shortcut starts.

## Options (owner picks)

1. Hide for work rows: no Uninstall or App info entry when `app.isWorkProfile`, chips only for the primary user. Smallest diff (menu builders, one guard in the shortcut provider), no new API; the work app can still be managed from the work profile itself. Loses two actions for work apps.
2. Route through `LauncherApps`: `startAppDetailsActivity(component, userHandle, ...)` for App info, user-aware shortcut query, cache key `userId:package`. Keeps the actions for work apps. Needs `LauncherAppsDirectory.handleOf(userId)` at five call sites, and the uninstall of a work app has no public one-call API (it needs the managed profile's own settings), so Uninstall would still be hidden or opened through App info.
3. Leave as is and document: no change, the risk stays for users with a work profile.

## Acceptance criteria

- [ ] A work-profile row never starts an action on the personal copy (test per call site, red first).
- [ ] The shortcut cache never serves one user's chips for the other user (test).
- [ ] `FrmApps` bulk uninstall treats `(package, userId)` as the identity.
- [ ] Host tests plus a device check on a phone that has a work profile; without one the item stays `inprogress`.

## Prompt Loop Feature

Implement CORE-014 with the option the owner picked. Before each code change write the failing test and watch it fail. After the last change, audit the diff and score it out of 10; add unit, widget and integration coverage for every call site; run `./gradlew testDevDebugUnitTest lintDevDebug assembleDevDebug`; smoke on the locked device with evidence (no real ad). Only when the feature works and the score is above 9/10, commit and push `dev` and move this file from `todo/` to `done/`.
