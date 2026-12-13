# ĐÓNG 2026-12-13: owner (cũng là tác giả wrapper) chốt giữ nguyên full SDK, chỉ enable cho Android. Không cần gửi câu hỏi dưới đây.

# Câu hỏi nháp cho tác giả AdmobApplovinWrapper (không gửi)

Mục đích: biết có đường bỏ AppLovin khỏi app chỉ dùng AdMob hay không. Không ảnh hưởng bản phát hành hiện tại, owner đã chốt giữ AppLovin.

## Bối cảnh

- App `com.mckimquyen.lenslauncher` dùng `AdmobApplovinWrapper:1.8.5`, production luôn chạy AdMob (`isEnableAdmob=true`).
- `applovin-sdk:13.6.3` vẫn vào manifest và dex qua wrapper: khoảng 20 activity Max debugger, `AppLovinInitProvider`, `libapplovin-native-crash-reporter.so` cho 4 ABI.

## Câu hỏi

1. Có bản hoặc flavor chỉ AdMob không (artifact riêng hoặc cấu hình tắt AppLovin)?
2. Nếu loại `applovin-sdk` bằng `exclude` ở app, wrapper có crash vì `AppLovinProvider` tham chiếu class thiếu không? Có cách tách lazy không?
3. `AppLovinInitProvider` có chạy khi `isEnableAdmob=true` không, và có thu dữ liệu gì khi chưa gọi `initialize`?
4. Mong muốn khai báo Data Safety đúng: dữ liệu nào AppLovin thu khi chỉ nằm trong classpath mà không được dùng?

## Cần từ owner trước khi gửi

- Duyệt nội dung và kênh gửi (gửi là hành động ra ngoài, không hoàn tác).
