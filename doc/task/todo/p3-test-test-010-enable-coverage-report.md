# TEST-010: add a JVM coverage report

- Priority: P3. Status: todo. Type: enhance. Source: audit 2026-12-24 (`audit_report/lens-launcher_20261224/ISSUES_AND_FIX_PLAN.md`).

## Context and evidence

`app/build.gradle` has no jacoco setup, so no coverage number exists. Editing gradle needs owner approval first (R20); dependency verification must stay green.

## Acceptance

- [ ] Owner approves the gradle change.
- [ ] `./gradlew testDevDebugUnitTest` plus the report task writes an HTML/XML coverage file.
- [ ] Record the overall figure in `doc/task/README.md`.

## Prompt Loop Feature

```
Work on TEST-010 in /Users/loitran/AndroidStudioProjects/@mckimquyen/@playstore/@prodution/@ad/260620_lens-launcher, branch dev only.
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

## Update 2026-12-24: tried, blocked by dependency verification

- Experiment: `enableUnitTestCoverage true` in the `debug` build type of `app/build.gradle`, then `./gradlew createDevDebugUnitTestCoverageReport`. Reverted afterwards; nothing from it is committed.
- Result: BUILD FAILED. `:app:testDevDebugUnitTest` stops with "Dependency verification failed for configuration ':app:jacocoAgent'": `org.jacoco.agent-0.8.13.jar`, `org.jacoco.agent-0.8.13.pom` and `org.jacoco.build-0.8.13.pom` have no entry in `gradle/verification-metadata.xml`.
- So the work needs two owner-approved changes: the one-line flag, and new checksum entries for jacoco 0.8.13 via `./gradlew --write-verification-metadata sha256 createDevDebugUnitTestCoverageReport`, per `doc/task/done/p2-build-build-001-reproducible-dependencies.md`. Review the three checksums against Maven Central before committing.
- Side effect to expect: `enableUnitTestCoverage` instruments every unit test run, so the 1990-test suite will be slower.
- Not done: no coverage number exists yet.
