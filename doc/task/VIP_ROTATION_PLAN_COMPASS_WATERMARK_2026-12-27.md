# VIP code rotation plan for Compass and Watermark

Status: plan only, written from a read-only look. Nothing in those repos or in their `app.properties` was changed. No value appears here. The launcher's rotation (done 2026-12-26) is in `VIP_CODE_ROTATION_PLAN_2026-12-26.md`.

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
