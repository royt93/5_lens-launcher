# BUILD-006: fallback to local.properties for the private config path

- Priority: P3. Status: todo. Type: enhance. Source: audit 2026-12-24 (`audit_report/lens-launcher_20261224/ISSUES_AND_FIX_PLAN.md`).

## Context and evidence

`app/build.gradle:20-30` tries `LENSLAUNCHER_PRIVATE_CONFIG_DIR`, then two fixed paths under `/Users/loitran` and `/Users/LoiTP`. There is no `local.properties` fallback, so a third machine fails unless the env var is set (it fails loudly, not silently).

## Acceptance

- [ ] Owner approves the gradle change.
- [ ] Order: env var, `local.properties` key, the two known paths.
- [ ] `python3 scripts/test_release_signing_contract.py` stays green and a release task still fails fast with no config.

## Prompt Loop Feature

```
Work on BUILD-006 in /Users/loitran/AndroidStudioProjects/@mckimquyen/@playstore/@prodution/@ad/260620_lens-launcher, branch dev only.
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
