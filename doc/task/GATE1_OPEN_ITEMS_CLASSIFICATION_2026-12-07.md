# Cổng 1 — phân loại mục còn mở (2026-12-07)

Nguồn: `doc/task/README.md`, các story trong `doc/task/{todo,inprogress,done}/`, bằng chứng Pixel `2B051FDH3006MU` ở `doc/task/evidence/db-010-pixel-2026-12-06.txt`.
Chỉ đọc tài liệu; không đo thêm trên thiết bị, không đổi code. Đây là phân loại theo bằng chứng đang có, không phải kết luận cổng 1 đạt.

## Quy tắc

- Mục owner đã decline/defer (CI gates, `store-assets`, Ads/IAP/monetization, TalkBack, hướng dẫn SEC-001/Play Console, PR dev→master) **không** là điều kiện bắt buộc của cổng 1. Chỉ phân loại rủi ro thực tế, không mở lại.
- Mục thuộc cổng 2 (Ad SDK) hoặc cổng 3 (publish) không đóng ở đây.

## Bảng

| Mục | Trạng thái trong repo | Loại | Chặn cổng 1? | Lý do / bằng chứng còn thiếu |
|---|---|---|---|---|
| DB-010 | sửa trên dev, commit `26264418`, đã push; 3 test đỏ→xanh, lớp import 25/25 | bug P1 đã xử lý | Không, còn 1 khoảng trống | Semantics một lens đã chốt 2026-12-07. Lỗi P1 collision mới xác nhận 2026-12-08, đã sửa + 64/64 connected test liên quan xanh; evidence ở `doc/task/evidence/db-010-pixel-2026-12-08.txt`. Chưa có release smoke trên bản sửa. |
| TEST-007 (mới) | todo, theo dõi | test không ổn định chưa rõ nguyên nhân | Không (owner chấp nhận rủi ro 2026-12-07) | `ResetDefaultsWidgetTest` mất focus sau cả ba màn hình; gộp mẫu fixed 3/71 vs unfixed 0/22, p = 1.0; lượt thu focus 0/40 không bắt được lỗi. Không đủ bằng chứng để quy cho DB-010 hay loại trừ. Suite connected chưa xanh ổn định. |
| TEST-008 (mới) | todo, theo dõi | test phụ thuộc môi trường (nhiệt), nguyên nhân đã đo | Không (đã sửa trong test, chờ owner review) | Full suite connected sau sửa DB-010 mới: 32 lỗi (lượt A) và 26 lỗi (lượt C), đều xanh 32/32 khi chạy riêng ở thermal 0. Cả hai lượt lên thermal 2; hai lượt hôm trước ở thermal 0–1 không có. Ép thermal 2: 26/26 lỗi, ép thermal 0: 0/26, 3 cặp xen kẽ. Sản phẩm đúng thiết kế; test cần cố định trạng thái nhiệt. 6 lỗi Tilt/RefreshRate lượt A chưa đo riêng. Đã thêm `ThermalNormalRule` cho 17 lớp: full suite 1170 OK/0 lỗi dù máy lên thermal 2. |
| CORE-010 | done; helper có test, call site `ActVipManagement` privacy link chưa có test UI riêng | khoảng trống test | Không | Rủi ro thấp (P3), chỉ thiếu test call site. R5 yêu cầu test; ghi là nợ, không gọi "đã kiểm chứng đầy đủ". |
| UI-033 | done trên host + Pixel; S24U (nơi ghi lỗi ban đầu) chưa xác nhận lại | chưa kiểm trên máy lỗi | Không | Chỉ S24U mới chứng minh được đúng ca ban đầu. Không đổi thiết bị khi chưa được phép (khoá Pixel). Ghi "chưa xác nhận trên S24U". |
| TEST-006 | partial | bằng chứng một phần | Không | Flag restore và marker đã đọc; ảnh UI sau restore không hợp lệ. Play-signed upgrade, cloud, D2D chưa thử. Giữ partial. |
| TEST-004 | todo, 4 flake KJ7/S24U | chưa tái hiện trên Pixel | Không | Pixel xanh không chứng minh đã sửa. Cùng họ với TEST-007: cần đo chứ không gọi flake. |
| UI-032 | todo, not reproduced | chưa tái hiện | Không | Thiếu bằng chứng insets/system-bar; không gọi lỗi. |
| OPS-001 | todo | vận hành | Không | A50s giữ release `13e7387c`, S24U restore chưa xác minh; chỉ làm khi cắm máy. |
| VIP-001, REL-002 | todo, P1, phụ thuộc ADS-001/SEC-003 | thuộc chuỗi Ads/entitlement | Không (đã decline chuỗi ADS-001-dependent) | Liên quan cổng 2/3. Không tự thực thi. Cổng 3 phải tính vào khi audit publish. |
| ADS-001 | inprogress, external (Ad SDK team) | cổng 2 | Không | Chính là việc owner sẽ làm ở cổng 2. |
| SEC-001 | inprogress, owner-only | owner-only | Không | Đã DEFER vĩnh viễn hướng dẫn Play Console; không đề xuất lại. |
| STORE-001/002/003/004/005/006 | todo | `store-assets`, ngoài phạm vi | Không | Owner đã loại khỏi vòng lặp launcher. |
| TEST-001 | todo | CI gates | Không | Owner decline 2026-09-07. |
| A11Y-002/003, MON-001, FISH-001/002/003/005, INSIGHT-001 | todo | ý tưởng chưa triển khai | Không | Không phải lỗi tính năng đã phát hành. FISH-002 và TalkBack owner đã decline. |

## Quyết định semantics DB-010 (2026-12-07)

Owner chọn: backup chứa app X ở lens A, máy có X ở A và B, lens B còn sau import: **giữ hàng X ở B**. Code lọc hàng cũ theo `(lensId, identifier)`; hàng ở lens bị xóa vẫn nhường backup và bị remap về default. Test host `replaceWorkspace keeps an installed app's row in a retained lens the backup does not list it for` đỏ trước, xanh sau. Pixel `2B051FDH3006MU`: 6 lớp import/lens 63/63 xanh, APK main `0069f33e`, test APK `a72c1543`; khôi phục khớp.

## Điều kiện để cổng 1 đạt (chưa đạt)

- [x] Owner chấp nhận rủi ro cụ thể TEST-007 (2026-12-07): 3/71 trên bản có fix, 0/22 chưa sửa, nguyên nhân chưa rõ.
- [x] Quyết định semantics DB-010 còn lại và test tương ứng (2026-12-07).
- [x] TEST-008: nguyên nhân đã đo, sửa test, full suite xanh 1170/0 (2026-12-07). Chờ owner review commit.
- [ ] Release smoke trên Pixel với bản chứa bản sửa (cần build release, ký; chạm cấu hình nhạy cảm nên phải hỏi owner trước).
- [ ] Owner duyệt riêng quyết định chuyển sang cổng 2. **Hiện tại: HOLD.**

## Giới hạn của bản phân loại này

- Chưa có review độc lập toàn bộ codebase: hai agent trước bị rate limit, hai agent sau tạo branch trái yêu cầu rồi bị dừng. Danh sách trên đến từ backlog và các lượt kiểm thủ công, không phải quét toàn bộ.
- Chưa duyệt các vùng ngoài những gì đã đọc (ví dụ ads/consent runtime, VIP entitlement, hiệu năng cold start); chúng thuộc cổng 2/3.
