# Checklist Play Console cho owner (2026-12-13)

Tôi không truy cập được Play Console. Mỗi mục dưới đây owner tự đối chiếu và tick. Nguồn dữ kiện là APK ký cuối `a584ebc6…c689` (version `2026.12.10` / `20261210`, `com.mckimquyen.lenslauncher`).

## 1. Upload và artifact

- [ ] Tạo AAB ký (hiện chỉ có APK) rồi audit lại manifest, quyền, chữ ký trên AAB.
- [ ] Upload `app/build/outputs/mapping/productionRelease/mapping.txt` cùng bản phát hành để đọc crash đã obfuscate.
- [ ] Chữ ký upload khớp key đã đăng ký với Play (cert SHA-256 của APK: `dac2ea69…43dbff`). APK chỉ có chữ ký v2, không có v3 nên chưa xoay khoá được.
- [ ] Nếu app đã có bản live: lấy APK Play để thử nâng cấp cùng chữ ký trên TECNO.

## 2. Quyền nhạy cảm (đều có code dùng, xin lúc chạy, chỉ khi người dùng gõ lệnh liên quan)

- [ ] `CAMERA`: chỉ để bật/tắt đèn pin (`setTorchMode`), không mở camera preview. `uses-feature camera/flash` để `required=false`.
- [ ] `ACCESS_FINE_LOCATION` và `ACCESS_COARSE_LOCATION`: chỉ để đọc tên WiFi (Android bắt buộc quyền vị trí mới trả SSID). Không dùng định vị GPS.
- [ ] `READ_CONTACTS`: tìm liên hệ theo truy vấn của người dùng, truy vấn tại chỗ, không lưu.
- [ ] `REQUEST_DELETE_PACKAGES`: gỡ app qua `ACTION_DELETE`. Kiểm tra Play Console có đòi khai báo riêng hay không.
- [ ] Trang mô tả và chính sách riêng tư nói đúng 4 mục trên.

## 3. Data Safety và quảng cáo

- [ ] Khai báo có SDK quảng cáo: AdMob (`play-services-ads 24.5.0`), UMP `4.0.0`, AppLovin `13.6.3` (AppLovin có mặt dù production dùng AdMob; xem quyết định giữ AppLovin trong `GATE3_RELEASE_PLAN_2026-12-10.md`).
- [ ] Quyền thường trong manifest (không cần form riêng): `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `VIBRATE`, `POST_NOTIFICATIONS`. `allowBackup=true`, loại `vip_screen_prefs` và search history khỏi backup.
- [ ] Quyền SDK mang theo: `AD_ID`, `ACCESS_ADSERVICES_AD_ID/ATTRIBUTION/TOPICS`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `USE_BIOMETRIC`, `USE_FINGERPRINT`, `CHECK_LICENSE`. Đối chiếu khai báo Advertising ID với `AD_ID`.
- [ ] Đối chiếu từng loại dữ liệu theo tài liệu công bố của chính Google AdMob và AppLovin, không tự suy.
- [ ] UMP: tin nhắn đồng ý đã publish (owner báo đã xong), kiểm lại trên dashboard.

## 4. app-ads.txt

- [ ] File nằm ở gốc website nhà phát triển đã khai trong Play listing.
- [ ] Có dòng cho publisher AdMob `3004713799155145` (dạng `google.com, pub-3004713799155145, DIRECT, f08c47fec0942fa0`).
- [ ] Có dòng AppLovin đúng tài khoản của owner (tôi không biết ID).

## 5. Việc owner quyết định

- [ ] VIP user cũ giữ entitlement sau migration. Đã đọc bytecode SDK 1.8.5 (2026-12-13): VIP lưu ở prefs `loitp_admob`, key `keyVipByKeyUntil`, trùng SDK 1.1.5; giá trị cũ không chữ ký được đọc qua `legacyAwareGetLong` rồi ký lại. Kết luận: khả năng giữ được cao, CHƯA chứng minh bằng chạy thật. Vẫn cần test nâng cấp internal testing.
- [ ] `VIP_KEY_SECRET` (khoá ký prefs VIP) đang trùng giá trị với mã VIP legacy 30 ngày. Ai có mã 30 ngày đều biết khoá ký. Owner quyết định có đổi khoá không (đổi khoá làm VIP đã ký hỏng, cần cân nhắc).
- [ ] Đo hash test-device trên các máy README khác khi owner cắm máy.
- [ ] Upload và publish là quyết định riêng của owner.
