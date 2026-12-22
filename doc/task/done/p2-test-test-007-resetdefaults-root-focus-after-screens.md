# TEST-007 — ResetDefaultsWidgetTest mất focus root sau các màn hình WebView/Splash/VIP

| Field | Value |
|---|---|
| Type | investigate — test intermittent, nguyên nhân chưa rõ |
| Status | done — test reads the dialog through accessibility (`b86d4733`); 30/30 chain repeats green on TECNO KJ7 (2026-12-22) |
| Priority | P2 |
| Evidence | `doc/task/evidence/db-010-pixel-2026-12-06.txt` (mục ResetDefaults) |
| Risk | Suite connected không xanh ổn định; chưa biết là lỗi test hay lỗi app |
| Dependencies | Owner chấp nhận rủi ro cụ thể để qua cổng 1, hoặc điều tra tiếp |

## Hiện tượng

- `ResetDefaultsWidgetTest` (`cancelLeavesEveryValueUntouched`, `resetThenUndoRestoresValuesAndAbsentKeysAndLeavesOtherPrefsAlone`) lỗi `RootViewWithoutFocusException` sau 10 giây, trước mọi assertion reset/undo (`awaitDialogSettled`, `ResetDefaultsWidgetTest.kt:97`). Root báo `has-window-focus=false`.
- Chỉ xuất hiện khi chạy ngay sau `RemainingScreensMaterialYouTest` (ActVipManagement, SuperWebViewActivity với URL thật, SplashAct). Chạy riêng 6/6 lượt đạt; sau từng màn hình riêng 0/15 lỗi.

## Số liệu (Pixel `2B051FDH3006MU`, cùng test APK `a72c15437d`)

| APK | Chuỗi sau cả 3 màn hình | Ghi chú |
|---|---|---|
| Chưa sửa DB-010 | 0/22 lỗi | gồm 20 lượt A/B xen kẽ |
| Đã sửa DB-010 | 3/71 lỗi | gồm A/B 1/20 và lượt thu focus 0/40 (2026-12-07) |

- A/B cùng giao thức: fixed 1/20 vs unfixed 0/20, Fisher hai phía p = 1.0. Gộp mọi mẫu: p = 0.258. Không có ý nghĩa thống kê.
- Gộp mọi mẫu: fixed 3/71 vs unfixed 0/22, Fisher hai phía p = 1.0. Vẫn không phân biệt được.
- Full suite có fix: 2 lỗi này. Full suite chưa sửa: 0.

## Lượt thu focus 2026-12-07

- 40 lượt chuỗi `RemainingScreensMaterialYouTest` + `ResetDefaultsWidgetTest` trên APK có fix (`ce7feee5`) và test APK `a72c15437d`, poller `dumpsys window/activity` mỗi ~0,4 giây, không có cửa sổ quảng cáo.
- Kết quả: **0/40 lỗi**, nên không thu được cửa sổ giữ focus. Pixel khôi phục khớp (app chính vắng, test APK `a48a5efd`, 0 diff settings/package).
- Lỗi hiếm trong điều kiện này; nguyên nhân vẫn chưa biết.

## Chưa biết

- Cửa sổ nào đang giữ focus khi lỗi; 40 lượt thu focus không bắt được lỗi nào.
- Có liên quan DB-010 không: đọc source không thấy đường nối; số liệu không đủ để loại trừ hoặc khẳng định. Không gọi là flake.
- Giả thuyết chưa kiểm: `SplashAct` sau 1 giây gọi `startActivity(ActSettings)` rồi `finish()`; nếu `scenario.close()` xảy ra trước, ActSettings có thể xuất hiện giữa các test. Chưa đo.

## Cách điều tra tiếp (nếu owner duyệt)

1. Chạy lặp chuỗi lỗi, sau mỗi lượt lưu `dumpsys window` + `dumpsys activity activities` để thấy cửa sổ/Activity còn sót.
2. Nếu xác nhận Activity sót từ SplashAct: đóng/chờ nó trong test (`RemainingScreensMaterialYouTest`), thêm test chứng minh không còn Activity sau `scenario.close()`.
3. Không sửa code sản phẩm cho tới khi biết đây là lỗi test hay lỗi app.

## Điều kiện hoàn thành

- [x] Cửa sổ gây mất focus: hệ thống gán focus cho cửa sổ dialog trong khi Espresso chọn root activity không có focus (`AUDIT_RELEASE_2026-12-14.md:27`, đo bằng `dumpsys`); đã sửa test, không phải lỗi app.
- [x] Sửa tối thiểu (`b86d4733`) và chạy lặp 30 lượt chuỗi `RemainingScreensMaterialYouTest` + `ResetDefaultsWidgetTest` (6 test mỗi lượt): 30/30 `OK (6 tests)` trên TECNO KJ7, Android 14, debug `2026.12.22`, không cửa sổ quảng cáo. Giới hạn: một máy; điều kiện nhắc ban đầu ("cả hai APK") chỉ đo APK có sửa vì lỗi gốc từng đo trên Pixel, nay bị cấm; trước sửa lỗi hiếm (3/71) nên 30/30 không tự chứng minh hết lỗi, chỉ không thấy lỗi.
- [x] Hoặc owner ghi nhận chấp nhận rủi ro cụ thể (không phải "flaky"): 2026-12-07 owner chọn chấp nhận. Rủi ro: `ResetDefaultsWidgetTest` có thể mất focus root sau chuỗi 3 màn hình; đo 3/71 trên bản có fix, 0/22 trên bản chưa sửa, p=1.0, nguyên nhân chưa biết. Story giữ mở để theo dõi.
