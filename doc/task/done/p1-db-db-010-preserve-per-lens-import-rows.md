# DB-010 — Import/rollback làm mất cấu hình app theo từng lens

| Field | Value |
|---|---|
| Type | fix — đã có test Room đỏ |
| Status | done — đã commit trên `dev` (`26264418`, `411ab45d`, `4fadb834`); connected suite 1170 OK/0 lỗi trên Pixel; owner duyệt rời cổng 1 ngày 2026-12-08 |
| Priority | P1 |
| Evidence | Room + import coordinator thật: đối chứng một lens xanh, test hai lens đỏ vì mất hàng work |
| Risk | Mất favorite/folder/order/visibility theo lens |
| Dependencies | Owner duyệt test tái hiện và bản sửa |

## Nguyên nhân từ source

- `AppPersistent.kt:26-28`: hàng độc lập theo khóa duy nhất `(LENS_ID, IDENTIFIER)`.
- `LensWorkspaceDao.kt:107`: `oldRows.groupBy { it.identifier }.mapValues { (_, rows) -> rows.first() }` gom các hàng của cùng app ở nhiều lens thành một hàng.
- `LensWorkspaceDao.kt:117-125`: danh sách app đang cài nhưng vắng khỏi backup lấy từ map đã gom, nên chỉ giữ một cấu hình thay vì từng lens.
- `LensWorkspaceDao.kt:108,118`: `importedIds` chỉ xét app, không xét lens. App được import vào một lens sẽ khiến hàng cũ ở lens khác không còn được bảo toàn theo đường này.
- `WorkspaceBackupRoomStore.kt:107-109`: rollback cũng gọi cùng `replaceWorkspace(previous.lenses, previous.rows)`. Các hàng phát sinh sau snapshot có thể bị giữ thêm vì hàm này có semantics import/preserve, không phải phục hồi chính xác snapshot. Đây là rủi ro phụ cần test riêng, chưa khẳng định đã gặp.

## Tình huống rõ nhất

Trước import, app X đang cài có hai hàng:

| Lens | App | Favorite | Folder |
|---|---|---|---|
| default | X | true | Personal |
| work | X | false | Work |

Backup giữ cả `default` và `work` nhưng không có X (ví dụ lấy trước khi cài X). Quy tắc S2 yêu cầu giữ cấu hình app hiện tại. Đường gom `identifier` chỉ giữ hàng đầu tiên của X; hàng còn lại bị xóa khi `replaceWorkspaceLayout` thay toàn bộ bảng. Truy vấn `getAllRows()` không có `ORDER BY`, nên không nên dựa vào lens nào được giữ.

## Bằng chứng hiện có

Audit `f2e384df`, 2026-12-06:
- Đọc trực tiếp khóa Room, đường gọi import và cách xây `restoredRows`.
- Mô hình Python/SQLite với hai hàng cùng identifier khác lens, mô phỏng phép gom hiện tại: trước 2 hàng, sau 1 hàng.
- Test S2 hiện có `WorkspaceBackupImportIntegrationTest#anInstalledAppAbsentFromTheBackupStaysVisibleAndAnUninstalledOneIsParked` chỉ dùng một lens; không chứng minh case đa lens.
- Chưa sửa code sản phẩm. Đã chạy trên Pixel với Room và import coordinator thật: đối chứng một lens xanh; test đa lens đỏ, lens work mất hàng app. Chi tiết: `doc/task/evidence/db-010-pixel-2026-12-06.txt`. Chưa ghi nhận trên dữ liệu người dùng thực tế.
- Owner đã duyệt bước tái hiện ngày 2026-12-06. Test `anInstalledAppAbsentFromTheBackupKeepsItsOrganizationInEveryRetainedLens` kiểm fixture đủ hai cấu hình độc lập, import backup giữ hai lens nhưng thiếu app, rồi so toàn bộ hai hàng (bỏ ID tự tăng).
- `assembleDevDebug assembleDevDebugAndroidTest lintDevDebug`: exit 0; lint 0 errors/16 warnings.
- Pixel: sau khi owner xác nhận máy rảnh, đã sao lưu trạng thái hiện tại, chạy hai test, rồi khôi phục. Main app vắng như ban đầu; APK test khớp SHA `a48a5efd...`; cài đặt hệ thống không đổi; không thêm/xóa package.
- Hai test biên chạy trên Pixel, cả hai ĐỎ: rollback giữ lại hàng chỉ do import thất bại tạo ra; khi lens `work` bị xóa, hàng app của `work` ghi đè hàng của `default` (do `first()`). Bằng chứng trong file evidence. Case "app có trong backup ở một lens" vẫn cần quyết định semantics của owner.

## Phân loại fail connected suite (2026-12-06, chưa sửa)

- Full suite sau sửa: 1168 test, 35 fail, 14 skip; lượt chọn riêng cùng 35 phương thức trên APK chưa sửa và đã sửa đều 32 pass/3 fail.
- `LensPagerAdapterLockWidgetTest` hai test: log trên cả hai APK có nguyên nhân sâu nhất `Can't create handler inside thread ... Looper.prepare()` ở `LensView.init` (`LensView.kt:1610`, `LensView.kt:1101`). Test gọi `onCreateViewHolder` trực tiếp trong thread instrumentation (`LensPagerAdapterLockWidgetTest.kt:28`, `:46`). Đây là bằng chứng vấn đề dựng view sai thread trong test, chưa chứng minh product bug.
- `SearchResultAdapterWidgetTest#searchResultMenuResourceHasExactlyTheExpectedActions`: `menu_search_result.xml` hiện có `menuItemMoveToLens` (`android:visible="false"`, FISH-038) giữa `menuItemRemoveFromLens` và uninstall; test chờ 8 item nhưng thực tế 9. Danh sách mong đợi lỗi thời; chưa sửa.
- 32 lỗi chuyển động/haptic/tilt/pinch chưa phân loại. `LensPhysicsPolicy.shouldReduceLensMotion` phụ thuộc animator scale, Battery Saver và thermal status >= moderate; lượt chạy trước không ghi các giá trị này theo thời gian. Đang chạy full suite trên APK chưa sửa với ghi nhận môi trường mỗi 10 giây. Không gọi flake khi chưa có chuỗi nguyên nhân.

## Plan sửa tối thiểu nếu owner duyệt

1. Thêm test vào `app/src/androidTest/java/com/mckimquyen/util/WorkspaceBackupImportIntegrationTest.kt`: hai hàng X ở hai lens còn tồn tại, backup không có X, snapshot installed có X. Assert đủ hai hàng và nguyên favorite/folder/order/visibility sau import; chạy đỏ trên code hiện tại.
2. Thêm case import X ở một lens: khóa rõ bằng test cách xử lý hàng ở lens khác trước khi code. Nếu semantics replace toàn workspace xung đột với keep-installed S2 thì hỏi owner, không tự quyết.
3. Tách dữ liệu thống kê toàn cục theo identifier khỏi dữ liệu bố cục theo cặp lens–identifier. Chỉ đổi đoạn ghép `restoredRows`, không nâng schema hoặc thêm dependency.
4. Khi lens bị xóa và nhiều hàng X phải remap về default: định nghĩa collision rule, ưu tiên hàng default/import được quy định; không dựa thứ tự SQL. Test ràng buộc unique không bị vi phạm.
5. Test rollback: snapshot đa lens phục hồi đúng toàn bộ hàng; không âm thầm giữ thêm dữ liệu của lần import thất bại. Chỉ sửa thêm rollback nếu test đỏ chứng minh vấn đề đó.
6. Host full unit + lint; targeted Room/integration; connected regression và release smoke trên Pixel khóa, có bảo vệ baseline. Sau đó audit lại trước khi xét cổng 1 đạt.

## Điều kiện hoàn thành

- [x] Case mất hàng tái hiện bằng test Room đỏ trước sửa.
- [x] Test xanh với cấu hình riêng từng lens (lớp integration 25/25 trên Pixel, host 1889/0).
- [x] Remap collision và rollback có test đỏ trên Pixel (chưa sửa; cần xanh sau sửa).
- [ ] Không có fail chưa phân loại trong bộ kiểm tra phù hợp.
- [ ] Owner duyệt kết quả cổng 1 trước migration SDK.


## Follow-up 2026-12-08 — imported-row parking collision

A second confirmed import failure: an uninstalled app row retained in `work` is parked to `default` while the backup already imports the same `(default, identifier)`, violating the unique key. Fixed by applying dedupe to the full restored row list, with imported rows first, preserving the backup as winner. DAO and coordinator integration regressions added. Pixel 64/64 relevant tests pass; full host 1891/0 and lint 0 errors. See `doc/task/evidence/db-010-pixel-2026-12-08.txt`.
