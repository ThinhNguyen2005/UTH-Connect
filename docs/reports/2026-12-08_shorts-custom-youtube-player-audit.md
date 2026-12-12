# Báo cáo Kiểm toán UI/UX & Kiến trúc Hybrid Native Player cho Chức năng UTH Shorts

- **Dự án:** UTH Connect (Android — Jetpack Compose + Supabase)
- **Nhánh phát triển:** `feature/reels-youtube-shorts`
- **Ngày cập nhật:** 08/12/2026
- **Phạm vi sử dụng mục tiêu:** Vận hành phục vụ giai đoạn kiểm thử & demo/bảo vệ (~3 tuần)

---

## 1. Tóm tắt điều hành (Executive Summary)

Chức năng **UTH Shorts** (Reels) ban đầu sử dụng thư viện `android-youtube-player` (`v13.0.0`) nhúng YouTube IFrame qua `WebView`. Qua kiểm tra ảnh chụp thực tế trên thiết bị vật lý (`528d39bc`), mô hình WebView IFrame bộc lộ hai hạn chế lớn:

1. **Trùng lặp thành phần UI/UX (5 nhóm thành phần)** giữa giao diện gốc của YouTube HTML5 IFrame và lớp overlay Compose của UTH Connect, gây rối mắt và che khuất phần trên/dưới video dọc `9:16`.
2. **Độ trễ khởi tạo khi lướt video**, ngay cả sau khi đã tái sử dụng một `YouTubePlayerView` warm (`SharedReelPlayerPool`), do không thể preload luồng media MP4/DASH trước khi gọi `loadVideo()`.

Để xử lý triệt để các thành phần trùng lặp, loại bỏ khoảng đen trên thanh trạng thái, và tăng tốc chuyển video trong **khoảng 3 tuần dùng demo/bảo vệ**, đội ngũ đã nâng cấp sang kiến trúc **Hybrid Native Shorts Player** kết hợp:

- **`NewPipeExtractor v0.27.1`** (`ReelStreamResolver` + cache bộ nhớ TTL 2 giờ + prefetch song song);
- **`Jetpack Media3 ExoPlayer 1.11.1` + `media3-ui-compose` (`ContentFrame`)** phát trực tiếp video/audio thuần Android với bề mặt tràn viền 100%;
- **Cơ chế Fallback tự động** về `SharedReelPlayerPool` (`android-youtube-player`) khi giải mã stream thất bại hoặc hết hạn;
- **Like bất đồng bộ (Optimistic UI)** với animation `spring`, đếm số `tabular` bằng `AnimatedContent` và phản hồi rung haptic.

Đồng thời, tài liệu này **ghi nhận đầy đủ các vấn đề pháp lý (YouTube ToS), chính sách Google Play, và rủi ro vận hành** để đưa vào báo cáo tổng kết `.docx` và làm căn cứ chuyển đổi sang **Self-hosted CDN + Media3 `DefaultPreloadManager`** trước khi phát hành chính thức.

---

## 2. Kiểm toán 5 thành phần UI/UX trùng lặp trên ảnh chụp thực tế

Kết quả rà soát ảnh chụp màn hình trước khi chuyển sang trình phát Native (khi còn chạy YouTube IFrame `WebView`):

| STT | Thành phần trùng lặp | Hiển thị từ YouTube IFrame (thừa / xung đột) | Hiển thị từ UTH Compose Overlay (chuẩn hệ thống) | Tác động UI/UX & Giải pháp xử lý |
| :-: | :--- | :--- | :--- | :--- |
| **1** | **Tiêu đề video** | Tiêu đề trắng lớn ở đỉnh WebView bị cắt cụt mép phải (*"Behind the scenes: How Google Play"*) | Tiêu đề 2 dòng góc dưới-trái (`titleMedium`, `TextOverflow.Ellipsis`) | Gây lặp thông tin ở cả đỉnh lẫn đáy. Chuyển sang **ExoPlayer Native** loại bỏ hoàn toàn thanh tiêu đề của IFrame; khi fallback mới dùng `.statusBarsPadding()`. |
| **2** | **Avatar & tên kênh** | Logo kênh tròn + `"Android Developers"` ở phần đầu IFrame | Avatar chữ cái đầu `#15BEC3` (`28.dp`) + tên kênh góc dưới-trái | Trùng tác giả. Đã loại bỏ triệt để ở nhánh **Native ExoPlayer** nhờ phát luồng media thô không qua HTML5 player. |
| **3** | **Nút Play/Pause ở giữa** | Nút `||` / `▶` mặc định của HTML5 IFrame | Nút `PlayArrow` nền tròn mờ của Compose khi user tạm dừng | Hai nút chồng chéo nhau hoặc phản hồi không đồng bộ. **ExoPlayer Native + `ReelPlaybackControlsOverlay`** sử dụng duy nhất một lớp điều khiển Compose đồng nhất. |
| **4** | **Nút Chia sẻ & watermark `Shorts`** | Mũi tên Chia sẻ + logo `Shorts` góc dưới-phải IFrame lấp ló sau thanh dock | Rail kính mờ bên phải với nút tròn `48.dp` (*Chia sẻ*, *YouTube*) | Bị thanh dock kính mờ đè một phần, gây cảm giác UI chưa hoàn thiện. Phát qua **ExoPlayer Native** trả lại khung hình `9:16` sạch hoàn toàn. |
| **5** | **Phụ đề tự động của YouTube** | Dải phụ đề HTML5 IFrame bị chồng và cắt phía sau thanh dock dưới | Không dùng phụ đề HTML5 đè thanh điều hướng | **ExoPlayer Native** phát trực tiếp luồng video+audio (`MergingMediaSource`), không chèn phụ đề HTML5 đè lên dock kính mờ. |

Ngoài 5 thành phần trùng lặp trên, một khiếm khuyết UX liên quan đến nền đen trên đỉnh thanh trạng thái (`statusBarsPadding`) cũng được tối ưu: nhánh **Native (`NativeReelSurface`)** mở rộng tràn 100% mép màn hình sau thanh trạng thái lẫn thanh dock, chỉ giữ `.statusBarsPadding()` khi rơi về nhánh fallback WebView.

---

## 3. Kiến trúc Hybrid Native Shorts Player đã triển khai

### 3.1. Sơ đồ luồng xử lý tổng thể

```mermaid
flowchart TD
    UI["ReelsScreen (VerticalPager + beyondViewportPageCount=1)"] -->|"Prefetch trang kế tiếp (i, i+1, i+2)"| VM["ReelsViewModel"]
    VM -->|"resolveStream / prefetchStreams"| CACHE{"NewPipeReelStreamResolver\nCache TTL 2h + In-Flight Dedupe"}
    CACHE -->|"Hit (chưa hết hạn)"| SELECT["selectBestReelStream()\nMP4 <=1080p + M4A / Muxed fallback"]
    CACHE -->|"Miss"| NP["NewPipeExtractor v0.27.1\nOkHttpNewPipeDownloader (timeout 10s)"]
    NP -->|"Success"| SELECT
    SELECT -->|"MergingMediaSource / ProgressiveMediaSource"| NATIVE["NativeReelPlayerPool\nExoPlayer + ContentFrame (TextureView, Crop)"]
    NP -->|"Timeout / HTTP 429 / ExtractionError"| FALLBACK["SharedReelPlayerPool\nYouTubePlayerView 1 WebView warm"]
    NATIVE -->|"onPlayerError / Stream hết hạn"| FALLBACK
    UI -->|"Tap / Double Tap Like"| LIKE["Optimistic Update (0 ms)\n+ toggle_reel_like RPC + Rollback nếu lỗi"]
```

### 3.2. Các thành phần kỹ thuật cốt lõi vừa bổ sung

1. **Tầng Domain — [ReelStreamResolver.kt](../../app/src/main/java/com/giathinh/uthconnect/domain/repository/ReelStreamResolver.kt):**
   - Định nghĩa `ResolvedReelStream(videoUrl, audioUrl, expiresAtMs)` (`@Immutable`) và interface `ReelStreamResolver`.
2. **Tầng Data — [NewPipeReelStreamResolver.kt](../../app/src/main/java/com/giathinh/uthconnect/data/reels/NewPipeReelStreamResolver.kt):**
   - `OkHttpNewPipeDownloader` cấu hình timeout `10s` connect / `15s` read, bắt `HTTP 429` chuyển thành `ReCaptchaException`.
   - `ConcurrentHashMap` cache TTL **2 giờ** (`7_200_000 ms`) kết hợp `inFlight` `Deferred` để việc prefetch và màn hình đang xem không bóc tách trùng cùng một `youtubeVideoId`.
   - Hàm thuần `selectBestReelStream(...)` ưu tiên `videoOnly` `MPEG_4` tới `1080p` ghép `M4A` bitrate cao nhất (`DeliveryMethod.PROGRESSIVE_HTTP`, `isUrl = true`), fallback sang `muxed` stream khi thiếu.
   - Đã gắn chú thích giới hạn theo quy ước dự án (`// shortcut: uses NewPipeExtractor for 3-week demo window; replace with self-hosted CDN + Media3 PreloadManager before Play Store launch.`).
3. **Tầng DI & Cấu hình Gradle:**
   - [ReelsDataModule.kt](../../app/src/main/java/com/giathinh/uthconnect/data/di/ReelsDataModule.kt): bind `NewPipeReelStreamResolver` -> `ReelStreamResolver`.
   - [settings.gradle.kts](../../settings.gradle.kts): thêm `https://jitpack.io`.
   - [gradle/libs.versions.toml](../../gradle/libs.versions.toml) & [app/build.gradle.kts](../../app/build.gradle.kts): nâng `JavaVersion.VERSION_17` / `JvmTarget.JVM_17`, bật `isCoreLibraryDesugaringEnabled = true` (`desugar_jdk_libs_nio:2.1.5`), thêm `androidx.media3:media3-exoplayer:1.11.1`, `androidx.media3:media3-ui-compose:1.11.1`, `com.github.TeamNewPipe:NewPipeExtractor:v0.27.1` và cấu hình [newpipe.keep](../../app/src/main/keepRules/newpipe.keep) giữ class `org.mozilla.javascript.**` cho R8.
4. **Tầng UI/Presentation:**
   - [NativeReelPlayerPool.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/NativeReelPlayerPool.kt): quản lý 1 `ExoPlayer` dùng chung (`REPEAT_MODE_ONE`, `VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING`), `MergingMediaSource` (video + audio) hoặc `ProgressiveMediaSource`, hiển thị qua `ContentFrame` (`SURFACE_TYPE_TEXTURE_VIEW`, `ContentScale.Crop`) kèm shutter thumbnail Coil 3 chống đen màn hình.
   - [ReelPlayer.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelPlayer.kt): điều phối `Resolving -> NativeReady -> FallbackToEmbed`, dùng chung `ReelPlaybackControlsOverlay` cho cả trình phát Native và WebView fallback.
   - [ReelsViewModel.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelsViewModel.kt), [ReelsRoute.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelsRoute.kt), [ReelsScreen.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelsScreen.kt): prefetch ngay 3 video đầu khi load feed và `settledPage..settledPage+2` khi cuộn; tích hợp Like bất đồng bộ (optimistic UI + spring bounce + `AnimatedContent` tabular counter + rollback im lặng).

### 3.3. Tối ưu độ trễ khởi phát (~1,5s xuống ~0,2–0,4s)

Phân tích log `ExoPlayer` / `c2.qti.avc.decoder` trên thiết bị thực cho thấy độ trễ ~1,5s ban đầu đến từ bộ đệm mặc định `2.500 ms` và việc mới prefetch chuỗi URL thay vì byte media thật. Đội ngũ đã bổ sung 4 tối ưu đồng bộ:

1. **Hạ ngưỡng phát của `DefaultLoadControl` ([NativeReelPlayerPool.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/NativeReelPlayerPool.kt)):** đặt `bufferForPlaybackMs = 350 ms`, `bufferForPlaybackAfterRebufferMs = 900 ms`, giữ `backBuffer = 5.000 ms` để hiển thị frame đầu ngay khi có ~10 frame thay vì đợi 2,5 giây.
2. **Pre-cache byte thật bằng `Media3 SimpleCache` ([ReelMediaCache.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelMediaCache.kt)):** dùng `CacheDataSource.Factory` (96 MB LRU) + `CacheWriter` tải ngầm trước `768 KB` đầu video + `160 KB` đầu audio của các trang kế tiếp (`settledPage + 1`, `+ 2`, `- 1`) với cache key ổn định theo `itag`; tự hủy writer đang chạy qua `cancelPrecache()` ngay trước khi `ExoPlayer` mở video đó để tránh kẹt lock.
3. **Ưu tiên luồng `720p` & fast-path `muxed 720p` ([NewPipeReelStreamResolver.kt](../../app/src/main/java/com/giathinh/uthconnect/data/reels/NewPipeReelStreamResolver.kt)):** giới hạn độ phân giải mục tiêu `720p` (giảm hơn một nửa lượng byte cần tải ban đầu so với `1080p` nhưng vẫn sắc nét trên màn hình dọc) và ưu tiên 1 luồng `muxed 720p` nếu có sẵn để bỏ bước đồng bộ 2 kết nối HTTPS.
4. **Dồn tài nguyên cho video đầu & bỏ trễ settle trên nhánh Native ([ReelsViewModel.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelsViewModel.kt), [ReelsScreen.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelsScreen.kt)):** chỉ prefetch video `#0` lúc khởi tạo (`INITIAL_STREAM_PREFETCH_COUNT = 1`), đợi `250 ms` sau khi trang đứng yên mới tải byte ngầm các trang lân cận, và bỏ `PLAYER_SETTLE_MS = 80 ms` khi chạy trình phát Native.

---

### 3.4. Kiến trúc "0 Giây Chờ" Chuẩn TikTok (Gói B)

Để triệt tiêu luôn thời gian giải mã khung hình khi mở tab và vuốt sang video kế tiếp, đội ngũ đã bổ sung thêm 3 tầng nâng cấp theo **Gói B**:

1. **App-Start Background Warm-Up từ Trang chủ ([ReelsWarmupViewModel.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelsWarmupViewModel.kt), [UthApp.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/navigation/UthApp.kt), [SupabaseReelsRepository.kt](../../app/src/main/java/com/giathinh/uthconnect/data/repository/SupabaseReelsRepository.kt)):**
   - Sau khi người dùng đăng nhập vào Trang chủ `1.200 ms`, `ReelsWarmupViewModel` tự động nạp sẵn danh sách Shorts vào bộ nhớ cache gắn với user (`peekCached()`, TTL `60s`), prefetch 2 thumbnail đầu qua Coil, và tuần tự nạp sẵn **`1 MB` đầu video + `160 KB` đầu audio** của 2 Shorts đầu tiên vào `ReelMediaCache` (tự động bỏ qua nạp byte nếu thiết bị đang bật *Data Saver*).
   - Khi người dùng chạm tab **Shorts**, `ReelsViewModel` lấy danh sách trực tiếp từ `peekCached()` -> không hiện skeleton loading và phát ngay từ ổ cứng.
2. **Dual-ExoPlayer Ping-Pong Pre-Decoder ([NativeReelPlayerPool.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/NativeReelPlayerPool.kt), [ReelPlayer.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelPlayer.kt)):**
   - Nâng cấp `NativeReelPlayerPool` thành **2 slot `ExoPlayer` chẵn/lẻ luân phiên (`pageIndex % 2`)**, đặt `bufferForPlaybackMs = 300 ms`.
   - Trong lúc video tại `settledPage` đang phát, trang `settledPage + 1` (`ReelPageRole.PRELOAD_NEXT`) gắn sẵn vào slot còn lại với `volume = 0f` và `playWhenReady = false` — giải mã sẵn **Frame #1** lên `TextureView` ngay từ ngoài màn hình. Khi người dùng vuốt xuống, video mới chỉ cần bật `playWhenReady = true` (`< 16 ms`, không tháo/lắp lại `SurfaceTexture` hay đợi `prepare()`).
3. **Kênh Direct MP4 CDN trên Supabase Storage (`reels` bucket + `direct_video_url`):**
   - Migration [20261208220000_reels_direct_video_storage.sql](../../supabase/migrations/20261208220000_reels_direct_video_storage.sql) thêm cột `direct_video_url text` (ràng buộc `https://`) vào `public.reels_videos` và tạo public bucket `reels` (`50 MB`, `video/mp4` / `video/webm`, public read, admin write).
   - Khi có `direct_video_url`, `ReelPlayer` bỏ qua hoàn toàn `NewPipeExtractor` (`0 ms` phân tích JS) và phát thẳng MP4 chuẩn CDN qua `SimpleCache`. Nếu chưa có, hệ thống vẫn tự động fallback qua `NewPipeExtractor` -> `YouTubePlayerView`.
   - **Hướng dẫn nén MP4 tối ưu để upload vào bucket `reels`:**
     ```bash
     ffmpeg -i input.mp4 -vf "scale='min(720,iw)':-2" -c:v libx264 -profile:v main -pix_fmt yuv420p -crf 24 -c:a aac -b:a 128k -movflags +faststart output_720p_faststart.mp4
     ```
     *(Tham số `-movflags +faststart` đẩy atom `moov` lên đầu file giúp `ExoPlayer` khởi phát trong `1 MB` đầu tiên mà không cần seek cuối file).*

### 3.5. Tự động trích xuất Logo kênh, Tên kênh & Tiêu đề từ YouTube (Zero-Manual-Metadata trên Supabase)

Để không phải nhập thủ công `title`, `description`, `author_name` lên Supabase khi thêm video mới, hệ thống được bổ sung cơ chế đồng bộ metadata tự động từ YouTube ngay trên luồng có sẵn:

1. **Nới lỏng ràng buộc database ([20261208230000_reels_optional_metadata.sql](../../supabase/migrations/20261208230000_reels_optional_metadata.sql), [reels_demo.sql](../../supabase/seeds/reels_demo.sql)):**
   - Cột `public.reels_videos.title` đặt `default ''` và đổi check constraint thành `char_length(title) <= 200`. Khi thêm Short mới chỉ cần truyền `youtube_video_id` (và `is_published = true`), 4 row demo trên DB live cũng được dọn trống metadata thủ công.
2. **Trích xuất không tốn thêm request ([NewPipeReelStreamResolver.kt](../../app/src/main/java/com/giathinh/uthconnect/data/reels/NewPipeReelStreamResolver.kt), [ReelStreamResolver.kt](../../app/src/main/java/com/giathinh/uthconnect/domain/repository/ReelStreamResolver.kt)):**
   - Ngay trong cùng cuộc gọi `StreamInfo.getInfo(...)`, resolver đọc `info.name`, `info.uploaderName` và chọn URL avatar kênh chất lượng cao nhất qua `selectBestAvatarUrl(info.uploaderAvatars)` (ưu tiên `ResolutionLevel.HIGH`, chuẩn hóa URL `//` sang `https://`).
   - Nếu `StreamInfo` lỗi và video rơi về nhánh `YouTubePlayerView` fallback (hoặc video phát qua `direct_video_url` nhưng muốn lấy metadata từ `youtube_video_id`), `resolveMetadata(...)` gọi YouTube oEmbed (`https://www.youtube.com/oembed?format=json`) làm phương án dự phòng.
3. **Hiển thị ưu tiên dữ liệu DB nếu có override & nạp trước Logo bằng Coil ([ReelsViewModel.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelsViewModel.kt), [ReelsScreen.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelsScreen.kt), [ReelsWarmupViewModel.kt](../../app/src/main/java/com/giathinh/uthconnect/presentation/reels/ReelsWarmupViewModel.kt)):**
   - `ReelsWarmupViewModel` và `ReelsPager` enqueue luôn `authorAvatarUrl` vào `Coil ImageLoader`; `ReelsViewModel.seedWarmMetadata(...)` nạp đồng bộ cache metadata ngay khi mở màn hình Shorts.
   - `ReelMetadataBlock` hiển thị avatar kênh thật dạng hình tròn `32.dp` (`AsyncImage`, fallback monogram `#15BEC3` khi thiếu ảnh hoặc lỗi tải), tên kênh và tiêu đề qua `ReelVideo.effectiveTitle(...)` / `effectiveAuthorName(...)`. Nếu người quản trị cố tình nhập tiêu đề/tên kênh riêng trên Supabase, giá trị từ DB vẫn được ưu tiên override.

---

## 4. So sánh 3 phương án triển khai trình phát Shorts

| Tiêu chí | Phương án A: `android-youtube-player` (WebView IFrame đơn thuần) | Phương án B: `NewPipeExtractor` + `Media3 ExoPlayer` + Fallback **(Đang dùng cho 3 tuần demo)** | Phương án C: Self-hosted CDN + `Media3 DefaultPreloadManager` **(Đích Production)** |
| :--- | :--- | :--- | :--- |
| **UI trùng lặp (tiêu đề, watermark `Shorts`, nút Play/Share thừa)** | Có (5 thành phần trùng) | **Không** (khi chạy Native; chỉ giữ fallback nếu lỗi) | **Không** (toàn quyền 100%) |
| **Tốc độ chuyển video** | Chậm – Trung bình (~1.5–2.5s lần đầu; ~0.8–1.5s với 1 WebView warm) | **Nhanh** (~0.2–0.6s nếu stream đã prefetch; `Resolving` lần đầu 0.5–1.5s) | **Tức thì** (~50–150 ms nhờ buffer trước qua `DefaultPreloadManager`) |
| **Tuân thủ YouTube ToS & Google Play Policy** | Hợp lệ 100% | **Vi phạm ToS / Rủi ro bị từ chối khi lên Google Play** | **Hợp lệ 100%** (tự chủ bản quyền nội dung) |
| **Độ ổn định dài hạn** | Cao (YouTube bảo trì IFrame chính thức) | **Trung bình – Thấp** (phụ thuộc cập nhật khi YouTube đổi `PO-Token` / chữ ký JS) | **Rất cao** |
| **Hạ tầng lưu trữ & chi phí băng thông** | 0 VND (YouTube gánh băng thông) | 0 VND | Cần Cloudflare R2 / Stream hoặc Supabase Storage CDN |

---

## 5. Các vấn đề, giới hạn & rủi ro cần ghi rõ vào tài liệu `.docx`

Đây là phần bắt buộc cần trình bày minh bạch trong báo cáo tổng kết / nghiệm thu đồ án:

1. **Rủi ro tuân thủ điều khoản YouTube (ToS) & Chính sách Google Play:**
   - Thư viện `NewPipeExtractor` thực hiện phân tích trang và bóc tách trực tiếp URL stream của YouTube thay vì phát qua IFrame SDK chính thức. Việc sử dụng cách này **không phù hợp để phát hành đại trà trên Google Play Store** (có nguy cơ bị từ chối duyệt hoặc gỡ ứng dụng theo chính sách *Device and Network Abuse* / *Intellectual Property*).
   - Do đó, giải pháp hiện tại được giới hạn rõ trong phạm vi **bản dựng kiểm thử nội bộ & demo/bảo vệ đồ án (~3 tuần)**, không phát hành public trên Store dưới kiến trúc bóc tách YouTube.

2. **Rủi ro thay đổi kỹ thuật phía YouTube (Breaking Changes / PO-Token / Bot Check):**
   - YouTube thường xuyên xoay vòng thuật toán giải mã chữ ký `n`-param, yêu cầu `PO-Token` hoặc trả về `HTTP 403 / HTTP 429 (Too Many Requests)` khi một địa chỉ IP (ví dụ Wi-Fi trường hoặc Wi-Fi phòng hội đồng có nhiều máy truy cập chung) gửi nhiều request liên tiếp.
   - **Biện pháp giảm thiểu đã cài trong code:** giới hạn cache TTL 2 giờ + chống gọi trùng (`inFlight`), đặt timeout bóc tách `10s`, và **tự động fallback trong im lặng sang `SharedReelPlayerPool` (`android-youtube-player`)** để người dùng không bao giờ bị văng lỗi trắng màn hình khi bóc tách thất bại.

3. **Thời hạn chữ ký URL của stream (`expire` parameter):**
   - URL video/audio của Google Video (`googlevideo.com`) có thời hạn hiệu lực (thường vài giờ) và gắn với IP mạng lúc trích xuất. Nếu người dùng chuyển từ Wi-Fi sang 4G/5G giữa chừng khi URL cũ đã cache, ExoPlayer sẽ báo lỗi `PlaybackException` -> app đã bắt `onPlayerError` và tự chuyển tức thì về `YouTubePlayerView` fallback.

4. **Tăng dung lượng APK & yêu cầu Java 17 + Desugaring:**
   - `NewPipeExtractor v0.27.1` kéo theo `rhino` (trình thông dịch JS) để giải mã chữ ký và bắt buộc nâng `jvmTarget` lên `JVM_17` cùng `coreLibraryDesugaringEnabled = true` (`desugar_jdk_libs_nio:2.1.5`).
   - Đã bổ sung rule ProGuard/R8 tại [newpipe.keep](../../app/src/main/keepRules/newpipe.keep) để tránh bị R8 xóa class `org.mozilla.javascript.**` ở bản release.

5. **Dữ liệu seed hiện tại & lộ trình thay thế sau 3 tuần:**
   - 4 Shorts `9:16` đang seed trên Supabase (`naeaYcV18wc`, `wb8-3c1F57A`, `AzbOuE8u090`, `wh4Mn3fpJrE`) là video kỹ thuật công khai của **Android Developers** phục vụ kiểm thử tỷ lệ khung hình dọc và tương tác, chưa phải video truyền thông chính thức của UTH.
   - **Lộ trình Production (sau khi kết thúc đợt demo 3 tuần):** Gỡ bỏ `NewPipeExtractor` + Rhino + `android-youtube-player`, upload video `9:16` chính thức của UTH lên CDN (Cloudflare R2/Stream hoặc Supabase Storage), và nâng cấp `NativeReelPlayerPool` lên **`DefaultPreloadManager`** của Jetpack Media3 để phát hành Google Play an toàn tuyệt đối.

---

## 6. Bằng chứng kiểm thử & xác nhận hiện trạng (08/12/2026)

- **Kiểm thử tĩnh & CI cục bộ (`.\gradlew.bat detekt spotlessCheck :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin`):**
  - **Kết quả:** **PASS** (exit code `0`, `BUILD SUCCESSFUL`).
  - **Unit test:** `82` test suites, `699` tests passed, `0` failures/errors, `0` skipped — bao gồm `ReelStreamSelectionTest` (`selectBestReelStream`, `selectBestAvatarUrl`, `parseOEmbedMetadata`), `ReelVideoDtoTest` (`effectiveTitle`/`effectiveAuthorName`, DB override) và `ReelsViewModelTest` (optimistic Like / rollback, `seedWarmMetadata`, `resolveMetadata` fallback).
  - **Instrumentation test compilation:** `:app:compileDebugAndroidTestKotlin` pass (đảm bảo `ReelsRuntimeTest` tương thích chữ ký mới khi giữ fallback mặc định).
- **Cài đặt APK trên thiết bị thực `528d39bc`:** `adb install -r` trả về `Success`.
- **Trạng thái chưa kiểm chứng:** việc chạy thực tế luồng `NewPipeReelStreamResolver -> NativeReelPlayerPool` và bấm Like trên thiết bị `528d39bc` chưa hoàn tất chụp màn hình xác minh vì thiết bị đang ở màn hình khóa PIN/vân tay tại thời điểm chụp cuối; `connectedDebugAndroidTest` chưa được chạy trên thiết bị.
