# VIP code rotation plan, lens-launcher (MED-03)

Status: plan only, nothing rotated and no code changed. No code or secret value appears in this file; read them from `myKeyStore/com.mckimquyen.lenslauncher/app.properties`.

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
