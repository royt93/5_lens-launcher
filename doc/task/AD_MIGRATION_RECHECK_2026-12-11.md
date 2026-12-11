# Đối chiếu migration với SDK 1.8.5

Ngày 2026-12-11. Chỉ đọc source runtime; không sửa app, không commit/push. Phép thử và sinh profile chỉ trên TECNO KJ7 `115333744A005844`.

## 1. Lỗi phục hồi mạng cùng Activity — ĐÃ SỬA

**Trạng thái:** đã sửa và kiểm lại trên signed release (cùng PID, cùng ActSettings, có ad request ngay khi mạng về). Phần mô tả dưới đây là nguyên nhân trước sửa.

- `app/src/main/java/com/mckimquyen/ui/settings/SettingsAdVipDelegate.kt:238-243`: offline đặt `isConsentResolved=true`, gọi load interstitial rồi return, chưa gọi request consent.
- `SettingsAdVipDelegate.kt:180-181`: chỉ gọi lại consent khi `onResume` nhận network=true.
- `app/src/main/java/com/mckimquyen/ui/ActSettings.java:263-266`: truyền connectivity ở lifecycle resume, không đăng ký network callback riêng.
- SDK tag 1.8.5 `admob-wrapper-sdk/src/gms/java/com/roy/sdkadbmob/ConsentBridge.kt:25,75`: `lastFetchFailed=false` ban đầu; `needsRetry()` là `lastFetchFailed && !canRequestAds()`.
- SDK `AdManager.kt:5690-5691`: retry return ngay nếu `needsRetry()` false.
- Example đúng tag `app/src/main/java/com/roy/admobwrapper/SplashActivity.kt:74`: gọi request consent vô điều kiện, không dùng network precheck để bỏ qua request.

Phép thử release: cold start không default network; sau bật WIFI, network VALIDATED từ giây 5; cùng PID `15912`, cùng focus ActSettings hơn 120 giây, 0 ad requests và 0 crash. Không bấm Home/onResume. Log gốc được lưu tại `doc/task/evidence/ad-migration-same-activity-network-2026-12-11.json`.

Hướng sửa tối thiểu cần duyệt: vẫn giải phóng UI ngay khi offline nhưng không bỏ qua request consent đầu tiên; để SDK có trạng thái lỗi và tự retry mạng. Phải test callback/canRequestAds thực tế trước khi chọn cách bind lại banner, không suy ra chỉ gọi request là đủ.

## 2. Offline consent flag vẫn sai nghĩa

`SettingsAdVipDelegate.kt:241` đặt `isConsentResolved=true` chỉ do không có mạng; `SdkAdGateway.requestConsent` cũng không chuyển `canRequestAds` cho delegate. Điều này không chứng minh đã có consent. SDK có gate riêng nên **không có bằng chứng ad request trái consent**; lỗi là trạng thái app không biểu diễn đúng quyền request, khiến test đang pin hành vi gây hiểu nhầm. Không đổi cờ/contract khi chưa owner duyệt.

## 3. Test-device order trước initialize không phải bug

SDK tag 1.8.5 `AdManager.kt:2076-2084` lưu `callerTestDeviceIds`, áp ngay khi có provider và giữ lại để áp lúc init. Vì thế khuyến nghị trước đó chuyển đăng ký SAU initialize là không có căn cứ; đăng ký trước khi có ad request là phù hợp.

`AdManager.kt:1248-1250` tạo provider ngay trong `setConfig()`; `getTestDeviceIds()` tại 2087-2090 đọc danh sách từ provider. `TestDeviceRegistrationIntegrationTest.kt:25-31` với `VipTestConfig.install()` chỉ gọi setConfig; test chứng minh hash được provider nhận, không chứng minh provider SDK đã initialize hoặc đã xin consent.

`AdSdkInitializer.kt:31-33` comment nói "no provider exists" khi startSdk=false không đúng với SDK này. `AdSdkConfiguredWithoutStartIntegrationTest` suy ra provider không tồn tại từ list rỗng cũng không phải phép chứng minh. Không sửa code/test trong lượt read-only này.

## 4. App Open — ĐÃ loại ActSettings khỏi tự động; còn thiếu bằng chứng trên máy

Đã thêm ActSettings vào danh sách loại và có test. Chưa thấy trên máy việc app quay lại từ nền không hiện App Open; chưa kiểm cold-start vẫn hiện đúng một lần. Nội dung dưới là cấu hình trước sửa.

## 4a. (cũ) App Open chưa được giới hạn chỉ lần mở Settings đầu

`AdSdkInitializer.kt:55-63` loại ActHome và các màn phụ, nhưng không loại ActSettings. SDK tag 1.8.5 `AdManager.kt:3430-3465` tự show trên ProcessLifecycle.onStart khi qua cooldown và Activity không excluded. `skipAppOpenOnFirstEverLaunch=true` chỉ bỏ lần cài đầu, không vô hiệu mọi lần resume sau.

Vì vậy cấu hình hiện tại không bảo đảm lựa chọn owner "chỉ khi mở ActSettings lần đầu". HOME exclusion có cấu hình rõ; chính sách resume Settings cần chốt rồi mới sửa.

## 5. Banner lifecycle còn cần kiểm chứng khi VIP đổi

`SettingsAdVipDelegate.kt:200-202` chỉ remove view khỏi parent và bỏ reference. Chưa đủ bằng chứng SDK tracker đã destroy/cancel refresh ngay lúc user thành VIP. Không gọi đây là leak đã xác nhận; cần đọc BannerTracker/Coordinator đúng tag và test vòng VIP/revoke. Không tự thêm bannerDestroy chỉ vì suy luận.

## Profile mới

Dùng procedure PERF-004 trong repo; build nonMinifiedRelease với IS_ENABLE_ADMOB=false, install bằng adb đúng serial, gọi instrumentation trực tiếp để tránh Gradle fan-out qua Pixel.

- generateBaseline: `OK (1 test)`; baseline 8910 rules, 1237 app rules, 172 wrapper rules.
- generateStartup: `OK (1 test)`; startup 8681 rules, 1259 app rules, 0 wrapper/AdMob/AppLovin rules.
- Log profiling: 0 ad requests, 0 cảnh báo unrecognised-device.
- Profile được copy vào hai file generated đã có; kết quả instrumentation lưu tại `doc/task/evidence/ad-migration-profile-2026-12-11.txt`. Release build thành công; 1925 host tests pass; lint 0 errors/17 warnings. Chưa benchmark tốc độ hoặc smoke UI release sau profile. Release chuẩn đã cài lại trên TECNO, không mở app; package baseline helper vẫn còn trên máy.

## Giới hạn và sửa thông tin trước

- Không dùng Play listing để khẳng định binary live khớp git; chưa có APK/AAB live.
- Không xem toàn bộ ad request thành công/format được nhìn thấy chỉ từ dòng test-device.
- Không kết luận nguyên nhân rewarded Failed là no-fill nếu chưa có mã lỗi.
- Chưa xác minh VIP cũ được giữ sau migration; owner chọn source-only cho việc này.
- Hai lần gọi agent sai isolation được dừng trước audit; không còn worktree/branch tương ứng khi kiểm lại. Audit trong tài liệu này do đọc trực tiếp main repo, không gọi là review độc lập.

## Nguồn đúng tag

- https://github.com/royt93/AdmobApplovinWrapper/blob/1.8.5/admob-wrapper-sdk/src/main/java/com/roy/sdkadbmob/AdManager.kt
- https://github.com/royt93/AdmobApplovinWrapper/blob/1.8.5/admob-wrapper-sdk/src/gms/java/com/roy/sdkadbmob/ConsentBridge.kt
- https://github.com/royt93/AdmobApplovinWrapper/blob/1.8.5/app/src/main/java/com/roy/admobwrapper/SplashActivity.kt

Nguồn đã tải bằng gh API với `ref=1.8.5`, không dùng HEAD của SDK làm đại diện tag.
