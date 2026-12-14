# Gate 3 — checklist phát hành

Cập nhật 2026-12-11. **HOLD** cho tới khi owner hoàn tất các mục ngoài code và duyệt diff. Code blocker phục hồi mạng đã đóng. Chưa upload/publish; chưa commit thay đổi mới.

## Bằng chứng đã có

- [x] Version hiện tại: `2026.12.10` / `20261210`; không tự tăng thêm theo ngày.
- [x] HEAD đã commit: `604ff997`; thay đổi sau đó hiện chưa commit.
- [x] Host test mới nhất: 1925 tests, 0 failures, 0 errors, 0 skipped.
- [x] Lint mới nhất: 0 errors, 0 fatal, 17 warnings.
- [x] Full instrumentation trên TECNO sau bản sửa mạng và App Open, build debug: Gradle báo 1195 tests, 0 failed, 9 skipped, 32m8s. Không gọi các test skip là pass.
- [x] Host: 1926 tests, 0 failures. Một test hợp đồng profile từng fail vì 27 rule startup chưa có trong baseline; đã gộp và chạy lại. Lint 0 errors.
- [x] Release build sau khi thay profile: `assembleProductionRelease` thành công. Profile thay đổi dữ liệu tối ưu biên dịch, không thay source runtime.
- [x] Các smoke trước đã có log test-device trên release; chủ app xác nhận banner và App Open có nhãn Test Ad. Interstitial có AdActivity; rewarded từng cấp 3 ngày VIP. Không suy rộng thành mọi định dạng đều đã được nhìn thấy nhãn trên artifact cuối.
- [x] Baseline profile sinh trực tiếp bằng instrumentation trên TECNO KJ7 `115333744A005844`, không dùng Gradle connected task có thể chạy nhiều máy.
- [x] Profile baseline: 8910 rules (1237 app, 172 wrapper). Startup: 8681 rules (1259 app, 0 wrapper/AdMob/AppLovin theo bộ lọc). Cả hai lượt generator báo `OK (1 test)`; không có ad request trong log profiling.
- [ ] Chưa đo lợi ích tốc độ của profile mới. Không tuyên bố nhanh hơn.
- [x] Smoke UI release sau khi thay profile (2026-12-11): app mở, chọn ngôn ngữ, banner Test Ad, About mở sau interstitial. Dữ liệu app trên TECNO đã xoá theo duyệt của owner để cài debug rồi cài lại release.
- [x] Đã gỡ `com.mckimquyen.baselineprofile` khỏi TECNO. TECNO chạy lại release `a584ebc6…c689` (đã xác minh SHA, version `2026.12.10`, không debuggable), chưa mở app.

## Lỗi phục hồi mạng — đã sửa, đã kiểm trên máy

- [x] Nguyên nhân (source SDK tag `1.8.5`): app bỏ qua request consent đầu tiên khi offline; SDK chỉ tự retry sau một request đã lỗi (`ConsentBridge.needsRetry()` mặc định false).
- [x] Sửa: offline vẫn đóng overlay ngay nhưng vẫn gửi request consent đầu tiên, giống example. Bỏ cơ chế retry theo `onResume` thêm trước đó.
- [x] Test viết trước và thấy đỏ; hai mutation (bỏ request offline, bỏ ActSettings khỏi danh sách loại App Open) đều bị test bắt.
- [x] Trước sửa: cùng PID, cùng `ActSettings`, mạng validated từ giây 5, hơn 120 giây vẫn 0 ad request (`evidence/ad-migration-same-activity-network-2026-12-11.json`).
- [x] Sau sửa trên signed release: cùng PID `16390`, cùng `ActSettings`, 3 request ở giây 5, 5 request ở cuối, tất cả test-device, 0 cảnh báo, 0 crash (`evidence/ad-migration-same-activity-network-AFTER-FIX-2026-12-11.json`).
- [x] Mạng TECNO khôi phục đúng ban đầu.

## Artifact chốt và bằng chứng ad cuối (2026-12-11)

- [x] Release ký dựng lại từ commit sạch `a2b65db7`: version `2026.12.10` / `20261210`, chứng chỉ `DA:C2:EA:69…DB:FF`, chỉ publisher `3004713799155145`, đóng gói `baseline.prof` và `baseline.profm`.
- [x] SHA-256 của APK: `a584ebc62cff92dd54ebeb7569a519ed0141de046edc396129f66f76b508c689`. Đã cài lên TECNO, chưa mở app.
- [x] `origin/dev` = `a2b65db7` (đã push, fast-forward, 10 commit).
- [x] Rewarded trên release cuối: ad hiện, báo VIP 3 ngày, đã thu hồi. 0 cảnh báo thiết bị lạ, 0 crash.
- [x] Quay lại từ nền 3 lần trên release và debug: không thấy cửa sổ ad toàn màn hình.
- [x] App Open khi quay lại từ nền: không hiện là ĐÚNG THEO CẤU HÌNH. `AdSdkInitializer.appOpenExcludedActivities()` loại `ActSettings`; SDK 1.8.5 còn bỏ resume đầu của process, nền dưới 5 giây và vượt cap (`AdSafetyConfig.canShowAppOpenOnResume`). Bằng chứng là đọc source tag, chưa có log quyết định trên máy.
- [x] Interstitial bằng nút About: CHẠY trên release ký (SHA `a584ebc6…c689`), process thật (`am start` + `input tap`), TECNO KJ7, test-device. `AdActivity` hiện từ giây 2 sau khi bấm, đóng xong thì `ActAbout` mở. Probe instrumentation trước đó không thấy ad vì `RApplication` đặt `startSdk=false` dưới test runner, không phải SDK chặn.
- [x] Một ad toàn màn hình xuất hiện sau khi chọn ngôn ngữ lần đầu trên release: là ad thật của SDK, chưa phân biệt interstitial hay App Open (release không có tag log SDK). Không phải lỗi chặn.
- [x] Ad sau chọn ngôn ngữ: tái hiện trên debug sau khi xoá dữ liệu, đóng bằng BACK. Khớp App Open của luồng splash lần đầu (`AdSdkInitializer.kt:27`, `SettingsAdVipDelegate.kt:39`), chỉ ở cold start đầu. Suy từ code; log SDK không có dòng quyết định và bộ đếm request báo 0 dù ad hiện (nguyên nhân: xem mục "Bộ đếm request" bên dưới). Lần debug đầu tiên không hiện ad, nên ad có điều kiện.

## Điều kiện phát hành chưa có bằng chứng

- [x] Audit APK ký cuối (2026-12-11, SHA `a584ebc6…c689`, chỉ APK, chưa có AAB): `apksigner verify` OK (chỉ scheme v2, minSdk 25 nên đủ; không có v3 nên chưa xoay khoá được), cert SHA-256 `dac2ea69…43dbff`; version `2026.12.10`/`20261210`, target/compile 37.
  - Dex không chứa pub mẫu Google `3940256099942544`, có pub owner `3004713799155145`; 35 token hex 32 ký tự (hash test-device, đúng chủ ý; không in ra).
  - R8: dex có 0 lệnh gọi `android.util.Log` (quy tắc `assumenosideeffects` hoạt động); `mapping.txt` có sẵn để upload Play.
  - Manifest: `usesCleartextTraffic=false`, `allowBackup=true` kèm `fullBackupContent` + `dataExtractionRules`; attribution tag `ads`; `AdActivity`, `OutOfContextTestingActivity` không export.
  - Export có chủ ý: `ActHome`, `ActSettings`, `ActFakeLauncher` (launcher), `BadgeCountReceiver` (action `BADGE_COUNT_UPDATE`, chưa kiểm sender), `ProfileInstallReceiver`, `SystemJobService`, `DiagnosticsReceiver` (thư viện AndroidX).
  - AppLovin kéo vào ~20 activity Max debugger; không thuộc app, cần owner chốt có giữ AppLovin trong bản này không.
  - Quyền do app khai báo, đều có code dùng: CAMERA (đèn pin), ACCESS_FINE/COARSE_LOCATION (đọc SSID wifi), READ_CONTACTS (tìm liên hệ), REQUEST_DELETE_PACKAGES (`ACTION_DELETE` gỡ app). Quyền SDK: AD_ID, ACCESS_ADSERVICES_*, WAKE_LOCK, FOREGROUND_SERVICE, USE_BIOMETRIC/FINGERPRINT, CHECK_LICENSE. Cần owner khai báo trên Play Console.
- [ ] Play Console/Data Safety, privacy policy, developer website `app-ads.txt`: cần bằng chứng phù hợp SDK và publisher hiện tại. Owner đã báo UMP messages published; chưa đối chiếu dashboard.
- [ ] Đánh giá mục đích/quyền CAMERA, ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION, READ_CONTACTS và REQUEST_DELETE_PACKAGES; không tự sửa manifest.
- [ ] Nâng cấp từ APK Play đã phát hành với đúng chữ ký. Hiện chưa có artifact đó.
- [x] VIP user cũ: đọc bytecode SDK 1.8.5 và test JVM `VipLegacyEntitlementTest` (5 test, commit `45e78d7f`): prefs `loitp_admob` / `keyVipByKeyUntil` không chữ ký vẫn được đọc rồi ký lại; sửa tay sau khi ký bị từ chối. Chưa chứng minh trên máy thật qua Play, test nâng cấp internal vẫn cần.
- [ ] Các máy README chưa đo hash theo signing certificate launcher: chỉ đo khi owner cắm và cho phép đúng serial. Không coi hash app khác là bằng chứng bao phủ launcher.

## Những kết luận trước phải sửa

- Ngày cập nhật và release notes trên Play không chứng minh commit hoặc versionCode của binary đang phát hành. Chưa có APK/AAB live nên không kết luận chắc bản live không đăng ký test-device.
- Test gọi `setConfig()` rồi `setTestDeviceIds()` chứng minh provider nhận danh sách hash; không chứng minh `initialize()` hoặc consent hoàn tất.
- Phép thử offline trước có Home/resume chỉ chứng minh phục hồi sau resume, không chứng minh mạng về tự phục hồi khi giữ nguyên Activity.
- Không xác định được nguyên nhân một lần rewarded báo Failed; không gán nhãn no-fill khi không có mã lỗi.

## Trình tự còn lại

1. Owner duyệt hướng sửa phục hồi mạng và chính sách App Open sau khi đối chiếu source.
2. Sửa tối thiểu, test tái hiện và hồi quy; không commit/push nếu chưa được yêu cầu.
3. Chạy lại full suite và signed release smoke trên TECNO; kiểm thực tế từng định dạng, fail/interrupt/reward và mạng.
4. Owner kiểm các cấu hình ngoài code và duyệt các giới hạn còn thiếu.
5. Chỉ kết luận GO sau khi đóng blocker; upload/publish là quyết định riêng.

## Verdict 2026-12-11: HOLD

Không còn blocker code đã biết. Interstitial, App Open, banner, rewarded và phục hồi mạng đều có bằng chứng trên release ký. HOLD vì các mục ngoài code dưới đây chưa có bằng chứng.

- [ ] Owner đối chiếu Play Console: Data Safety, khai báo quyền CAMERA/vị trí/READ_CONTACTS/REQUEST_DELETE_PACKAGES, UMP, `app-ads.txt` đúng publisher `3004713799155145`.
- [x] AppLovin: owner XÁC NHẬN GIỮ (2026-12-13). `applovin-sdk:13.6.3` là dependency con của `AdmobApplovinWrapper:1.8.5`, app không khai báo trực tiếp; `AdSdkInitializer.kt:63-67` chỉ truyền 5 ID; production dùng AdMob, AppLovin là nhà cung cấp dự phòng. Manifest vẫn có ~20 activity Max debugger. Bỏ AppLovin = đổi wrapper/dependency (R20) và làm mất hiệu lực APK đã audit. Cần khai báo trong Data Safety. Về sau: hỏi tác giả wrapper có bản chỉ AdMob không.
- [ ] Có AAB ký để audit riêng (hiện chỉ có APK) và upload `mapping.txt`. Owner tự build AAB, bỏ qua mục này với assistant (2026-12-13): owner tự chịu kiểm AAB và mapping.txt.
- [x] Nâng cấp từ APK Play đã phát bằng đúng chữ ký: owner BỎ QUA mục này (2026-12-14), tự chịu rủi ro mất dữ liệu/VIP khi cập nhật từ bản live; chưa chạy thật. Không nhắc lại.
- [x] VIP legacy: owner QUYẾT ĐỊNH GIỮ quyền cho VIP cũ (2026-12-13). Xác minh bằng source/test JVM xong (xem mục VIP user cũ). Rủi ro: `VIP_KEY_SECRET` trùng mã VIP 30 ngày, đổi khoá làm mất VIP đã ký (test `changingSecretAfterResigningDropsVip`); VIP-001 owner đã declined, không mở lại.
- [ ] Hash test-device các máy README khác, chỉ đo khi owner cắm máy.
- [x] Baseline profile: owner BỎ ĐO (2026-12-13) để giữ dữ liệu app trên TECNO. Không tuyên bố nhanh hơn; không chặn release.

## Bộ đếm request báo 0 (2026-12-13) — ĐÃ ĐO LẠI

- Nguyên nhân: bộ đếm chỉ đếm log từ lần `logcat -c` gần nhất, mà `logcat -c` trước đó chạy SAU khi app đã gửi request.
- Đo lại trên TECNO, debug, cài mới, luồng lần đầu, KHÔNG xoá log sau relaunch: 4 dòng `request sent test device` lúc 15:06.595, 15:07.032, 15:07.111, 15:11.119; `AdActivity` của app bắt đầu lúc 15:14.004. Request đến trước ad, ad hiện ~3 giây sau khi chọn English.
- Kết luận: bộ đếm không lỗi, 0 là do thứ tự xoá log. Không có request ngoài test-device, không cảnh báo thiết bị lạ.
- Log gốc 1,6 MB giữ ngoài repo (`~/lens_counter_run.log`, có thông tin máy), tài liệu chỉ trích các dòng cần.
- Lưu ý: lúc đo, máy TECNO có game `com.vtcmobile.ghost` đang chạy nền (dumpsys liệt kê cả cửa sổ của nó). Cửa sổ ad xác nhận thuộc `com.mckimquyen.lenslauncher`, chỉ một display.
- Loại ad vẫn suy từ code (App Open của splash lần đầu): log debug không có dòng quyết định của SDK.
- TECNO đã cài lại release `a584ebc6…c689`, version `2026.12.10`, chưa mở app.

## Full connected suite trên TECNO (2026-12-13)

- Code `dev` `8c65fcb4` (trước khi xoá `Context.sendEmail`), devDebug + androidTest, TECNO KJ7 `115333744A005844`: 1186 test, 1175 pass, 9 bỏ qua, 2 lỗi, 32 phút.
- Lỗi 1: `AccessibilityFontScaleWidgetTest` `expected 2.0 but was 1.15` (font_scale của máy là 1.15).
- Lỗi 2: `RecentDotsFrameBudgetSmokeTest` positive control thấy `[3, 3, 0, 3]`, một lượt đo không vẽ chấm nào.
- Chạy riêng hai class này: pass. Nguyên nhân lỗi trong full suite CHƯA chứng minh, không gọi là flake.
- Bản release ký `a584ebc6…c689` đã cài lại trên TECNO, `versionCode=20261210`. Dữ liệu app trên TECNO đã xoá theo duyệt của owner.
- Sau suite: xoá `Context.sendEmail` (`9a8eb19f`), host 1931 test/0 lỗi, lint 0 lỗi/17 cảnh báo (thêm `R.array.support_emails` không dùng).

## Thứ tự consent trong SDK 1.8.5 (2026-12-13, đọc bytecode, chưa chạy thật)

- `AdManager.initialize` có trạng thái `ProviderInitState.WAITING_FOR_CONSENT`; log SDK ghi "provider init DEFERRED — chờ consent decision", không có ad nào cho tới khi có quyết định.
- `AdManager.loadInterstitial` bỏ qua khi consent chưa cho phép (UMP), kèm bỏ qua khi VIP.
- ĐÍNH CHÍNH 2026-12-14: kết luận này chỉ đúng với UMP. Chạy thật trên S24U (Việt Nam): `consent canRequestAds=true` lúc 11:37:52, AdMob khởi tạo và `loadBanner` lúc 11:37:57 trong khi hộp Terms của app vẫn hiện (còn hiện lúc 11:38:49). Chi tiết ở ADS-001.
- Kết luận cũ (đã sửa): phía SDK có chặn ad trước consent UMP. Doc ADS-001 trong `inprogress/` mô tả hành vi cũ của bản 1.1.5, đã lỗi thời so với 1.8.5.
- Chưa chứng minh: chạy thật trên máy sạch, lần mở đầu, xác nhận không có request ad trước khi người dùng chọn consent. Thuộc test nâng cấp/cài mới trên TECNO.

## Điều tra 2 test lỗi suite connected (2026-12-13, TECNO KJ7)

- Chạy lại trên TECNO, code `dev` `5c5fc5c3`, devDebug: `AppRowFontScaleWidgetTest` + `AccessibilityFontScaleWidgetTest` cạnh nhau 4/4 pass; cả hai package `a11y` + `adt` 44/44 pass; `AccessibilityFontScaleWidgetTest` riêng 2/2 pass; `RecentDotsFrameBudgetSmokeTest` riêng 1/1 pass.
- Không tái hiện được trong tập con. Nguyên nhân lỗi trong full suite vẫn CHƯA chứng minh; không gọi là flake.
- Đọc code: `DeviceStateGuard.after()` khôi phục `font_scale` nhưng không chờ cấu hình app cập nhật (khác `restoreAppLocales()` có chờ). Chỉ là giả thuyết, chưa kiểm chứng.
- Muốn tái hiện cần chạy lại full suite 32 phút kèm log theo dõi `font_scale`. Chưa làm theo quy ước chỉ chạy full suite một lần.
- Máy sau điều tra: `font_scale` 1.15 như trước; bản release ký `a584ebc6…c689` cài lại, chữ ký `a9459365`, dữ liệu app trống, chưa mở.

## Sửa DeviceStateGuard và full suite lần 2 trên TECNO (2026-12-13)

- Nguyên nhân gốc lỗi `font_scale`: TECNO bỏ lần ghi `font_scale` thứ hai khi hai lần ghi cách nhau dưới ~0,3 giây (đo bằng adb: gap 0 → giá trị cuối 2.0; gap 0,3s trở lên → 1.15). Khôi phục ngay sau ghi của test có thể bị mất.
- Sửa: `DeviceStateGuard.awaitFontScale()` chờ app thấy đúng giá trị và ghi lại mỗi 1 giây tới 8 giây. Test mới `DeviceStateGuardTest.appSeesRestoredFontScaleImmediatelyAfterGuardCleanup` đỏ trước sửa (`App còn thấy font scale 2.0, cần 1.15`), xanh sau sửa 3/3.
- Full suite TECNO sau sửa (devDebug): 1187 test, 1 lỗi, 9 bỏ qua, 33 phút. `AccessibilityFontScaleWidgetTest`, `AppRowFontScaleWidgetTest`, `RecentDotsFrameBudgetSmokeTest` đều pass.
- Lỗi còn lại: `ActHomeFocusLockLifecycleTest.aPendingFirstTapDoesNotSurviveAPause` (`a fresh double tap after resume still pins`). Chạy riêng trên S24U `SM-S928B` 3/3 pass, không tái hiện. Chưa chứng minh nguyên nhân; chưa chạy riêng trên TECNO vì máy rút khỏi adb.
- Thiết bị test khoá sang S24U `R5CX613VZBR` (2026-12-14, owner). Verdict vẫn HOLD.

## Full suite trên S24U (2026-12-14)

- S24U `R5CX613VZBR` (`SM-S928B`, Android 17), devDebug, code `dev` `0ea98000`: 1187 test, 2 lỗi, 7 bỏ qua, 30 phút.
- `ActHomeFocusLockLifecycleTest` 2/2 pass, `AccessibilityFontScaleWidgetTest`, `RecentDotsFrameBudgetSmokeTest` và `DeviceStateGuardTest` 9/9 pass. Lỗi lifecycle thấy trên TECNO không tái hiện được trên S24U (3 lần riêng + full suite).
- 2 lỗi: `ResetDefaultsWidgetTest.cancelLeavesEveryValueUntouched` và `resetThenUndoRestoresValuesAndAbsentKeysAndLeavesOtherPrefsAlone`, báo `the reset dialog must settle`. Chạy riêng cũng đỏ 3/3 lần (mỗi lần 1 trong 3 test).
- Giả thuyết cướp focus từ work profile (`com.facebook.katana` ở user 95 đang giữ focus lúc đầu) bị loại: bấm HOME đưa launcher Samsung lên trước, test vẫn đỏ.
- Chú thích trong test đã ghi lỗi này riêng cho S24U (7/10 lần đỏ khi không chờ dialog ổn định); owner đã ghi nhận 23 lỗi chỉ có trên S24U so với Pixel 1173/0. Nguyên nhân chưa chứng minh.
- S24U sau chạy: không có app chính, launcher Samsung ở trước, `font_scale` 1.08.

## `ResetDefaultsWidgetTest` flaky trên S24U (2026-12-14)

- Đỏ trong full suite (2 test) và 3 lần chạy riêng liên tiếp ngay sau suite (mỗi lần 1/3 test): `the reset dialog must settle`.
- Sau đó 2 lần xanh, rồi thêm 6 lần xanh liên tiếp (3/3 mỗi lần) sau khi thêm giá trị mẫu cuối vào thông báo lỗi. Không bắt được lần đỏ có mẫu.
- Đã loại: cướp focus từ work profile (bấm HOME, focus luôn ở `ActSettings`), cờ first-launch (test đã đặt sẵn `KEY_READ_POLICY` và ngôn ngữ).
- NGUYÊN NHÂN ĐÃ TÌM RA (2026-12-14): Espresso không nhận cửa sổ dialog làm root có focus dù hệ thống gán focus cho nó; test đã chuyển sang `uiAutomation` accessibility, 10/10 xanh. Ghi cũ: chưa chứng minh nguyên nhân. Hành vi reset/cancel/undo của app không bị nghi ngờ: test đỏ ở bước chờ dialog, chưa tới bước kiểm giá trị.
- Thay đổi chỉ ở test: thông báo lỗi nay in mẫu cuối `x,y,w,h,alpha,scaleX,scaleY,hasWindowFocus` và số lần đo ổn định, để lần đỏ sau có dữ liệu. Không đổi logic chờ.

## Full suite S24U sau khi sửa ResetDefaults (2026-12-14)

- S24U `R5CX613VZBR` (`SM-S928B`, Android 17), devDebug, code `dev` `b86d4733`: 1194 test, 0 lỗi, 9 bỏ qua, 30 phút 32 giây, `BUILD SUCCESSFUL`.
- `ActHomeFocusLockLifecycleTest` chạy riêng 10/10 xanh. Lỗi thấy một lần trên TECNO vẫn chưa tái hiện, nguyên nhân chưa rõ.
- S24U sau chạy: app chính đã gỡ, `font_scale` 1.08, launcher Samsung ở trước.

