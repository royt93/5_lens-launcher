# VIP code rotation plan for Compass and Watermark

Status: Watermark and Compass both ROTATED locally on 2026-12-27 (see Result and Compass rotation at the end). No value appears here. The launcher's rotation (done 2026-12-26) is in `VIP_CODE_ROTATION_PLAN_2026-12-26.md`.

## Why it matters

- Both apps use the same two legacy redeem codes as the launcher did before its rotation; Watermark also uses the same `VIP_KEY_SECRET`. So the old launcher codes still work in these two apps, and the old values are in public git history (the old 3-day code is in 5 Compass commits and 4 Watermark commits, remotes `royt93/5_compass` and `royt93/5_EasyWatermark`).
- Rotating the launcher alone did not take the old codes out of use anywhere else.

## Watermark (`261017_EasyWatermark`, branch `dev`, Kotlin DSL build)

- Same shape as the launcher: `VIP_KEY_SECRET`, `VIP_LEGACY_30D_CODE`, `VIP_LEGACY_3D_CODE` become `BuildConfig` strings (`app/build.gradle.kts` lines 74 to 77), the secret goes to the ad SDK in `MyApplication.kt:125`, the codes are checked in `feature/vip/VipKeys.kt`.
- Plan: identical to the launcher's. New values in `myKeyStore/com.mckimquyen.watermark/app.properties`, run its VIP tests, redeem the new code and reject the old one on a device, build the release.
- What carries over from the launcher measurements: with the same SDK, changing `VIP_KEY_SECRET` kept an active VIP in the launcher. Whether Watermark pins the same SDK version is NOT checked (compare the two `build.gradle` dependency lines before relying on it).

## Compass (`260921_compass`, branch `develop`, Groovy build)

- Different mechanism: plaintext codes are not in the APK. `build.gradle` hashes `VIP_LEGACY_30D_CODE` and `VIP_LEGACY_3D_CODE` with `VIP_LEGACY_SALT` into `VIP_LEGACY_30D_HASH` and `VIP_LEGACY_3D_HASH`; `VipCredentialVerifier` compares input against those hashes. A separate `VIP_INTEGRITY_SECRET` is passed to the SDK as `vipKeySecret` (`RApp.kt:23`).
- So rotating the codes (new plaintext, same salt or a new one) changes only the two hashes in new builds; the old codes then fail in new builds, and the hash of a weak or short code could still be brute-forced from an APK, which is why the code should stay long and random.
- `VIP_INTEGRITY_SECRET`: the launcher result (secret change keeps an active VIP) was measured on the launcher's code path. Compass uses the same SDK call but its own wrapper around it, so do not assume the same; measure it on a device before changing that secret, or leave the secret alone and rotate only codes and salt.
- Compass also has `VIP_TOKEN_PRIVATE_KEY` and `VIP_TOKEN_PUBLIC_KEY` in its config; those are a different mechanism (signed tokens) and are out of scope here.

## Steps for either app

1. Generate new random values (upper-case letters and digits, about 24 characters for codes), keep them out of git, chat and screenshots.
2. Edit only that app's `myKeyStore/<package>/app.properties`; keep a local copy of the old file outside git first.
3. Run the app's VIP unit tests; build debug; check on a device by reading the SDK's preferences (which keys appear), not by looking at the screen while a code is typed.
4. Mask the same values in `myKeyStore/AdmobApplovinWrapper/ads_properties_backup.md` (already done for the launcher's two lines).
5. Build the next release you normally build; builds already out keep accepting the old codes.

## Limits

- History is not rewritten: old values stay in each repo's public history and in `myKeyStore` history.
- Nothing here revokes a code already given to a person; only new builds reject it.

## Result (2026-12-27, Pixel, debug builds, owner asked for both)

- **Watermark rotated** in `myKeyStore/com.mckimquyen.watermark/app.properties`: both codes (24 characters) and `VIP_KEY_SECRET` (40). Old file kept at `~/lens-launcher-device-backups/vip-rotation-20261226/watermark/app.properties.before`. NOT committed in myKeyStore. The 83 VIP unit tests pass on the new values.
- **Watermark on the Pixel**, four SDK-level checks each in a fresh process: the new 3-day code is accepted and grants 3 days, the new 30-day code grants 30 days (expiry inside the expected window), the old 3-day and old 30-day codes are rejected and grant nothing. An earlier attempt that tried all four in one process failed because the SDK throttles after wrong attempts; running them separately is the valid form. The check calls the SDK and the app's own routing directly, it does not click through the VIP screen.
- **Compass measured, nothing rotated**: two debug builds that differ only in `VIP_INTEGRITY_SECRET` (checked on the generated `BuildConfig`), throwaway random values, not the real secret. A grants a 3-day VIP; a new process with the same secret still reads it (control); installing B over A (same signature) leaves the VIP active with exactly the same expiry. So changing `VIP_INTEGRITY_SECRET` keeps an active VIP in Compass as well, on a debug upgrade. Not measured: a release build, a Play-signed upgrade, and Compass's hashed legacy codes (rotating those only changes two hashes in new builds).
- An earlier read in Compass came back empty because the SDK stores the grant with an asynchronous write and the test process ended first; the SDK ledger had no VIP key. The valid run waits for the write and checks the ledger. I mention it so nobody trusts the first, discarded read.
- Compass was first only measured; the rotation followed, see the next section.
- Cleanup: both apps and their test APKs were removed from the Pixel, the temporary measurement configs, APKs and logs were deleted, and the two probe test files were deleted from the Watermark and Compass repos (both repos have no changes from me).
- Pixel was shared with another Claude session for part of this work. Its Coloring app took the foreground in the middle of the first Watermark attempt, so I stopped, handed the device over and resumed only after it was returned.

## Compass rotation (2026-12-27, owner asked, device: Samsung S24 Ultra only)

- Rotated in `myKeyStore/com.mckimquyen.compass/app.properties`: `VIP_LEGACY_30D_CODE`, `VIP_LEGACY_3D_CODE` (24 random upper-case letters and digits each) and `VIP_LEGACY_SALT` (new random hex). NOT changed: `VIP_INTEGRITY_SECRET` and the token keys. Old file kept at `~/lens-launcher-device-backups/vip-rotation-20261226/compass/app.properties.before`. Not committed in myKeyStore.
- The salt was rotated as well, so every stored hash is new; the old codes fail twice over (different salt and different code).
- 59 Compass VIP unit tests pass on the new values.
- On the S24U (`--user 0`; the phone has a second user the shell cannot reach), a temporary instrumentation probe called Compass's own `VipKeys.lookupDays`: the old 3-day and old 30-day codes no longer resolve (also not in lower case), the new 3-day code resolves to 3 (also with spaces and lower case, which the app trims and upper-cases), the new 30-day code resolves to 30, and a wrong input resolves to nothing. 5 of 5 tests passed. Codes were passed to the test through a private file that was deleted straight after; none was printed or shown on screen.
- This checks the code path that `FrmVip.onRedeemClicked` uses to decide a legacy code; it does not click through the VIP screen, and it does not build a release. Compass grants a legacy code with `grantVipDays`, so the SDK itself never sees the plaintext.
- Cleanup: app and test APK removed from the S24U, no leftover in `/data/local/tmp`, the probe deleted from the Compass repo (repo has no changes from me).

