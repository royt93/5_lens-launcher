# UI-040 — LensView reads pointer index 0 only (lens can jump when the first finger lifts)

| Field | Value |
|---|---|
| Type | probe, then fix if proven |
| Status | todo |
| Priority | P3 |
| Evidence | E1: code reading only (read-only audit 2026-12-27), not reproduced |
| Epic | Lens gestures |
| Estimate | 3 SP |
| Risk | Medium (every touch handler in `onTouchEvent` reads `event.x/y`) |
| Dependencies | a real two-finger gesture on a phone; `adb input` cannot make one |

## Context and evidence
`LensView.onTouchEvent` uses `event.x` and `event.y` (pointer index 0) and tracks no pointer id. During a pan a second finger keeps the state at `PANNING`; lifting the first finger makes the other finger index 0, so the touch point jumps and the hide animation can launch the icon under the jump. With reduce-motion on, `ACTION_POINTER_DOWN` takes no pinch branch at all.

## Acceptance criteria
- [ ] Reproduce with two real fingers (owner or a scripted multi-touch) and a draw counter as positive control; record whether the jump is visible.
- [ ] If proven: track the active pointer id, add a Robolectric test with a two-pointer MotionEvent sequence (red before, green after), re-run the lens gesture tests.
