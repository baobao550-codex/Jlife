# JLife cho Android

App Android mở JLife web (app.jlifevn.com) toàn màn hình, một APK cho cả điện thoại và máy tính bảng.
Tính năng cập nhật theo bản web nên thường không cần phát hành APK mới.

- Build: đẩy thay đổi trong `android/`, GitHub Actions "Build JLife Android" tạo APK chưa ký và chạy thử trên máy ảo.
- Phát hành: tăng `versionCode` và `versionName` trong `app/build.gradle`, tải artifact `apk`, ký `app-release-unsigned.apk` bằng `apksigner` với khoá riêng (không để trong kho). Luôn dùng cùng một khoá, nếu không máy đã cài sẽ không cập nhật được.
