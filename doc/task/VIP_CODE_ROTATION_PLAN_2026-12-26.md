# VIP code rotation plan, lens-launcher (MED-03)

Status: EXECUTED for lens-launcher on 2026-12-26 at the owner's request (see 'Result' at the end). No code or secret value appears in this file; read them from `myKeyStore/com.mckimquyen.lenslauncher/app.properties`.

## What is being rotated

- `VIP_LEGACY_30D_CODE` and `VIP_LEGACY_3D_CODE`: codes a user types to get 30 or 3 days. Checked in `VipKeys.lookupDays` and handed to the ad SDK as `vipRedeemCodes` (`AdSdkInitializer.kt:70`).
- `VIP_KEY_SECRET`: the secret given to the SDK as `vipKeySecret` (`AdSdkInitializer.kt:69`).
- All three are compiled into the APK as string constants. Anyone with the APK can read them, so rotating protects only builds made after the change.

## Measured facts that shape the plan

- Changing the secret does not drop a VIP that is already active: debug on the Pixel, then real release builds on the Pixel (A with the old secret, B with a new one, `install -r` over A; 3-day VIP stayed active). Details in `audit_report/lens-launcher_20261224/ISSUES_AND_FIX_PLAN.md`, MED-03.
- Not measured: a Play-signed upgrade, a VIP granted by an older SDK version, expiry across an upgrade, and whether the new build rejects a code only the old build accepts.
- The same code values are used by two other apps: `com.mckimquyen.compass` (both codes) and `com.mckimquyen.watermark` (both codes and the secret). Rotating only in the launcher leaves the old codes working there.
- `myKeyStore/AdmobApplovinWrapper/ads_properties_backup.md` holds the values in clear text, and 4 launcher commits on public `dev` hold the 3-day code. History is not rewritten by this plan.

## Decisions for the owner

- Rotate the codes only, or codes plus secret? The secret is also readable from every APK; rotating it is free for active VIPs (measured).
- Rotate in the other two apps in the same pass? If not, the old codes stay live there.
- Do you want to invalidate codes already handed out? Old APKs in the field keep accepting the old codes for as long as they stay installed; a new build cannot revoke that.

## Steps (when you decide)

1. Generate new values: random, letters and digits only (a symbol in a code breaks `adb input` and copy-paste in chat), about 24 characters. Keep them out of git, chat and screenshots.
2. Edit only `myKeyStore/com.mckimquyen.lenslauncher/app.properties` (and the Compass and Watermark files if you chose to). Do not edit `ads_properties_backup.md` by hand; replace or delete its values, it is a clear-text copy.
3. Build debug and run `VipKeysTest` (it reads the constants from `BuildConfig`, so it follows the new values) and `ActVipManagementThemeTest`.
4. On a device: redeem a new code, confirm the screen shows the days and an expiry; type an old code and confirm the failure dialog. Do not screenshot while the code is on screen.
5. Build the release you normally build. Check the old constants are gone from the dex (a string search over the APK, comparing hashes, never printing the value).
6. Tell whoever holds old codes to use the new ones. Users who already redeemed keep their VIP.

## Risks

- A typo in the new value locks everyone out of redeeming; step 4 is the check.
- Old builds keep working with the old codes; a rotation is not a revocation.
- The code in the public history stays valid for old builds and for the other two apps until they are rotated too.

## Result (2026-12-26)

- Rotated in `myKeyStore/com.mckimquyen.lenslauncher/app.properties`: `VIP_LEGACY_30D_CODE`, `VIP_LEGACY_3D_CODE` (24 random upper-case letters and digits each) and `VIP_KEY_SECRET` (40). The old file is kept locally at `~/lens-launcher-device-backups/vip-rotation-20261226/app.properties.before`. The changes are NOT committed or pushed in myKeyStore: you decide when the new values go to that remote.
- Compass and Watermark were not touched; they keep the old codes (and Watermark the old secret).
- `AdmobApplovinWrapper/ads_properties_backup.md`: the values of `RELEASE_VIP_KEY_SECRET` and `VIP_REDEEM_CODES` were replaced by a marker (uncommitted). Its git history still holds them.
- Checks: the 30 VIP host tests pass on the new values. On the Pixel with debug builds, judged by which keys appear in the SDK ledger (`keyVipByKeyUntil`, `keyUsedRedeemCodesList`), never by a screenshot: a build with the OLD values accepts the old 3-day code (control), a build with the NEW values rejects the old code and accepts the new one. The 30-day code was checked the same way afterwards: the old one is rejected and the new one grants exactly 30.0 days. Not checked: a release build with the new values, and an upgrade over a build with old values. The next release you build will carry the new values; builds already out keep accepting the old codes.
- Exposure during this work: the first set of new values was regenerated at once because the first new 3-day code was readable in a screenshot I looked at; the final values were never printed or shown. The old 3-day and 30-day codes were printed once more in my output while I masked the backup file (already public in history).
- The Pixel was restored to its earlier debug app and data (hashes equal to the backup), the scratch probe test was deleted before any commit, and the test APK was removed.
