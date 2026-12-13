# Kế hoạch test nâng cấp qua internal testing (2026-12-13)

Mục tiêu: chứng minh người dùng đang cài bản live nhận bản mới qua Play mà không mất dữ liệu, không mất VIP, không crash.

Lý do dùng Play thay vì `adb install -r`: nếu dự án dùng Play App Signing, bản từ Play do Google ký lại, APK ký tay có chữ ký khác nên không cài đè được. Đường Play là đường người dùng thật đi. Owner tự build và upload AAB, assistant không audit AAB.

## Điều kiện trước khi làm

- [ ] Ghi `versionCode` và `versionName` bản live trên Play Console. Bản mới phải có `versionCode` lớn hơn.
- [ ] Cùng `applicationId` `com.mckimquyen.lenslauncher`.
- [ ] Xác định schema Room của bản live (bản mới là 14, có migration 13→14). Nếu bản live thấp hơn 14, test đủ chuỗi migration lên 14.
- [ ] Máy test: chỉ TECNO `115333744A005844`. Tài khoản Google là tester của track internal.

## Các bước

1. Gỡ bản đang cài trên TECNO (có xác nhận owner vì xoá dữ liệu), cài bản live từ Play bằng tài khoản tester.
2. Tạo dữ liệu mẫu trên bản live:
   - Nhiều lens, đổi tên, layout khác nhau.
   - Ẩn app, khoá app, yêu thích, thư mục.
   - Đổi ngôn ngữ và icon pack.
   - VIP: nếu có VIP legacy thì dùng đúng loại đó; ghi ngày hết hạn.
3. Ghi trước nâng cấp: ảnh chụp từng màn, `dumpsys package com.mckimquyen.lenslauncher` (versionCode, chữ ký), trạng thái VIP trên màn quản lý VIP.
4. Nhận bản internal qua Play (không dùng adb install). Xác nhận `versionCode` đã tăng.
5. Ghi sau nâng cấp và so với bước 3:
   - Lens, tên, layout, thứ tự app giữ nguyên.
   - Ẩn, khoá, yêu thích, thư mục giữ nguyên.
   - Ngôn ngữ và icon pack giữ nguyên.
   - VIP legacy vẫn hoạt động, ngày hết hạn không đổi. Đây là mục chặn.
   - Không crash khi mở lần đầu, không ad lạ trước khi chọn consent (UMP).
6. Kiểm `logcat` lỗi Room migration, `FATAL`, `AndroidRuntime` trong lần mở đầu.

## Tiêu chí

- PASS: mọi mục bước 5 khớp, không crash.
- FAIL (chặn release): mất dữ liệu, mất VIP, crash, hoặc lỗi migration.

## Bằng chứng cần lưu

- Ảnh trước/sau, `versionCode` trước/sau, đoạn log lỗi nếu có.
- Không lưu mã VIP hay khoá vào tài liệu.
