# Owner handover, lens-launcher audit 2026-12-24 to 2026-12-26

State: `dev` and `origin/dev` match at the head of this file's commit. Host gate then: 2127 tests, 0 fail, 0 skip, lint 0 issues, secret scan exit 0. Score in `audit_report/lens-launcher_20261224/AUDIT_SUMMARY.md` is 74/100 and was not raised by the extra tests.

## Only you can do these

- **CRIT-01, old signing key in public history.** The key file and `KS_PW`/`KS_ALIAS` are reachable from `origin/dev`, `origin/master` and 8 `origin/release*` branches of a public repo. Whether the 2023 key is still a Play upload or app-signing key is NOT VERIFIED. The purge script is hardened and was dry-run (0 commits keep any value); it never force-pushes. The decision to rotate and to rewrite history is yours. Steps: `doc/task/SEC-001_OWNER_CHECKLIST.md`.
- **MED-03, the two VIP redeem codes.** They sit in public history and ship inside every build. Measured on the Pixel (debug): changing `VIP_KEY_SECRET` did not drop an active VIP. Read from code (release R8 output): the release build uses the same secret and the SDK path survives R8. MEASURED later the same day on the Pixel with real release builds: after an in-place upgrade to a build with a different secret the active 3-day VIP stayed active (details in `ISSUES_AND_FIX_PLAN.md`). NOT measured: a Play-signed upgrade, a VIP granted by an older SDK, a code check on the new secret. ROTATED later the same day for lens-launcher at your request: new codes and secret are in your local `myKeyStore/.../app.properties` (uncommitted), proven on the Pixel (old code rejected, new accepted); Watermark was rotated too (local, uncommitted) and checked on the Pixel; Compass was measured (changing its integrity secret keeps an active VIP) and then rotated too (both codes and the salt; its integrity secret was left alone), checked on the S24U; plan and limits in `doc/task/VIP_CODE_ROTATION_PLAN_2026-12-26.md`. The 3-day code was visible in a screenshot I read; it was already in public history, but treat it as exposed again.
- **LOW-05, A50s.** A `UiAutomationService already registered` crash hit 6 of 6 runs on that phone; cause unknown. The Pixel and S24U did not reproduce it. Open until someone with the A50s decides it matters.

## Done in this round, for your review

- **MED-04 fixed** (`830a9a5b`): navigation and status bar icon colour is now chosen by contrast, not a luminance cut at 0.5. Measured on the S24U: the contrast test went from 4 of 4 failing to passing; the new status-bar device test is red on the old code (1.99:1) and green now.
- **TEST-004 closed on your decision.** The lifecycle test passed 11 package runs in a row on the S24U after 4 failures in the first 8. This is evidence, not proof; the story says when to reopen it. The FullyDrawn test now skips (`assumeTrue`) when a real app scan lands before the first frame; that is the one place a real failure could be hidden.
- **Host tests**: `LensView` line coverage 979 to 1447 of 1685, with the 56 lines of the unused 3-argument constructor accounting for most of what is left. Every new test was mutation-checked.

## Not proven, so do not rely on it

- Run 18 on the S24U failed 2 unrelated tests (`LanguageSheetSurvivesRecreateTest`, `LauncherShortcutsIntegrationTest`). Cause found 2026-12-27: the phone's crash buffer holds a Coloring project UI-test crash at 18:33, inside run 18, so another Claude session was running its own instrumentation on the same phone (only one UiAutomation connection is allowed). Strong circumstantial, not directly observed; details in the TEST-004 story, Addendum 3. It also suggests re-checking LOW-05 (A50s) for a second session on a shared phone.
- No real TalkBack session was run (A11Y-003 closed on host and device actions only).
- The 74/100 score was rechecked, not recomputed from scratch.

## Device state left behind

- S24U `R5CX613VZBR` (your device for every session now): debug app 2026.12.24 plus the `com.mckimquyen.lenslauncher.test` APK; night mode is `no` as before. Policy now: Pixel `2B051FDH3006MU` only, so I did not touch the S24U again.
- Pixel: debug app 2026.12.24 restored from backup (`~/lens-launcher-device-backups/pixel-20261226-med03/`), test APK removed, stay-awake and animation scales restored (0.0 as found).
- The three temp directories that held a copy of the private config and two release APKs were deleted at your approval.
- Local only, never pushed: `~/.config/lens-launcher/keystore-history-redact-expressions.txt`, device backups under `~/lens-launcher-device-backups/`.

## Secrets waiting for you in `myKeyStore` (nothing of this is committed)

- `com.mckimquyen.lenslauncher/app.properties`: 3 values rotated (two codes, `VIP_KEY_SECRET`); 18 other lines unchanged.
- `com.mckimquyen.watermark/app.properties`: 3 values rotated (two codes, `VIP_KEY_SECRET`); 20 other lines unchanged.
- `com.mckimquyen.compass/app.properties`: 3 values rotated (two codes, `VIP_LEGACY_SALT`); 22 other lines unchanged.
- `AdmobApplovinWrapper/ads_properties_backup.md`: the two lines that held the launcher's old secret and redeem codes now hold a marker; its git history still has the old values.
- `com.mckimquyen.reader/play-console-permission-declaration.md` shows a one-line change that is not mine; look at it before you commit.
- Old copies of the three config files are in `~/lens-launcher-device-backups/vip-rotation-20261226/` (permissions 600). Delete them when you are sure you will not roll back; they hold the old codes.
- The repo is private and tracks these files by design, so committing is a normal step; do it only when you are ready to build with the new values, because a build made from your working copy already uses them.

