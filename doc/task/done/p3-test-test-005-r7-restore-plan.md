# R7 restore verification — measured upgrade, file-level restore only

Audit correction 2026-12-06: this story was assigned `TEST-005`, already used by the DeviceStateGuard story. The file path is retained pending an owner-approved ID change.

| Field | Value |
|---|---|
| Type | verification plan |
| Status | Partial, corrected 2026-12-06: upgrade measured; restore file reads measured, post-restore UI NOT verified. Existing done/ location does not mean every criterion passed. |
| Priority | P3 |
| Evidence | Host test + mutant, release deny/persist/reset, debug in-place upgrade, local bmgr backup/restore with direct flag/marker reads. Missing: new-build UI after bmgr restore, Play-signed upgrade, cloud/device-transfer checks. |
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
Step 4 (owner approved): backup with the app running, `pm clear`, `bmgr restore 1 <package>` restored the flag but not the marker file, read directly before baseline cleanup. Correction 2026-12-06: `rb-4` then called `restore rb4` before `rb-5` photographed the permission row, so that screenshot cannot verify the restored new build's UI. The sole token stayed `1`; the returned flag is consistent with this run's backup but is not a unique provenance marker. Still missing: post-restore row verification before cleanup, a Play-signed upgrade, and other backup transports.
