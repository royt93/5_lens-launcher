# QA-001: one-command Pixel smoke script

- Priority: P3. Status: todo. Type: new task. Source: audit 2026-12-24 (`audit_report/lens-launcher_20261224/ISSUES_AND_FIX_PLAN.md`).

## Context and evidence

This audit's smoke (cold start, screenshot, crash buffer, `AdActivity` check) was typed by hand. A script under `scripts/` would repeat it on `2B051FDH3006MU` only.

## Acceptance

- [ ] Script takes no device argument: it pins the Pixel and aborts if absent.
- [ ] Output goes to `audit_report/.../evidence/`; it stops and prints when `AdActivity` is on top.
- [ ] Never installs, uninstalls or clears data.

## Prompt Loop Feature

```
Work on QA-001 in /Users/loitran/AndroidStudioProjects/@mckimquyen/@playstore/@prodution/@ad/260620_lens-launcher, branch dev only.
Rules: device = Pixel 2B051FDH3006MU only (ANDROID_SERIAL, adb -s); related tests only; commits small, English, no AI trailer; ask before touching gradle, manifest, version, signing.
Loop until the End Loop Criteria hold:
1. Reproduce or measure first and keep the output. No fix without a failing test.
2. Make the smallest change; run the related tests; run lintDevDebug.
3. Audit the diff yourself and score it out of 10.
4. Smoke on the Pixel; stop at any App Open/interstitial/rewarded covering the UI and report; banners are ignored; never a real ad.
```

### End Loop Criteria
1. Audit every code change and self-score out of 10 (write the score and the reasons).
2. Unit, widget and integration tests exist for every case in this story (or a stated reason why a layer does not apply), and the related ones pass.
3. Smoke test on the Pixel with evidence (screenshot or log path) and no real ad.
4. Only when the feature works and the score is above 9/10: commit and push, and move this file from `todo/` to `done/`.
