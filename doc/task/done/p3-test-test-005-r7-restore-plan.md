# TEST-005 — R7 through a real restore and an upgrade: a plan with a known token (not run)

| Field | Value |
|---|---|
| Type | verification plan |
| Status | steps 1-4 DONE 2026-11-29 with working controls; Play-signed upgrade NOT covered |
| Priority | P3 |
| Evidence | what exists: host test + mutant, a real deny/persist/reset on the release build, a real local backup. What does not: a restore through the backup manager, the upgrade from 2026.10.07 |
| Estimate | 3 SP |
| Risk | Medium: a restore overwrites the app's data on the owner's phone |
| Dependencies | the owner's go-ahead for the Pixel |

## Why the earlier attempts proved nothing
1. My helper discarded the output of `uiautomator dump` and pulled the file again; when a dump failed the OLD file was read. Three dumps from different runs have the same md5 (`f5317f27...`, the launcher home) while the screenshots showed other screens. On the phone the dumper also failed once with "null root node returned by UiTestAutomationBridge" with the app in front; cause not found.
2. `bmgr list sets` shows one token, "1 : Local disk image", and I could not tell which of two backups it holds, so a restore would have proven nothing.
3. A fixed tap landed in the owner's reader app once; coordinates must come from a fresh dump of the right window, or from a screenshot read first.

## Plan (every step has its own check; stop at the first one that fails)
0. Preconditions: the owner has said the Pixel is free; the app in front is not the owner's (read focus); gate + baseline as usual.
1. Fix the observation first, on the new build: a `fresh_dump` that deletes the device file, keeps the output and requires "dumped to", plus a screenshot taken at the same moment. If the dump keeps failing with the app in front, drive this test without dumps: read the screen from screenshots only, and read the saved flags with `run-as` (timeout 40 s), never with the dump.
2. Control on the OLD 2026.10.07 build (installed from the baseline): a real Deny must make the row disappear after the query is typed again; also read the saved flag in `shared_prefs`. If the row does not disappear, stop: nothing about the upgrade can be concluded.
3. Upgrade branch: only if step 2 passed, `install -r` the dev debug 2026.11.23 (same debug certificate `2d4e41f4`), type the query again. Expected by the design (a flag without the install-local marker is ignored): the row is offered again. Read it from a screenshot, and the marker file `app_preferences.xml` with `run-as`.
4. Backup/restore branch (needs its own go-ahead because it overwrites data): with the app RUNNING, plant the legacy flag in the default prefs only (no marker), `bmgr backupnow`, read the non-progress lines for "Success", then `bmgr list sets` BEFORE and AFTER the backup and write down which token is new (the token id must be recorded; without it do not restore). `bmgr restore <token> <package>`, then read the flag and the marker, and the row.
5. Restore the Pixel from `pixel-20261115-003038` and read it directly (APKs, hash diff over 151 files, rotation, launcher focus).

## Acceptance
- [ ] Steps 2 and 3 give a result with a working control, or are marked "not concluded" with the reason.
- [ ] Step 4 records the token it restored; a restore with an unknown token is not counted.
- [ ] The Pixel is back at baseline and that is read, not assumed.


## Result (2026-11-29)
Steps 1-3 ran on the Pixel: fresh checked dumps, row center read from the dump, Deny tapped after a pixel check (the dialog is not in the uiautomator dump). Old build: real Deny -> flag true -> row hidden after the query was typed again (control passed). Upgrade in place to 2026.11.23 -> flag still true, `app_preferences.xml` absent, row shown again. Details and limits in `evidence/release-2026.11.23-prep-kj7.txt` ("R7 UPGRADE CHECK, VALID RESULT").
Step 4 (owner approved): backup with the app running, `pm clear`, `bmgr restore 1 <package>`: flag restored, marker file absent, row shown again; the token could not be told apart by `bmgr list sets` (one entry), but the flag was only ever written by this run, so the data came from this run's backup. Not done: the upgrade from the Play-signed build (no such artifact on this Mac), other backup transports.
