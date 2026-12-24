# IDEA-001: context lens presets (USP idea)

- Priority: P3. Status: todo. Type: idea. Source: audit 2026-12-24 (`audit_report/lens-launcher_20261224/ISSUES_AND_FIX_PLAN.md`).

## Context and evidence

Idea only, no evidence of demand: switch to a chosen lens by time of day. Needs no new permission if time-based only. Location based variants would touch Play policy, so they are out.

## Acceptance

- [ ] Owner confirms the idea is wanted before any design.
- [ ] Time-based trigger only; reuse multi-lens workspaces (`adt/LensPagerAdapter.kt`).
- [ ] No ad or VIP changes.

## Prompt Loop Feature

```
Work on IDEA-001 in /Users/loitran/AndroidStudioProjects/@mckimquyen/@playstore/@prodution/@ad/260620_lens-launcher, branch dev only.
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

## Closed 2026-12-24 without implementation

Owner chose to clear the leftover backlog items. No demand evidence and no design, so nothing was built. Reasons and the reopen condition are recorded in `doc/feature.md` under Deferred.
