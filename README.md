# Rubik Timer Pro 3x3 (Android Native)

Ứng dụng Android chuyên dụng bấm giờ giải **Rubik 3x3**, kiểm tra 15 giây WCA, tự động bật camera trước và tự động lưu video khi phá kỷ lục cá nhân. Hoạt động **100% ngoại tuyến** (không đăng nhập, không máy chủ, không quảng cáo).

## Công nghệ sử dụng
- **Kotlin** + **Jetpack Compose** + **Material 3**
- **CameraX** (camera trước tự bật khi mở app, quay tạm khi giải & tự lưu khi phá PB)
- **Media3 ExoPlayer** (phát video kỷ lục trong ứng dụng, toàn màn hình)
- **Room Database v2** (migration an toàn từ v1 -> v2, lưu lịch sử, ghi chú, số thứ tự lượt giải)
- **DataStore Preferences** (lưu toàn bộ cài đặt)
- **Đồng hồ monotonic `SystemClock.elapsedRealtimeNanos()`** tách biệt hoàn toàn khỏi giao diện Compose

## Kiến trúc dự án (MVVM)
- `domain/TimerEngine.kt`: Bộ đếm monotonic 0,001s & máy trạng thái kiểm tra 15s WCA.
- `domain/ScrambleGenerator.kt`: Thuật toán tạo công thức 3x3 hợp lệ, không lặp lượt trước.
- `domain/StatsEngine.kt`: Tính Ao5/Ao12 chuẩn WCA, +2/DNF, chuỗi ngày, xu hướng, nhóm ngày/tuần/tháng.
- `domain/BadgeEngine.kt`: Hệ thống 10 huy hiệu thành tích thực tế.
- `domain/BackupManager.kt`: Xuất CSV/JSON & khôi phục JSON.
- `camera/CameraManager.kt`: Quản lý vòng đời CameraX camera trước tự động bật/tắt.
- `camera/VideoRecordingManager.kt`: Quay video tạm liên tục, chờ hoàn tất `Finalize`, chỉ lưu khi phá kỷ lục.
- `data/`: Room Database, DAO, Repository, DataStore Preferences.

## Cách build APK Debug

### Cách 1: Build cục bộ bằng Gradle
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
File APK nằm tại:
`app/build/outputs/apk/debug/app-debug.apk`

### Cách 2: Đưa lên GitHub & build bằng GitHub Actions
Workflow đã được cấu hình sẵn tại `.github/workflows/android-build.yml`. Sau khi push mã nguồn lên nhánh `main`, GitHub Actions sẽ tự chạy unit test, build APK Debug và tải lên Artifact `RubikTimerPro-3x3-debug`.

## Lưu ý kiểm tra trên thiết bị thật
Môi trường build đám mây không có camera vật lý và ADB emulator. Vì vậy sau khi cài APK lên điện thoại Android thật, vui lòng kiểm tra trực tiếp:
1. Cấp quyền **Camera** (và **Micro** nếu muốn ghi âm) lần đầu mở ứng dụng.
2. Xác nhận camera trước tự bật khi mở lại app và tự tắt khi thoát ra nền.
3. Giải thử để phá kỷ lục và kiểm tra video hoàn chỉnh trong mục **Video kỷ lục** (phát lại bằng Media3 ExoPlayer, đổi tên, chia sẻ, xóa).
