# CORE-010: ActHome reads the lens list once, before the default lens may be seeded

- Priority: P3. Status: done. Type: bug (race). Source: audit `audit_report/lens-launcher_20261224/ISSUES_AND_FIX_PLAN.md` LOW-06.

## Context and evidence

`RApplication.java:163` seeds the default lens on `Dispatchers.IO` (`LayoutBackupIo.bootstrapWorkspace`). `ActHome.onCreate` calls `refreshLensList()` once, which reads through `LensWorkspace.loadAll`. An empty list binds no page and nothing reloads it. `ActHomeSoftKeyboardFocusHookTest` hit exactly this order (cause of the coverage swing, TEST-010).

No real user path was found: a Play install opens `ActSettings` first, a restored backup carries the lens rows, and a later start finds the row in Room. NOT VERIFIED on a device.

## Acceptance

- [x] Failing test first: `LensWorkspaceLoadAllTest` "an empty table is seeded with the default lens before the list is returned" was red before the change.
- [x] Fix: `LensWorkspace.loadAllNow()` seeds the default lens with `insertIfAbsent` when the table is empty, then reads again. `loadAll` uses it. Existing lists are returned unchanged (second test).
- [x] Host: 2020 tests, 0 failures, `lintDevDebug` clean.
- [x] Device smoke on a fresh install, TECNO 2026-12-24 (owner approved the wipe): started `ActHome` first right after install; lens page bound with all icons, no crash, no ad (`audit_report/lens-launcher_20261224/evidence/androidtest/tecno_acthome_fresh_install.png`). One run only: it shows the path works, the host test is what proves the race closed. Original step: launch `ActHome` first via `adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME` right after install and confirm a lens page shows.

## Prompt Loop Feature

```
Work on CORE-010 in the lens-launcher repo, branch dev only. Device: the one the owner names, via ANDROID_SERIAL and adb -s; ask before uninstalling. Stop and report at any fullscreen ad; never a real ad.
Loop: run the fresh-install smoke above, record a screenshot, compare with the host result.
```

### End Loop Criteria
1. Audit every code change and self-score out of 10.
2. Unit test covers the empty and the non-empty list (done).
3. Device smoke with evidence and no real ad.
4. Only when it works and the score is above 9/10: commit and push, and move this file from `todo/` to `done/`.
