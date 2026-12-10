# Gate 3 release plan — 2026-12-10

Status: plan only. Upload and publish stay the owner's decision.

## Why release soon

- The live build (Play "Updated on Jun 21, 2026", source ~`67a82be3`, SDK 1.1.5) registers no test device.
- It can serve real ads to every phone, including the owner's. That is invalid-traffic exposure today.
- The migrated build (`dev`, 4 commits ahead of `origin/dev`) registers 34 owner hashes in debug and release.

## Already verified on the migrated build

- Host tests 1925 pass / 0 fail. Lint 0 errors. Signing contract 8 pass. Secret scan rc=0.
- Signed `productionRelease` certificate `DA:C2:EA:69…DB:FF`, matching myKeyStore.
- TECNO KJ7 full instrumentation: 1194 tests, 0 fail, 9 skip (before the consent-retry fix).
- Pixel and TECNO signed release: every ad request "sent from a test device", 0 warnings.
- Seen on screen with Test Ad label: banner, app open, interstitial, rewarded (grants 3 days only when earned).
- Offline start then network back: 0 ad requests before the fix, 4 test-device requests after (debug build).

## Blockers before upload

1. Bump `versionCode` and `versionName` (currently 20261123 / 2026.11.23). Needs owner approval (R20).
2. Re-run the full connected suite after the consent-retry fix. Not re-run since.
3. Re-run the signed release smoke after the fix, on TECNO only.
4. Play Console Data Safety: advertising ID, install referrer, device or other IDs.
5. `app-ads.txt` on the developer website for publisher `pub-3004713799155145`. Not documented in the repo.
6. Permission declarations. Merged manifest holds CAMERA, ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION, READ_CONTACTS, REQUEST_DELETE_PACKAGES.
7. Privacy policy must disclose ads, advertising ID and the SDKs. UMP messages are reported as published by the owner.

## Evidence still missing

- Old-VIP-user upgrade: code reading only, never run. Old build is unsafe to run on phones (real-ad warning seen).
- Release hashes for about 10 README phones (A50s, TCL, Xiaomi, vivo, ZTE, SM-A115F, S24U and others).
- Play-Store-signed upgrade path. Only debug-cert upgrade smoke exists.
- Baseline profile still references SDK 1.1.5 classes.

## Risks to accept or fix

- Local `app/keystore.jks` and `keystore.properties` still exist. The key is in the public repo history (commit `ac7e9441`).
- VIP codes and the VIP secret are unchanged old values, already in public history.
- Rewarded showed one "Could not load video" before a later success. Cause not proven, likely no-fill.

## Suggested order

1. Owner approves version bump.
2. Full connected suite on TECNO.
3. Signed release smoke on TECNO (banner, app open, interstitial, rewarded, offline then online).
4. Owner completes Data Safety, `app-ads.txt` and permission declarations.
5. Verdict GO or HOLD, then the owner uploads.
