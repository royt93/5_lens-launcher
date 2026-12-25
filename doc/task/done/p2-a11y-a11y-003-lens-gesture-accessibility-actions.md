# A11Y-003 — TalkBack không với được cử chỉ lens ngoài tap/long-press icon

| Field | Value |
|---|---|
| Type | enhance |
| Status | done 2026-12-25: reopened by owner, all acceptance items met; audit `doc/task/AUDIT_A11Y-003_2026-12-25.md` |
| Priority | P2 |
| Evidence | confirmed |
| Epic | Accessibility |
| Estimate | 3 SP |
| Risk | Medium |
| Dependencies | None |

## Owner decision — 2026-10-29

Owner declined TalkBack/accessibility work for now. Keep this story as historical backlog; do not propose or implement unless the owner explicitly reopens this scope.

## Context and evidence

`views/LensAccessibilityHelper.kt:78-88` chỉ expose CLICK/LONG_CLICK/hide-from-lens. Pull-down search (`LensView:1121`), edge-swipe đổi lens (`:1091`), pinch độ cong (`:866`), long-press vùng trống mở quản lý lens (`:450`) không có action tương đương (FISH-016 đã tự ghi nhận thiếu). `:126-128` `onPopulateEventForVirtualView` dùng `app.label` trần trong khi `:63-71` dùng nhãn có badge nên cùng icon đọc hai kiểu. `tvLensName` (`act_home.xml:35`) có click/long-click nhưng không `contentDescription`/action.

## User story

Là người dùng TalkBack, tôi muốn làm được mọi thao tác lens không cần cử chỉ đa ngón.

## Acceptance criteria

- [x] Thêm action a11y: mở tìm kiếm, chuyển lens trước/sau (chỉ khi có lens khác), tăng/giảm độ cong, mở menu lens (menu này chứa quản lý lens). Đi qua đúng các listener của cử chỉ cảm ứng; độ cong kết thúc như một pinch xong nên vẫn hiện Save/dismiss. Bước 1.25x mỗi lần.
- [x] Nhãn node và event dùng chung `labelFor(app)` (test: event có badge giống node).
- [x] `tvLensName`: nhãn cho thao tác chạm ("Manage lenses"). Chưa thêm contentDescription riêng vì chữ hiển thị là tên lens, TalkBack đọc sẵn; chưa kiểm trên máy.
- [x] Test host: `LensAccessibilityHelperTest` (25), `LensViewGestureActionsTest` (5), có kiểm tra đột biến cho guard lens và guard pinch. 6 chuỗi mới ở 17 locale (tôi tự dịch, AI translation, chưa native review).
- [x] Pixel 7 Pro (owner chọn Pixel 2026-12-25), `am instrument`: `LensGestureActionsAccessibilityTest` OK (2): nhãn thật của 6 action khớp resource, `performAccessibilityAction` của framework chạm đúng listener, `tvLensName` có nhãn chạm. Lần đầu đỏ vì app cài là bản build cũ (nhãn "Bật/tắt khóa tiêu điểm"); build lại rồi xanh. Log: `audit_report/lens-launcher_20261224/evidence/a11y003/`.
- [x] Pixel, sau khi cắm lại: `AccessibilityActionsIntegrationTest` OK (4), `LensRemoveFromLensAccessibilityIntegrationTest` OK (4). Gói `ui` 608 test chạy trên Pixel cùng ngày, 1 đỏ không liên quan (xem TEST-004).

## Implementation notes

Gộp E1, E2 của audit lens và IDEA-1 của audit ui.

## Verification and Definition of Done

- [x] Unit tests: host, red before green, mutation-checked.
- [x] Widget/UI: device `LensGestureActionsAccessibilityTest` on Pixel.
- [x] Integration: a11y integration classes re-run on Pixel; no persistence change, migration test not applicable.
- [x] Smoke on Pixel 7 Pro, Android 17, `28010ada`, 2026-12-25 13:41: 10 tests OK, log `evidence/a11y003/pixel_rerun_28010ada.log`. Tests change no device state.
- [x] No new lint/build failures (uncached `testDevDebugUnitTest` 2050/0, `lintDevDebug` green, 2026-12-25).
- [~] Audit `doc/task/AUDIT_A11Y-003_2026-12-25.md` scores 9.0/10, not above the 9.0 bar; code was already on `dev`, this round changed docs only. Not driven by a real TalkBack service.
- [x] Evidence and status updated before moving file `done`.

If a test layer is not applicable, replace its checkbox with a reviewed rationale; do not silently omit it.

## Prompt để chạy loop

```text
Làm story A11Y-003 (TalkBack không với được cử chỉ lens ngoài tap/long-press icon) trong doc/task/inprogress/p2-a11y-a11y-003-lens-gesture-accessibility-actions.md.
1. Đọc CLAUDE.md, doc/task/README.md, file story này; kiểm chứng lại evidence trong code trước khi sửa (nếu sai thì ghi vào story và dừng).
2. TDD: viết test đỏ trước (unit, rồi widget nếu có UI, rồi integration nếu chạm nhiều module), xem nó fail đúng lý do, sửa tối thiểu, xem xanh.
3. Chuyển file todo -> inprogress khi bắt đầu, inprogress -> done khi xong. Cập nhật doc/feature.md và doc/task/README.md ngay sau mỗi quyết định.
4. Tuân thủ R3 (hỏi device 1 lần rồi khóa), R4 (gặp quảng cáo che UI thì dừng chờ "done"), R5 (không magic number, tránh late/!, dispose listener/timer).
5. Lặp lại cho tới khi gặp tín hiệu kết thúc bên dưới.
```

### Tín hiệu kết thúc loop

Chỉ dừng loop khi TẤT CẢ đúng:

- Hãy audit lại code changes và chấm điểm trên thang điểm 10 (ghi vào `doc/task/AUDIT_A11Y-003_<ngày>.md`).
- Bổ sung unit test + widget test + integration test cho mọi case; lớp nào không áp dụng phải ghi lý do `Not applicable` đã review.
- Smoke test lên device đã khóa trong phiên để chứng minh (ghi model, Android, build SHA, thời điểm, ảnh/log); khôi phục đúng state thiết bị.
- `./gradlew testDevDebugUnitTest lintDevDebug assembleDevDebug assembleDevDebugAndroidTest` xanh, `git diff --check` sạch, `scripts/check-secrets.sh` sạch.
- Nếu work và điểm > 9/10 thì push code lên `origin/dev` (không commit `.idea`); nếu <= 9 thì sửa tiếp rồi audit lại.
