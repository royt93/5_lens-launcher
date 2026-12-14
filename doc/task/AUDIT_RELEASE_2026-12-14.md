# Audit độc lập trước publish (2026-12-14)

Phạm vi: code `dev` `b685d8a1` (versionCode 20261210, `2026.12.10`), SDK AdmobApplovinWrapper 1.8.5. Kết luận: **HOLD**.

## Đã có bằng chứng

- Room v14: chuỗi migration 1→14 đủ, `app/schemas/.../14.json` đã commit, không có `fallbackToDestructiveMigration` (`AppDatabase.kt:10,36,59-181`).
- Backup: `backup_rules.xml` và `data_extraction_rules.xml` cùng loại trừ 5 file prefs (`vip_screen_prefs`, `loitp_admob`, `app_search_history`, `app_preferences`, `lens_access_prefs`).
- Manifest: không có `QUERY_ALL_PACKAGES`, `usesCleartextTraffic=false`, quyền khớp code (CAMERA, vị trí, READ_CONTACTS, REQUEST_DELETE_PACKAGES).
- Release: R8 bật, ký bắt buộc, không có keystore/secret bị track (`scripts/check-secrets.sh` pass).
- VIP cũ: qua SDK 1.8.5 giữ được, 5 test JVM (`VipLegacyEntitlementTest`). Đổi `VIP_KEY_SECRET` sẽ mất VIP đã ký (VIP-001, owner đã từ chối xoay khoá).
- Test: host 1931/0 lỗi, lint 0 lỗi. Connected TECNO 1187/1 lỗi, S24U 1187/2 lỗi; các lỗi không tái hiện ổn định, không thấy bug app (xem `GATE3_RELEASE_PLAN_2026-12-10.md`).

## Phát hiện

1. Ngoài EEA, AdMob khởi tạo, lấy GAID và request banner trước khi người dùng bấm Đồng ý Terms. Đo trên S24U cả debug và release ký `a584ebc6…c689`; hộp Terms vẫn hiện sau 40 giây. SDK chỉ chờ UMP (`canRequestAds=true`), không chờ Terms của app. **Owner quyết định chấp nhận hiện trạng (2026-12-14).**
2. Test-device trên S24U: nhất quán với trí nhớ của owner. Release ký trên S24U: banner và quảng cáo toàn màn hình đều mang nhãn "Quảng cáo thử nghiệm" (nhãn Google chỉ gắn cho request test). Log SDK vẫn in gợi ý `setTestDeviceIds(["D07E…"])` và hash đó không có trong `ADMOB_TEST_DEVICE_IDS`, nhưng SDK 1.8.5 tự gộp danh sách hash cứng (`doc/AD_PROMPT_AOS.MD:221`). Kết luận: không phát sinh lượt hiển thị thật; không cần đổi cấu hình.
3. Luồng cài mới trên release ký, S24U (2026-12-14 11:50-11:51): bấm Đồng ý Terms thì app mở trang Terms trên Chrome, quay lại app hiện bảng chọn ngôn ngữ; chọn ngôn ngữ xong sau ~3 giây hiện quảng cáo toàn màn hình `AdActivity` (kiểu "Tiếp tục đến ứng dụng", gần giống App Open). Dừng đo ở đây theo quy tắc quảng cáo.
4. `ActSettings.setCurrentActivity` không xoá khi huỷ. Bytecode SDK cho thấy `currentActivity` là `WeakReference`, không phải leak mạnh.
5. `ActFakeLauncher`, `BadgeCountReceiver` exported theo thiết kế; chưa kiểm cuộc gọi bật/tắt.
6. `VIP_KEY_SECRET` trùng mã VIP 30 ngày nằm trong `BuildConfig`: ai biết mã đều biết khoá ký. Đã ghi nhận, VIP-001 declined.

## Chưa chứng minh (lý do HOLD)

- Nâng cấp thật từ bản live qua Play: giữ dữ liệu, VIP, không crash. **Owner bỏ qua mục này (2026-12-14), tự chịu rủi ro.**
- UMP cho người dùng EEA. Thử tạm với `umpDebugGeography = "EEA"` + hash `D07E…` trên S24U devDebug (patch cục bộ, đã hoàn nguyên, không commit): vẫn `consent canRequestAds=true` sau ~1 giây, không có form. KHÔNG kết luận được: hash ad có thể khác hash UMP, geography debug chưa chắc áp dụng. Luồng sau Đồng ý ngoài EEA đã đo (mục 3).
- Nguyên nhân 3 lỗi test connected thấy một lần (`ActHomeFocusLockLifecycleTest` trên TECNO, `ResetDefaultsWidgetTest` trên S24U).
- Merged manifest cuối cùng (quyền do SDK con thêm), `mapping.txt`, AAB: owner tự kiểm.

## Máy test

Mục 3 giải thích: nút Đồng ý mở trang Terms bằng trình duyệt ngoài theo thiết kế (`ActSettings.java:272-285`, `SettingsDialogCoordinator.kt:276-300`). Lưu ý: Hủy và đóng hộp cũng ghi `KEY_READ_POLICY=true`, nên hộp Terms không phải cổng bắt buộc; khoá theo `VERSION_CODE` nên bản mới sẽ hiện lại hộp cho người dùng cũ.

Khoá S24U `R5CX613VZBR` (2026-12-14, `--user 0`). Sau mọi lần đo: app chính đã gỡ, `font_scale` 1.08, launcher Samsung ở trước.
