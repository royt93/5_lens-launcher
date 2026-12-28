# UI-040 — LensView reads pointer index 0 only (lens can jump when the first finger lifts)

| Field | Value |
|---|---|
| Type | probe, then fix if proven |
| Status | done |
| Priority | P3 |
| Evidence | E1: code reading only (read-only audit 2026-12-27), not reproduced |
| Epic | Lens gestures |
| Estimate | 3 SP |
| Risk | Medium (every touch handler in `onTouchEvent` reads `event.x/y`) |
| Dependencies | a real two-finger gesture on a phone; `adb input` cannot make one |

## Context and evidence
`LensView.onTouchEvent` uses `event.x` and `event.y` (pointer index 0) and tracks no pointer id. During a pan a second finger keeps the state at `PANNING`; lifting the first finger makes the other finger index 0, so the touch point jumps and the hide animation can launch the icon under the jump. With reduce-motion on, `ACTION_POINTER_DOWN` takes no pinch branch at all.

## Acceptance criteria
- [x] Reproduced on the host with a two-pointer MotionEvent sequence (Robolectric, positive control: the pan follows the first finger). Not tried with two real fingers.
- [x] Proven: track the active pointer id, add a Robolectric test with a two-pointer MotionEvent sequence (red before, green after), re-run the lens gesture tests.

## Outcome (2026-12-28)
`LensView` now remembers the first pointer id at `ACTION_DOWN` and ignores `ACTION_MOVE` once that pointer is gone, so the lens stays where the first finger left it instead of jumping to the second. `LensViewSecondFingerPanTest` was red before the change and is green after. `com.mckimquyen.views.*`: 413 tests, 0 failures. `lintDevDebug`: no errors reported. No device smoke (needs two real fingers).
