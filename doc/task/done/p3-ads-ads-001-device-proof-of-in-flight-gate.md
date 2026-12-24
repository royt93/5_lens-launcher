# ADS-001: device proof that the in-flight gate holds across a real ad load

- Priority: P3. Status: todo. Evidence: `confirmed` (gap), not a known defect.
- Context: `InFlightGate` (`6a5e55c8`, wired in `936aeb20`) makes Start, About and Watch ad refuse a second request until the ad callback returns. Unit tests prove the gate; TECNO runs on 2026-12-23 proved no regression and a normal release, not the case it exists for.
- Gap: a tap more than 1.5 s after the first, while the SDK is still loading the ad, was never produced on a device. The SDK showed no interstitial in most runs (hourly fullscreen cap, no fill).
- Also unproven on a device: rewarded when the activity is recreated during the ad (the rewarded ad failed to load in 4 attempts), and the late-interstitial `isGone` guard.
- Acceptance: on the owner's TECNO, with the SDK allowed to show an interstitial, one tap at about 2 s after the first while the ad loads gives one `AdActivity`; a rewarded ad finished across a font-scale or night-mode change still grants VIP; revoke VIP afterwards and restore device settings.
- Not planned unless a store report shows duplicate ads or a lost reward.

- Update 2026-12-24: rewarded across a font-scale change was run on the Pixel (debug) and the VIP grant survived; the destroy-before-earn order is inferred, not logged. The slow-load gate case and the late-interstitial guard are still unproven.

- Update 2026-12-24 (later): rewarded across a font-scale change is now proven on the signed release 2026.12.24 with full timestamps (relaunch 13:45:01, reward after 13:45:07). Remaining: slow-load gate case and the late-interstitial `isGone` guard.

- Update 2026-12-24 (final): the slow-load case is not reachable by SDK design (`showInterstitial` is immediate or fails fast), see the audit doc. Only the late-interstitial `isGone` guard lacks device proof; needs an interstitial to show and the activity to be recreated while it plays. Safe to leave open as P3.

## Prompt Loop Feature

```
Work on ADS-001 in the lens-launcher repo, branch dev only, Pixel 2B051FDH3006MU only (adb -s). Try to put a real interstitial on screen while a second tap lands more than 1.5 s later. Stop and report at any ad covering the UI; banners are ignored; never a real ad. Record screenshots and logcat paths. SDK bytecode says the slow-load case is unreachable, so a clean "not reachable" result with evidence is a valid outcome.
```

### End Loop Criteria
1. Audit every code change and self-score out of 10.
2. Unit, widget and integration tests cover every case, or a stated reason why a layer does not apply.
3. Smoke test on the Pixel with evidence and no real ad.
4. Only when it works and the score is above 9/10: commit and push, and move this file from `todo/` to `done/`.

## Closed 2026-12-24 without implementation

Owner chose to clear the leftover backlog items. The slow-load case is unreachable by SDK design and rewarded-across-recreate was proven on the Pixel (see the updates above). The late-interstitial `isGone` guard was never reproduced on a device; it rests on the code path and unit tests only. Reasons and the reopen condition are recorded in `doc/feature.md` under Deferred.
