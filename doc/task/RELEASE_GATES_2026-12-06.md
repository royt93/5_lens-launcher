# Kế hoạch ba cổng phát hành

> Cho lượt thực thi: chỉ làm task đã được owner chọn; launcher dùng duy nhất `dev`, không tạo nhánh, worktree hoặc PR. Memory sync đúng package vào existing `royt93/myKeyStore/main`.

**Mục tiêu:** đánh giá lỗi và độ hoàn thiện trước; chỉ sau khi đạt cổng 1 mới migrate Ad SDK; sau migration mới audit bản phát hành hoàn chỉnh.

**Cách làm:** tách kết luận theo từng cổng. Test xanh không đồng nghĩa app không còn lỗi. Mỗi kết luận ghi commit, bằng chứng mới, bước bỏ qua và giới hạn; không dùng điểm số để che lỗ hổng kiểm chứng.

**Nền tảng:** Android Kotlin/Java, Room, Robolectric/JUnit, Android instrumentation; không thêm thư viện trong vòng audit.

## Ràng buộc

- Chỉ Pixel `2B051FDH3006MU` cho lệnh thiết bị; gate và bảo vệ baseline trước mọi cài đặt. Thiết bị vắng hoặc đang được phiên khác dùng thì dừng.
- Có quảng cáo trong flow screenshot: dừng và chờ owner xác nhận done.
- Chưa sửa SDK quảng cáo, signing, version, manifest, permission hoặc build configuration trong cổng 1.
- Backlog đã decline/defer được kiểm để phân loại; không tự mở lại hoặc tự thực thi.
- Không tạo branch/PR; không gom file `.idea/`, reader hoặc app khác vào commit.
- Trước commit/push: đưa git status; chỉ commit/push khi owner yêu cầu. Memory-only sync vào existing myKeyStore/main đã được yêu cầu cho kế hoạch này.

## Cổng 1 — Bug / risk / unfinished / todo (ĐANG LÀM)

### Task 1: Lập baseline audit
- [x] Ghi commit code được đọc: `f2e384df`.
- [x] Chạy `./gradlew testDevDebugUnitTest lintDevDebug --rerun-tasks`: 1889 tests, 0 failures/errors/skipped; lint 0 errors, 16 warnings; exit 0.
- [x] Phân biệt kết quả cũ và kết quả mới: chưa có connected suite/release smoke mới trong audit 2026-12-06.
- [ ] Review độc lập hoàn tất: hai agent ban đầu lỗi API/rate limit, không có kết quả hợp lệ từ chúng.

### Task 2: Xác minh rủi ro mất dữ liệu import đa lens
- File sản phẩm: `app/src/main/java/com/mckimquyen/model/LensWorkspaceDao.kt:105-138`.
- Test hiện có để mở rộng nếu owner duyệt sửa: `app/src/androidTest/java/com/mckimquyen/util/WorkspaceBackupImportIntegrationTest.kt`.
- [x] Đối chiếu khóa Room `(LENS_ID, IDENTIFIER)` với `preservedByIdentifier` chỉ gom theo `identifier`.
- [x] Mô hình SQLite: app đang cài có hàng ở default/work, backup không chứa app nhưng giữ cả hai lens; hai hàng cũ chỉ còn một sau phép gom hiện tại.
- [x] Test Room đỏ trên code hiện tại cho app đã cài, vắng backup, hai lens còn lại; assert favorite/folder/order/visibility/pinned của từng lens. Đối chứng một lens xanh. Chi tiết: `doc/task/evidence/db-010-pixel-2026-12-06.txt`.
- [ ] Test Room cho app có trong backup của một lens nhưng không có trong lens còn lại; không tự quyết giữ/ghi đè khi quy tắc sản phẩm chưa rõ.
- [x] Rollback: test đỏ trên Pixel, `restoreDatabase` giữ hàng thừa của import thất bại. Remap collision cũng đỏ (lens bị xóa ghi đè lens giữ lại).
- [x] Owner duyệt và đã sửa tối thiểu (DAO + rollback), ba test xanh trên Pixel. Full connected suite sau sửa: 1119 pass / 35 fail / 14 skip (1168). Đối chứng đúng 35 phương thức lỗi trên code chưa sửa: 32 pass / 3 fail; ba lỗi có sẵn tái hiện. Chạy lại cùng 35 test trên bản đã sửa cho kết quả y hệt (32/3), chưa quan sát khác biệt trong hai lượt chọn riêng; chưa loại trừ tương tác DB-010/full suite. 32 lỗi còn lại chưa tái hiện trong lượt chọn riêng, nguyên nhân chưa rõ (cần full suite trên bản chưa sửa để đối chiếu). Bằng chứng ở file DB-010. Còn: phân loại fail, release smoke, quyết định semantics "app có trong backup ở một lens". Cổng 1 vẫn HOLD.

### Phân loại connected suite — owner chọn kết hợp 1 + 2 + 3 + 4
- Owner duyệt tiếp kết hợp sửa 3 lỗi test + điều tra 32 lỗi + chạy full baseline. Hai file test đã sửa tối thiểu: `runOnMainSync` bao phần dựng/bind/assert LensPagerAdapter; danh sách expected menu thêm `menuItemMoveToLens` và assert mục này ẩn. Build/lint thành công; targeted Pixel hai lớp đạt 13/13, trạng thái máy khôi phục khớp baseline. Full baseline kế tiếp giữ hai sửa test này, chỉ bỏ tạm DB-010 production; không so sánh như thể APK test vẫn giống lượt cũ.
- [x] Điều tra 3 lỗi tái hiện: hai test `LensPagerAdapterLockWidgetTest` dựng `LensView` ngoài UI thread (log `Looper.prepare()`); test menu search thiếu mục ẩn `menuItemMoveToLens` trong expected list. Owner đã duyệt sửa hai file test; đã kiểm chứng targeted xanh, không đổi production.
- [ ] Full suite APK chưa sửa bị ngắt khi Pixel mất kết nối ở test 565: hoàn tất 564/1168 (558 pass/3 fail/3 skip). Lỗi cleanup đã khắc phục sau kết nối lại; APK test, cài đặt và danh sách package khớp baseline mới. Lượt kế tiếp với test đã sửa hoàn tất 1168: 1156 pass/3 fail DB-010 dự kiến/9 skip. Cả 35 test từng lỗi đều pass. Full suite bản có DB-010 với cùng APK test mới hoàn tất: 1157 pass/2 fail/9 skip. Ba test DB-010 và cả lớp import25/25 xanh; hai lỗi mới ở ResetDefaultsWidgetTest do root không focus10giây, trước assertion reset/undo. Nguyên nhân gốc chưa rõ, không gọi flake; theo dõi ở TEST-007 (A/B 20 cặp: fixed 1/20, unfixed 0/20, p=1.0). Pixel khôi phục khớp snapshot mới. Suite vẫn chưa xanh; cổng 1 cần owner chấp nhận rủi ro cụ thể hoặc điều tra tiếp.
- [ ] Soát trạng thái rò: 57 mẫu đo trong một phần lượt baseline cho animator 1.0, low_power 0, thermal 0–1 (dưới ngưỡng reduce >=2). Chưa giải thích 32 lỗi trước; không thấy test ghi override thermal/low_power trong lần soát hiện tại. Không gọi flake.
- [x] Đồng bộ memory/kế hoạch lên existing `myKeyStore/main` tại `b0b8b73`, chỉ 3 file launcher; reader giữ nguyên. Bản đồng bộ kế tiếp ghi kết quả bị ngắt và recovery, không coi suite xanh.
- Sự cố thao tác: hai agent audit dùng isolation đã tự tạo branch/worktree phụ `worktree-agent-a1b9ba77c69e8f42b` và `worktree-agent-acae2dd84c232ea86`, trái yêu cầu owner. Đã dừng cả hai; không tự xóa. Launcher chính vẫn `dev`; không có kết quả audit độc lập hoàn chỉnh từ hai agent.

### Task 3: Phân loại các mục còn mở
- [ ] `CORE-010`: privacy-link call site chưa có test UI riêng; helper được test không thay thế hoàn toàn cho call site.
- [ ] `UI-033`: fallback màu được test host, Pixel xanh; S24U nơi ghi nhận lỗi cũ chưa được xác nhận lại. Không tự đổi thiết bị để đóng mục.
- [ ] `TEST-006`: upgrade debug có đối chứng; restore flag/marker đã đọc, ảnh UI sau restore không hợp lệ do baseline cleanup xảy ra trước. Giữ trạng thái partial.
- [ ] `TEST-004`: flake KJ7/S24U chưa tìm nguyên nhân; Pixel hai lượt xanh không chứng minh lỗi đã sửa.
- [ ] `UI-032`: side insets/system-bar evidence chưa đủ, không gọi là lỗi đã tái hiện.
- [ ] `OPS-001`: tình trạng máy khác là ghi nhận lịch sử, không tự chạm ngoài khóa Pixel.
- [ ] Tách ý tưởng chưa triển khai khỏi bug của tính năng đã phát hành; không bắt làm mọi idea để đạt cổng.

### Checklist còn lại để release (cập nhật 2026-12-08)

Cổng 1 (HOLD):
- [x] DB-010 sửa + test (host 1891/0, lint 0 lỗi; Pixel 64/64 lớp import/lens).
- [x] TEST-007: owner chấp nhận rủi ro cụ thể (3/71 fixed vs 0/22 unfixed, p=1.0).
- [x] TEST-008: nguyên nhân đã đo (thermal), sửa bằng `ThermalNormalRule`; full connected 1170 OK/0 lỗi.
- [x] Push `dev` lên `origin/dev` đến `b13b1b45`; các commit sau đó chưa push.
- [x] Xác minh và xử lý phát hiện review (2026-12-08, bằng chứng `evidence/gate1-review-findings-2026-12-08.txt`): cap import (`7821b32c`), index IDENTIFIER Room 14 (`c85b4267`), strip `Log.e` (`961ddcdc`), recovery checkpoint DB-009 khi khởi động (`ee4d90af`). `setCurrentActivity` bị bác bỏ: SDK dùng WeakReference.
- [x] Full connected suite S24U sau các thay đổi (2026-12-08): 1139 pass / 23 fail / 11 skip; 21/23 xanh khi chạy riêng với animator 1.0 (lúc chạy full animator tụt về 0, chưa rõ ai đặt); còn 2: `ResetDefaultsWidgetTest` (TEST-007 đã chấp nhận) và `LensViewFocusSnapProfileTest` (chưa rõ nguyên nhân). Chi tiết `evidence/gate1-s24u-full-suite-release-smoke-2026-12-08.txt`.
- [x] Sửa 2 lỗi lifecycle (`0bf8af75`): guard lướt cạnh `LensViewHolder`, tăng `snapshotVersion` ở `RAppsSingleton`.
- [ ] Lifecycle audit (agent trước hỏng do lỗi 503; làm lại, không dùng worktree/remote).
- [x] Release smoke S24U `productionRelease` ký: chỉ smoke mở màn hình (ActSettings, ActHome), 0 crash, 0 log app, 0 cửa sổ quảng cáo. Đã kiểm nâng cấp tại chỗ trên Pixel (`134ba042` 2026.10.07 → `5004336a` dev mới, seed v12 → v13 → v14): 0 hàng mất/đổi, cả hai index có mặt, 0 crash. Giới hạn: cặp APK debug cùng chứng thư, chưa phải bản ký trên Play Store.
- [ ] `LensViewFocusSnapProfileTest`: xanh 3/3 trên Pixel (animator 1.0, thermal 0), nhưng lỗi trên S24U (`apps=40` trong full suite, `apps=120` khi chạy riêng, pull 0.0) chưa tái hiện và chưa rõ nguyên nhân vì S24U đã rời adb. Cũng chưa rõ ai đặt window/transition scale về 0 lúc chạy full suite S24U. Đọc code (không cần máy): pull chỉ bằng 0 khi `snapOn` false, tức reduced motion được lấy mẫu một lần ở `ACTION_DOWN`; sweep lỗi đổi từ `apps=40` sang `apps=120` giữa hai lượt nên giống trạng thái thay đổi hơn là hình học/mật độ. Giả thuyết chưa chứng minh. Owner khóa Pixel; cần owner quyết: chấp nhận rủi ro cụ thể này, hoặc cắm lại S24U để poll animator/battery saver trong lúc chạy.
- [x] Full connected suite Pixel (khóa thiết bị hiện tại, 2026-12-08): **1173 test, 0 lỗi, 9 skip**; release `productionRelease` ký: gesture thật qua adb trên Pixel, 0 crash/ANR, 0 log app, 0 quảng cáo (`evidence/gate1-pixel-full-suite-release-smoke-2026-12-08.txt`). Cùng mã trên S24U cho 23 lỗi nên đó là đặc thù máy/trạng thái S24U, chưa rõ nguyên nhân.
- [x] **Owner duyệt rời cổng 1 (2026-12-08)**, chấp nhận hai giới hạn cụ thể: (1) smoke nâng cấp mới dùng cặp APK debug cùng chứng thư (`134ba042` → `5004336a`), chưa phải APK Play Store ký → làm lại ở cổng 3/Internal Testing; (2) 23 lỗi cùng mã chỉ xảy ra trên S24U (21 hết khi chạy riêng; còn TEST-007 đã chấp nhận và `LensViewFocusSnapProfileTest` chưa rõ nguyên nhân), Pixel 1173/0 lỗi. Không thêm điều kiện nào khác.

Cổng 2 (owner làm): consent trước init, offline/timeout không tính là đã đồng ý, ID rewarded thật, test-device/GAID, regression test, ghi commit migration.
Cổng 3: audit đúng release artifact sau migration, kết luận GO/HOLD, upload/publish do owner duyệt riêng.

### Điều kiện qua cổng 1
- Không còn bug P0/P1 mất dữ liệu/crash/khóa người dùng chưa xử lý hoặc chưa được owner chấp nhận cụ thể.
- Tính năng quan trọng đang dở phải hoàn thiện hoặc được owner loại khỏi phạm vi với lý do rõ.
- Kết quả mới: unit/lint, test phù hợp với fix, connected suite và smoke trên đúng Pixel; fail được phân loại bằng bằng chứng, không bằng nhãn 'flake' do rerun xanh.
- Owner duyệt riêng quyết định chuyển cổng 2. **Hiện tại: HOLD, chưa duyệt migration.**

## Cổng 2 — Owner migrate Ad SDK (MỞ từ 2026-12-08, chờ owner thực hiện)
- [x] Owner đã chấp thuận cổng 1 (2026-12-08).
- [ ] Chốt SDK version/contract, consent callback, load/show lifecycle, error/timeout, listener cleanup, entitlement và test-ad setup.
- [ ] Mọi thay đổi dependency/build/manifest/permission phải được duyệt trước.
- [ ] Có regression test và ghi rõ diff/commit migration.
- [ ] Không tái sử dụng kết quả audit cổng 1 làm kết quả kiểm chứng SDK mới.

## Cổng 3 — Audit để publish app (CHƯA BẮT ĐẦU)
- [ ] Audit trên commit sau migration, đúng release artifact đã build.
- [ ] Kiểm lỗi hồi quy, dữ liệu/upgrade/backup, UI, lifecycle, hiệu năng và tương thích.
- [ ] Kiểm privacy/consent/ads/entitlement theo SDK thực tế; những việc owner-only được ghi riêng, không tự thao tác console.
- [ ] Test release shrink, native libraries và signing identity; không in secrets, không thay signing/version tự ý.
- [ ] Kết luận cuối: GO / HOLD, chỉ rõ blocker và accepted risks; upload/publish là quyết định và thao tác được owner duyệt riêng.

## Đồng bộ

- Nguồn kế hoạch: `doc/task/RELEASE_GATES_2026-12-06.md` trong launcher.
- Memory có pointer và quy tắc ba cổng tại `com.mckimquyen.lenslauncher/claude-memory/` trong `royt93/myKeyStore/main`.
- Các kết quả audit sẽ cập nhật vào task/audit tương ứng, không biến memory thành một bản codebase/docs trùng lặp.
