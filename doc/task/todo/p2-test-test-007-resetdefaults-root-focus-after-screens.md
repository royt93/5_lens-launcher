# TEST-007 — ResetDefaultsWidgetTest mất focus root sau các màn hình WebView/Splash/VIP

| Field | Value |
|---|---|
| Type | investigate — test intermittent, nguyên nhân chưa rõ |
| Status | todo — theo dõi, chưa sửa |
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
| Đã sửa DB-010 | 3/31 lỗi | A/B cùng giao thức: 1/20 |

- A/B cùng giao thức: fixed 1/20 vs unfixed 0/20, Fisher hai phía p = 1.0. Gộp mọi mẫu: p = 0.258. Không có ý nghĩa thống kê.
- Full suite có fix: 2 lỗi này. Full suite chưa sửa: 0.

## Chưa biết

- Cửa sổ nào đang giữ focus khi lỗi; chưa thu `dumpsys window` đúng lúc lỗi.
- Có liên quan DB-010 không: đọc source không thấy đường nối; số liệu không đủ để loại trừ hoặc khẳng định. Không gọi là flake.
- Giả thuyết chưa kiểm: `SplashAct` sau 1 giây gọi `startActivity(ActSettings)` rồi `finish()`; nếu `scenario.close()` xảy ra trước, ActSettings có thể xuất hiện giữa các test. Chưa đo.

## Cách điều tra tiếp (nếu owner duyệt)

1. Chạy lặp chuỗi lỗi, sau mỗi lượt lưu `dumpsys window` + `dumpsys activity activities` để thấy cửa sổ/Activity còn sót.
2. Nếu xác nhận Activity sót từ SplashAct: đóng/chờ nó trong test (`RemainingScreensMaterialYouTest`), thêm test chứng minh không còn Activity sau `scenario.close()`.
3. Không sửa code sản phẩm cho tới khi biết đây là lỗi test hay lỗi app.

## Điều kiện hoàn thành

- [ ] Biết cửa sổ gây mất focus bằng bằng chứng đo được.
- [ ] Sửa tối thiểu và chạy lặp ≥ 30 lượt cùng chuỗi, cả hai APK, không lỗi.
- [ ] Hoặc owner ghi nhận chấp nhận rủi ro cụ thể (không phải "flaky").
