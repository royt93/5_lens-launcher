# OPS-001 — Phones left in a changed state

| Field | Value |
|---|---|
| Type | housekeeping |
| Status | todo (waits for the phones to be on adb) |
| Priority | P3 |
| Evidence | confirmed for the A50s; unverified for the S24U |
| Epic | Test devices |
| Estimate | 1 SP |
| Risk | Low |
| Dependencies | owner plugs the phones in |

## Context and evidence
- A50s `R58MA6WYRPE` left adb holding my release build 13e7387c80a17917 instead of baseline 410212b7ac1e471c.
- S24U `R5CX613VZBR` left adb right after the last `restore`; its output was cut off, so the clean state is not verified. Also `/sdcard/Download/s2_v2_test.json` was to be deleted.

- UI-033: on the S24U run `AdOverlayContrastWidgetTest` once (it was red there, 3.80:1); expect green now.

## Acceptance criteria
- [ ] Each phone: gate, restore from its backup folder, DATA-IDENTICAL / test-APK hash / settings match printed, nothing else run on it.
