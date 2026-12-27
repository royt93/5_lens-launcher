# Proposal for the AdmobApplovinWrapper repo: narrow `consumer-rules.pro` (R8 milestone 15/02/2027)

Priority note (round 2): the launcher's real `r8.json` shows about 26 percent on each metric and its DEX is below Play's 10 MB enforcement floor, so this change is a margin improvement, not an urgent fix; see `AOS17_PHASE0_1_REPORT_2026-12-27.md` section B.

Status: PROPOSAL ONLY. Nothing in `royt93/AdmobApplovinWrapper` was changed. The numbers come from the launcher's own release build (`minifyProductionReleaseWithR8`, wrapper 1.8.5, play-services-ads 24.5.0, applovin-sdk 13.6.3). It is for the owner to decide, because the wrapper's own audit marked this change "high risk for every downstream app, needs a real R8 build and a full ad flow before merging".

## What the launcher showed

- The launcher cannot fix its R8 share from its own rules: removing its three keep lines changed nothing, because the libraries bring the same keeps (`aos17` report, section 1).
- In the merged release config, the wrapper's `consumer-rules.pro` (lines 65-69, in the section "Google Mobile Ads SDK") keeps:
  - `com.google.android.gms.ads.**` (670 classes unrenamed in the launcher's mapping),
  - `com.google.android.gms.internal.ads.**` (**5777** classes unrenamed),
  - `com.google.android.gms.common.**` (579),
  - `com.google.ads.**` (7),
  - and `com.google.android.gms.ads.identifier.**` (inside the first group).
- Class-name obfuscation proxy now: 3085 of 12341 = **24.998 percent**, 2 classes short of 25.000 (my own count, not Google's metric).

## What the wrapper's own audit already said

`doc/audit/audit_gemini.md` section 15 item 5 (2026-07-26) and finding R-19.4: the rule keeps about 5223 of 5228 `play-services-ads` classes while Google's own rule inside the AAR keeps one class (the `ClientApi` constructor); recommended to narrow it "after a real minified release, a look at `mapping.txt` and a smoke test of both providers and ad formats". The same audit found the `-keep com.applovin.**` line redundant, and it was removed on 2026-07-29 (that is why the launcher's mapping shows AppLovin kept by AppLovin's own rule only).

## Measured result (round 4)

Dropping the five broad Google keeps (and nothing else) took the launcher's three Play scores from about 26 to about 60 percent and the DEX from 9.63 to 8.41 MB, on a local bundle. Test-ad smoke on an Android 17 phone with a minified debug build passed for App Open, banner and rewarded (details in `AOS17_PHASE0_1_REPORT_2026-12-27.md` section I). The class-name upper bounds in the next section undercount: Play also counts fields and methods.

## Rough size of the prize (upper bounds, not predictions)

| If the wrapper stopped keeping | Class names renamed would reach at most |
|---|---|
| `gms.ads.**` and `gms.common.**` | about 35 percent |
| also `gms.internal.ads.**` and `com.google.ads.**` | about 82 percent |

These are ceilings: they assume nothing else keeps those classes, and Google's AAR still has its own keep lines. AppLovin keeps 1324 classes on its own and cannot be changed from here.

## Suggested change (to be decided and done in the wrapper repo)

1. In `admob-wrapper-sdk/consumer-rules.pro` replace the blanket keeps for `gms.ads.**`, `gms.internal.ads.**`, `gms.common.**` and `com.google.ads.**` with nothing, relying on the keeps shipped inside `play-services-ads` and `play-services-basement`. Keep `-dontwarn` lines and the `com.google.ads.mediation.applovin.**` adapter keep (that adapter is not in the AppLovin AAR).
2. Keep what the wrapper itself needs by reflection, found by test, not by guess: build the sample `app` module release with R8 and read `usage.txt` for any class the wrapper loads by name.

## How to prove it before releasing a new wrapper version

1. Build the wrapper sample release with the change; confirm R8 finishes with no "Missing class" and read `mapping.txt` (percent renamed).
2. Build the launcher release against the new wrapper; compute renamed, removed, and DEX size the same way as the launcher report did.
3. On a device, with **test ads only** (the launcher's debug build uses Google's test ad units, and its test-device hashes stay in both build types): show a banner of each size, an interstitial, a rewarded ad, an App Open ad, and the UMP consent form, on both the AdMob and the AppLovin provider. A real ad on a test device is a stop condition.
4. Run the wrapper's own unit tests for the gms and nongms flavours.
5. Only then publish a new tag and bump the launcher, Compass and Watermark (all three use 1.8.5) one at a time.

## Risks to weigh

- Every downstream app (this launcher, Compass, Watermark) inherits the change; a missing keep shows up as a crash in a release build only, not in debug.
- The two sealed hierarchies the wrapper audit flagged (`AdBannerSize`, `AdEvent`) need the mapping check from step 1.
- AppLovin's own 1324 kept classes stay, so even a perfect result depends partly on the vendor.

## What I did not do

No edit, build or test inside the wrapper repo; no ad was shown for this proposal.

## Round 5: the change was prepared and measured (nothing pushed)

Owner picked "fix in the wrapper repo". I cloned `royt93/AdmobApplovinWrapper` (main, `97d5adf`) to a scratch directory, removed the five broad Google keep lines (`consumer-rules.pro`, the `-dontwarn` lines stay) and saved the diff as `doc/audit/wrapper-consumer-rules-narrow.patch`. No commit, tag or push in the wrapper repo.

- Wrapper's own demo app (`:app:minifyGmsReleaseWithR8`): builds, no missing-class error. Classes renamed in `mapping.txt`: 31.60 percent before, 80.55 percent after (my own count).
- Launcher `bundleProductionRelease` built against the patched wrapper (local Maven artifact, injected through a throwaway Gradle init script, tracked files untouched): DEX 8.41 MB, scores 60.12 / 59.23 / 59.60 (`scripts/check_r8_margin.py`). Same numbers as the local-filter experiment, so the wrapper change reproduces it.
- S24U (Android 17), minified debug build, AdMob, Google test ads only: App Open and interstitial test ads appeared and closed; the About screen opened after the interstitial; no crash, and no `ClassNotFoundException` in the cold-start log.
- Not covered: the UMP consent form (the S24U is not in a region that shows it), AppLovin (deferred by owner), a minified release build on a device.

To release: tag the wrapper, then bump the launcher (one app at a time; Compass and Watermark also use 1.8.5). Pushing or tagging the wrapper needs the owner's go-ahead.

## Round 6: applied inside the launcher only (owner: no change to the wrapper or SDK)

Owner chose to keep the wrapper repo untouched, so the launcher now ignores the wrapper's consumer rules in release (`optimization.keepRules.ignoreFrom`) and ships `app/proguard-ads-wrapper.pro` (the 1.8.5 rules minus the five blanket Google keeps).

- Real repo build `bundleProductionRelease`: DEX 8.41 MB, scores 60.12 / 59.23 / 59.60 (was 9.63 MB, about 26 percent).
- `AdsWrapperKeepRulesCopyTest` (4 tests) fails when the wrapper version changes without a fresh copy, when a blanket keep comes back, or when the `ignoreFrom` line is removed; each case was checked red by mutation.
- S24U (Android 17), minified debug build with these exact settings, AdMob test ads only: App Open and interstitial test ads appeared and closed, About opened, no crash, no R8-type error, no `ClassNotFoundException` in the log.
- Not covered: UMP form (no EEA on the device), AppLovin (deferred by owner), minified release on a device (signature differs from the installed debug app, no uninstall without approval).
- The wrapper patch from round 5 stays unapplied in `doc/audit/wrapper-consumer-rules-narrow.patch`.
