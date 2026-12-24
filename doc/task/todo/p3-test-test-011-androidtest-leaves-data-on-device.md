# TEST-011: androidTest classes leave data behind on the test device

- Priority: P3. Status: todo. Type: bug (test hygiene). Source: A50s run on 2026-12-24 (`audit_report/lens-launcher_20261224/ANDROIDTEST_A50S.md`).

## Context and evidence

After running 6 related androidTest classes on a device that also holds real app data, a diff of the app's database against a backup showed three rows that no real user action created:

- `LENS_WORKSPACE`: lens `ui033-widget` ("Work").
- `APP_PERSISTENT`: `com.ui033.seed-Main` and `pkg.folder.test-pkg.folder.testActivity`.

Source: `LensSettingsActivityWidgetTest` calls `lensWorkspaceDao().insertOrUpdate(LensWorkspace(TARGET, "Work"))` in 8 tests and seeds app rows at line 81; the class has no `@After` (`grep -c '@After'` = 0). `AppAdapterFolderDialogWidgetTest` seeds `pkg.folder.test` the same way. On a personal device the result is an extra lens named Work and orphan app rows.

The related tests passed (73 in total). `LensManagementActivityWidgetTest` first crashed, then passed all 40 tests after `cmd thermalservice reset`, and left the database identical to the backup, so its cleanup works.

## Acceptance

- [ ] Each class that writes to `AppDatabase` or preferences removes exactly what it wrote in an `@After` (delete the lens and app rows it created).
- [ ] A test that proves it: run the class, then assert the lens table and `APP_PERSISTENT` match the snapshot taken before.
- [ ] Re-run on the A50s with a before/after database diff: zero changed rows.
- [ ] Make a locked thermal override harmless: for example run `cmd thermalservice reset` in the rule's `before()` before overriding, so a killed earlier run does not break the next one.
- [ ] Look at why `ThermalNormalRuleTest` fails on the A50s (`lens motion must be allowed inside the rule`, thermal status 1).

## Prompt Loop Feature

```
Work on TEST-011 in the lens-launcher repo, branch dev only. Device: the one the owner names for the session, via ANDROID_SERIAL and adb -s; back up app data (run-as tar) before any androidTest run and diff after. Related classes only, never the full 1198-test suite. Stop and report at any fullscreen ad; never a real ad.
Loop: reproduce the residue first (database diff), add the @After, rerun, diff again.
```

### End Loop Criteria
1. Audit every code change and self-score out of 10.
2. A test or a before/after diff proves each touched class leaves no rows or preferences behind.
3. Device run with evidence (the diff output) and no real ad.
4. Only when it works and the score is above 9/10: commit and push, and move this file from `todo/` to `done/`.
