# Audit độc lập trước publish (2026-12-14)

Phạm vi: code `dev` `b685d8a1` (versionCode 20261210, `2026.12.10`), SDK AdmobApplovinWrapper 1.8.5. Kết luận ban đầu: **HOLD**. Cập nhật 2026-12-14 (dev `ae5a24e0`): **GO có điều kiện**, xem mục "Audit độc lập trước build AAB" cuối file.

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
- ~~UMP cho EEA~~ ĐÃ CHỨNG MINH (2026-12-14, S24U devDebug, patch cục bộ đã hoàn nguyên): lần thử trước sai vì hash `D07E…` là của bản release ký; ANDROID_ID đổi theo chữ ký nên bản debug có hash UMP riêng (`07944946…BDDC`, lấy từ log `UserMessagingPlatform`). Với hash đúng + `umpDebugGeography="EEA"`: form đồng ý hiện (205 partner), `AdManager` giữ `provider init DEFERRED` cho tới khi người dùng chọn, không có request quảng cáo trong lúc form mở; sau khi chọn mới `AdManager.init`. Lỡ bấm Consent trên form thử nghiệm (test publisher), app đã gỡ. Bản release ký thật KHÔNG ép được sang EEA bằng cách này: SDK chỉ áp `umpDebugGeography` khi `isDebug` (`AdManager.umpDebugGeoForRequest`); đo trên release ký với patch tạm (hash `D07E…`), banner tải bình thường, không form, patch và APK đã xoá. Người dùng EEA thật dùng cùng đường UMP đã chứng minh trên debug; chưa đo bằng thiết bị đặt ở EEA thật.
- ~~Nguyên nhân lỗi test~~ `ResetDefaultsWidgetTest` (S24U, Android 17): gốc là test, không phải app. Hệ thống gán focus cho cửa sổ dialog (dumpsys: `mCurrentFocus` = dialog) và ảnh chụp thấy dialog vẽ đủ, nhưng Espresso chọn root activity (không có focus) và chờ 10 s rồi `RootViewWithoutFocusException` (5/8 lần đỏ). Đã sửa test đọc/bấm dialog qua cây accessibility của `uiAutomation`: 10/10 lần xanh (30 test). `ActHomeFocusLockLifecycleTest` (TECNO, 1 lần) vẫn chưa rõ.
- Merged manifest cuối: dựng lại `processProductionReleaseManifest` UP-TO-DATE, 21 quyền như bản 11/12 (không `QUERY_ALL_PACKAGES`, accessibility, vị trí nền, `foregroundServiceType`). `mapping.txt`, AAB: owner tự kiểm.

## Máy test

Mục 3 giải thích: nút Đồng ý mở trang Terms bằng trình duyệt ngoài theo thiết kế (`ActSettings.java:272-285`, `SettingsDialogCoordinator.kt:276-300`). Lưu ý: Hủy và đóng hộp cũng ghi `KEY_READ_POLICY=true`, nên hộp Terms không phải cổng bắt buộc; khoá theo `VERSION_CODE` nên bản mới sẽ hiện lại hộp cho người dùng cũ.

Khoá S24U `R5CX613VZBR` (2026-12-14, `--user 0`). Sau mọi lần đo: app chính đã gỡ, `font_scale` 1.08, launcher Samsung ở trước.

## Full suite A50s sau sửa UI (2026-12-14, SM-A507FN, Android 11)

`connectedDevDebugAndroidTest`: 1188 test, 31 lỗi (13 bỏ qua). Máy để animator/transition/window scale = 0.0 (`font_scale` 1.3).

- 28 lỗi biến mất khi đặt 3 scale về 1.0 và chạy lại đúng các lớp đó (`ActHomeTiltWidgetTest` ×5, `LensView*` ×21, `LensInertiaScreenshotSmokeTest`, `ThermalNormalRuleTest`). Nguyên nhân là môi trường máy, không phải code.
- 2 lỗi `NoClassDefFoundError: android.app.LocaleManager` (`DeviceStateGuardTest`, `AppLanguageSettingsIntegrationTest`): LocaleManager có từ API 33, A50s là Android 11. Chỉ chạy được trên máy API 33+.
- 1 lỗi `ActHomeT9KeypadLandscapeBehaviorTest.typingOnTheKeypadStaysInsideTheFrameBudgetOnThisDisplay`: median p90 đo 5 lần trên `118fe0e5` (trước sửa) = 36.3, 37.0, 48.1, 52.2, 49.3 ms; trên bản sửa = 43.1, 44.1, 54.3, 45.1, 44.1 ms. Ngưỡng 33.3 ms bị vượt ở cả hai bản, nên không phải hồi quy. Máy A50s chậm, không phải bug app.
- Sau đo, 3 scale đã trả về 0.0, `font_scale` 1.3, app và APK test gỡ khỏi máy.

Lỗi mới tìm ra qua font 200%: nút VIP và ô nhập mã bị cắt chữ (chiều cao cố định 48/56/64dp, hint "Enter VIP code" cần 594px chỉ có 391px). Đã sửa bằng `wrap_content` + `minHeight` và xếp nút Activate xuống dưới khi font ≥ 1.5 (`AppRowFontScalePolicy`). Test: `ActVipManagementFontScaleWidgetTest` 2/2, đỏ trên bản cũ.

## Audit độc lập trước build AAB (2026-12-14, dev `e00a100c`)

Kết luận: GO có điều kiện. Chưa có lỗi làm crash.

- Phiên bản phát hành là `2026.12.15` (`versionCode 20261215`). Commit `e00a100c` có message ghi nhầm `2026.12.14`, nhưng nội dung build.gradle là 20261215. Không viết lại lịch sử đã push.
- Release ký (cert SHA-256 `dac2ea69…43dbff`, trùng bản đã audit), cài lên A50s: Lens, Settings, VIP mở bình thường khi tắt mạng, không crash, không `FATAL EXCEPTION`/`NoSuchMethod`. R8 `minifyProductionReleaseWithR8` exit 0. Manifest release vẫn 21 quyền, `usesCleartextTraffic=false`, không `debuggable`.
- Rủi ro mở 1, consent offline: `SettingsAdVipDelegate.checkShowAd` gửi 1 request consent rồi chốt `consentAsked=true`. Comment trong code nói SDK tự thử lại sau request lỗi, chưa chứng minh được. Người dùng EEA mở app lúc offline lần đầu có thể không thấy form trong phiên đó; `isConsentResolved=true` đã được đặt trước nên banner vẫn có thể tải. Chưa đo trên thiết bị đặt ở EEA thật. Owner chấp nhận ghi nhận, chưa sửa.
- Rủi ro mở 2, `ActVipManagement`: huỷ activity khi confetti đang chạy làm `onAnimationEnd` gọi `startAnimators()` lại. Chỉ xảy ra khi đổi giao diện, ngôn ngữ hoặc font trong 1 giây confetti. Đã sửa ở `ae5a24e0`: gỡ listener trước khi cancel animator trong `onDestroy`. Test `ActVipManagementAnimatorLeakWidgetTest` (`scenario.recreate()` giữa confetti, assert `pulseAnimator`/`shimmerAnimator` null trên activity cũ).
- Thấp: `VipKeysTest` cần `app.properties` riêng nên máy không có file đó sẽ chạy với mã rỗng; không ảnh hưởng bản phát hành.
- Ghi nhận: nút "Watch ad" đổi từ xanh lá sang `colorPrimary` là chủ ý. `bg_vip_button_green.xml` không còn tham chiếu.
- Chưa làm: full suite trên S24U sau 4 commit UI; A50s rớt khỏi adb giữa chừng (nghi cáp/sạc), Gradle không ghim serial nên đã thử cài nhầm lên Pixel `2B051FDH3006MU` và bị từ chối do chữ ký khác, không có thay đổi nào trên máy đó.

## Rà soát code độc lập lần 2 (2026-12-19, dev `6211ccbb`, đọc code, không chạy máy)

Một agent đọc độc lập; mỗi phát hiện đã đối chiếu lại với code hiện tại.

- Mới, thấp, ĐÃ SỬA ở `8fd09c8b`: `ActHome` exported nhận `EXTRA_AUTO_EXPORT_LENS` từ app khác và mở share sheet ảnh Polaroid. Giờ chỉ cờ bền do `FrmLens` ghi mới kích hoạt (`ActHome.consumeAutoExportExtra`). Test `autoExportExtraFromAnotherAppDoesNotTriggerAnExport` đỏ trên code cũ (expected 0, was 1), xanh sau sửa; 4 lớp liên quan 17/17 xanh trên S24U.
- Bác bỏ: hằng khoá AppLovin cứng ở `RApplication.java:232` (không còn trong source; khoá đi qua `BuildConfig`). `allowBackup` thiếu luật loại trừ (manifest có `dataExtractionRules` và `fullBackupContent`, `BackupRulesTest` phủ).
- Đã biết, owner chấp nhận: ads trước consent ngoài EEA, VIP-001 (mã VIP nằm client), khoá ký trong lịch sử (SEC-001), `BadgeCountReceiver` không xác thực người gửi.
- Tin cậy thấp: cửa sổ bật/tắt `ActFakeLauncher` quanh `startActivity` (`UtilLauncher.kt:82-98`); chưa tái hiện, chỉ ảnh hưởng hộp chọn launcher.
- Test: không có `@Ignore`/`@Disabled` trong `app/src/test` và `app/src/androidTest`.

## Smoke release 2026.12.19 trên S24U (2026-12-19, dev `13a4b90c`)

Release ký cert `dac2ea69…43dbff`, `versionCode 20261219`, không debuggable, `--user 0`, `ANDROID_SERIAL` ghim. Không crash, không `FATAL EXCEPTION`/`NoSuchMethodError` ở cả hai lượt.

- Offline (Wi-Fi/data tắt): `ActSettings`, hộp Terms, chọn ngôn ngữ, `ActVipManagement` mở bình thường. `ActHome` hiện lưới icon và ô tìm kiếm; vuốt chéo không crash.
- Fix `8fd09c8b` trên bản release: gửi `am start` kèm `EXTRA_AUTO_EXPORT_LENS=true` từ shell vào `ActHome` đang chạy, không hiện share sheet.
- Có mạng (`pm clear`, Wi-Fi bật, `ActSettings`): hộp Terms hiện, không có quảng cáo che UI trong ảnh chụp. Log in lại gợi ý `setTestDeviceIds(["D07E…"])` như mục 2 ở trên. Dừng app ngay sau ảnh chụp đầu, không đo banner/interstitial; chưa kiểm nhãn "test ad" lần này.
- Không đo: `ActHome` có mạng, consent offline EEA, luồng sau khi bấm Đồng ý.
- Máy sau đo: gỡ app, Wi-Fi bật, data tắt, `font_scale` 1.08. Đo trong lúc `com.royt93.coloring.uitest` của dự án khác chạy nền, không chạm vào nó.

Bổ sung smoke có mạng (2026-12-19, S24U, release ký, cài mới): sau khi chọn ngôn ngữ hiện quảng cáo toàn màn hình `AdActivity` (video rồi màn cài app), cả hai đều có nhãn "Quảng cáo thử nghiệm", kiểu "Tiếp tục đến ứng dụng"; đóng bằng nút đó, không bấm vào quảng cáo. Banner dưới `ActSettings` cũng mang nhãn "Quảng cáo thử nghiệm". Không crash. Một share sheet ảnh lens bật lên do lần chạm của tôi trúng nút "Chia sẻ ảnh lens" (luồng `FrmLens` bình thường), không phải lỗi app. Máy khôi phục: gỡ app, Wi-Fi bật, data tắt, `font_scale` 1.08.

## Consent offline cho người dùng EEA (2026-12-19, Pixel `2B051FDH3006MU`, devDebug, patch tạm hoàn nguyên)

Dùng `umpDebugGeography="EEA"` với hash UMP riêng của Pixel. Cài mới (`pm clear`), tắt Wi-Fi và dữ liệu, mở `ActSettings`, rồi bật mạng lại KHÔNG khởi động lại app.

- Offline: `provider init DEFERRED`, `consent info error (code=2)`, `canRequestAds=false`. Không quảng cáo, không crash.
- Bật mạng lại: consent chạy lại ngay trong cùng phiên, form đồng ý UMP "Publisher Test Ads" hiện (Do not consent / Consent / Manage options). Chụp ở +8 s và +24 s vẫn là form.
- Trước khi chọn: 0 request quảng cáo trong log.
- Không bấm Consent. Kết luận: rủi ro "consent offline EEA" đã đóng ở mức bản debug; bản release dùng cùng đường mã (`onResume` chạy lại consent khi có mạng, commit 470b803e). Chưa đo bằng thiết bị đặt ở EEA thật.
- Máy sau đo: gỡ app, Wi-Fi bật, `font_scale` 1.0, chỉ còn `bemytester`.
- Còn tồn dư: TECNO KJ7 vẫn có app debug với patch EEA tạm (adb rớt lúc đo), cần gỡ khi cắm lại.
