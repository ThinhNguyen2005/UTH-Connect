# Issue #151 — Dữ liệu demo thông báo và Reels

`issue_151_demo.sql` được chạy qua kiểm thử PGlite cục bộ, ngoài thư mục migrations. Script kiểm tra dấu nhận diện DB thử nghiệm và dừng nếu trigger gửi thông báo đang bật. Mười thông báo có nội dung minh họa, đủ năm danh mục và hai tin ghim. Bốn Reels lấy từ [kênh chính thức UTH](https://www.youtube.com/channel/UCZquys_yIAIKno9Nzu06tMw/shorts).

## Kiểm tra seed

Chạy từ thư mục gốc repo. Đặt `PGLITE_ROOT` thành thư mục của gói `@electric-sql/pglite@0.3.14` đã cài trong môi trường kiểm thử.

```powershell
node supabase/tests/issue151_demo_smoke.mjs
```

Kiểm thử khởi tạo PostgreSQL trong bộ nhớ, chạy seed trên bộ dữ liệu cũ và cả danh mục Reels rỗng, kiểm tra quyền đọc của sinh viên và khách, rồi đối chiếu dữ liệu với fixture Android. Dùng `--write-fixture` để cập nhật fixture sau khi thay đổi seed.

## Kiểm thử phát trên Android

Dùng một máy ảo đã kết nối mạng và build Debug với cấu hình Supabase thử nghiệm. Bài kiểm thử nạp fixture từ seed, hiển thị màn Reels thật và chờ trình phát tiến ít nhất 1,5 giây cho từng video. Cờ bật giúp bộ kiểm thử thông thường chạy độc lập với YouTube.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest `
  '-Pandroid.testInstrumentationRunnerArguments.class=com.giathinh.uthconnect.presentation.reels.Issue151ReelsPlaybackTest' `
  '-Pandroid.testInstrumentationRunnerArguments.issue151Playback=true'
```
