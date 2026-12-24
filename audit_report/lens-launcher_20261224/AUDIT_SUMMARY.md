# AUDIT_SUMMARY, lens-launcher (`com.mckimquyen.lenslauncher`), 2026-12-24

Source HEAD `a9afad13` on `dev`. Version 2026.12.24 (20261224). Judged only from source and commands; logs in `evidence/`.

## Readiness score: 76/100

- Test health 25/30: 1984 host tests, 0 fail, 0 skip; androidTest not run this session.
- Release security 14/30: HEAD and signing are clean, but a 2023 key and passwords stay in public history (CRIT-01).
- Ads and test devices 18/20: 34 owner hashes kept in every build type; the ad seen on the Pixel was labelled Test Ad.
- Runtime 11/20: Pixel cold start 767 ms, no crash; only a short smoke, no gesture or release run in this session.
- Not measured: coverage (no jacoco), release AAB (owner builds it; the fix `a9afad13` is in no AAB yet).

## Keystore, config, test devices

- Signing key `df9798291...` is untracked, git-ignored and identical to the copy in `myKeyStore/com.mckimquyen.lenslauncher/keystore.jks`.
- All secrets (signing, AdMob, AppLovin, VIP) are read by `app/build.gradle` from `myKeyStore/.../app.properties` (21 keys, values not printed). Env var `LENSLAUNCHER_PRIVATE_CONFIG_DIR` wins; no `local.properties` fallback (task BUILD-006).
- Real AdMob IDs are not in source; the only `ca-app-pub` literals are Google's sample IDs in debug (`app/build.gradle:73,191-194`).
- `TestDeviceHelper` keeps the 34 owner hashes plus the emulator id for debug and release; none removed. `TestDeviceHelperTest`: 7/7.
- CRIT-01: old key and passwords in public history. CHUA XAC MINH whether the 2023 key is still valid. Not changed here.

## Feature tree and matrix

Status uses only evidence from this session: a passing test class (host) or a screenshot or log.

| Feature | Status | Risk | Evidence |
|---|---|---|---|
| Lens rendering (`views/LensView.kt`) | MOT PHAN | LOW | host tests pass (`LensRenderingContractTest`, `DepthOfFieldTest`); fisheye drawing not looked at in this run |
| Multi-lens workspaces | MOT PHAN | LOW | `LensWorkspaceDaoTest` pass; pager test is androidTest, not run |
| App list and ActHome | ON DINH | LOW | `AppAdapter*Test` pass; Home rendered with all icons (`smoke_pixel_03_after_ad_close.png`) |
| List icon reload | ON DINH | LOW | `AppIconReloaderTest` 6/6; device proof in earlier session; wiring test missing (TEST-009) |
| Lens app-choice dialog icons | CHUA XAC MINH | MEDIUM | code read only (MED-01) |
| Search (engine, T9, contacts, quick actions) | ON DINH | LOW | `AppSearchEngineTest`, `T9SearchEngineTest`, `ContactSearchEngineTest`, `QuickActionEngine*Test` pass |
| Settings tabs and reset | MOT PHAN | LOW | `ResetFlowTest`, `ResetPlanTest` pass; ActSettings opened on the Pixel; tab widget tests not run |
| Room persistence and migrations | ON DINH | LOW | `AppPersistentRoomTest`, `AppDatabaseMigration13To14Test` pass |
| Icon packs | ON DINH | LOW | `UtilIconPackManagerTest` pass |
| VIP and ads | MOT PHAN | MEDIUM | `VipPrefsTest`, `AdSdkInitializerPolicyTest` pass; App Open ad appeared on cold start and closed with Back; in-flight gate across a slow load unproven (ADS-001) |
| Shortcuts | MOT PHAN | LOW | `LensShortcutsTest` pass; static shortcuts test is androidTest |
| Backup and restore | MOT PHAN | LOW | `LayoutBackupIoBoundedReadTest`, `WorkspaceBackupPhysicsRoundTripTest` pass; import tests are androidTest |
| Accessibility | MOT PHAN | LOW | `LensAccessibilityHelperTest` pass; no TalkBack run (owner declined) |
| Permissions (camera, location, contacts) | MOT PHAN | MEDIUM | `PermissionAskedFlagsTest` pass; location and contacts need Play declarations, owner handles Play Console |
| Home widget | N/A | KHONG | no `AppWidgetProvider` in source |
| Release signing | CO RUI RO | CRITICAL | contract test 8/8, `check-secrets.sh` exit 0, but history exposure (CRIT-01) |

## Numbers

- Host unit tests: 1984 run, 0 fail, 0 errors, 0 skip (268 classes; 1985 `@Test` annotations, one not executed as a separate case). `evidence/unit_tests.exitcode` = 0.
- androidTest: 1198 `@Test` in source, NOT run this session. Earlier record: S24U 1194/0 with 9 skips on `b86d4733`, historical.
- Lint: 0 errors, 20 warnings. Signing contract script: 8/8. Secret scan: exit 0.
- Smoke (Pixel `2B051FDH3006MU`, debug build 2026.12.24): ActSettings 767 ms; App Open ad with "Quảng cáo thử nghiệm" label closed by Back; Home screen shown; crash buffer 0.
- No real ad seen. Banner ads ignored by owner instruction.

## Task breakdown in `doc/task/todo/` (28 files, 8 added or updated now)

- Bug: ICON-004, TEST-009, ADS-001 (loop prompt added)
- Enhance: LINT-010, TEST-010, BUILD-006
- New task: QA-001
- Idea and USP: IDEA-001
- 20 older stories were not touched.

See `ISSUES_AND_FIX_PLAN.md`, `../../doc/task/todo/` and `evidence/`.
