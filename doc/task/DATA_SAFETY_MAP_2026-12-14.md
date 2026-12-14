# Bảng khớp quyền và Data safety (2026-12-14)

Nguồn: merged manifest `productionRelease` (21 quyền, dựng 11/12, đối chiếu lại 14/12) và code `app/src/main/java`. Đây là gợi ý để owner điền Play Console, không phải xác nhận từ Play.

## Quyền do app khai báo

| Quyền | Dùng ở đâu | Khi nào xin | Dữ liệu rời máy? |
|---|---|---|---|
| `READ_CONTACTS` | `search/ContactSearchEngine.kt` | runtime, chỉ khi gõ "contact X" | Không, truy vấn tại chỗ, không lưu |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | `HomeQuickActionDelegate`, `QuickActionEngine` | runtime, chỉ khi gõ "tên wifi" | Không; chỉ để Android trả SSID, không định vị |
| `ACCESS_WIFI_STATE` | `QuickActionEngine` | cài đặt | Không |
| `CAMERA` | `HomeQuickActionDelegate` (`setTorchMode`) | runtime, chỉ khi bật đèn pin | Không; `uses-feature` camera/flash `required=false` |
| `REQUEST_DELETE_PACKAGES` | `UtilApp.kt`, `ext/Activity.kt` (`ACTION_DELETE`) | cài đặt | Không |
| `POST_NOTIFICATIONS` | KHÔNG thấy code gửi thông báo trong `app/src/main/java` | runtime Android 13+ | Không. Quyền thừa nếu SDK ads không cần, xem mục Việc cần quyết |
| `VIBRATE`, `INTERNET`, `ACCESS_NETWORK_STATE` | haptic, quảng cáo, mạng | cài đặt | Quảng cáo |
| `AD_ID` | AdMob | cài đặt | Có, qua SDK quảng cáo |

Quyền thêm từ thư viện: `ACCESS_ADSERVICES_AD_ID/ATTRIBUTION/TOPICS`, `USE_BIOMETRIC`, `USE_FINGERPRINT` (mở khoá lens bằng sinh trắc, `LensUnlockAuthenticator`), `WAKE_LOCK`, `FOREGROUND_SERVICE`, `CHECK_LICENSE`, `BIND_GET_INSTALL_REFERRER_SERVICE`.

## Không thuộc nhóm Play bắt khai báo riêng

Không có: `QUERY_ALL_PACKAGES` (chỉ `queries` cho MAIN/HOME/zxing SCAN), accessibility, vị trí nền, SMS, call log, `MANAGE_EXTERNAL_STORAGE`, `foregroundServiceType`. `usesCleartextTraffic=false`.

## Gợi ý Data safety

- Không có Firebase/Crashlytics/analytics (đã comment trong `app/build.gradle`).
- Thu thập qua SDK quảng cáo (AdMob + AppLovin): mã định danh thiết bị/Advertising ID, dữ liệu tương tác quảng cáo, chẩn đoán. Mục đích: quảng cáo.
- Danh bạ, vị trí, camera: dữ liệu xử lý trên máy, không gửi đi, nên không phải "thu thập" theo định nghĩa Play. Vẫn nên nêu rõ trong chính sách riêng tư.
- Mã hoá khi truyền: HTTPS (cleartext tắt).
- Xoá dữ liệu: gỡ app xoá dữ liệu cục bộ; lịch sử tìm kiếm và `vip_screen_prefs` không vào backup.

## Việc cần quyết (chạm manifest, hỏi owner trước)

- `POST_NOTIFICATIONS` không có code dùng: có thể bỏ khỏi `AndroidManifest.xml` để giảm quyền phải giải trình. Chưa kiểm thư viện nào khác có dựa vào nó. Chưa sửa.

**Quyết định owner (2026-12-14):** giữ nguyên `POST_NOTIFICATIONS`, không sửa manifest. Khai Data safety theo bảng trên.
