# Kế hoạch Kiến trúc & Triển khai Toàn diện: Observability, Media & Web Deployment — UTH Connect

> **Mã tài liệu:** `PLAN-2026-ARCH-01`  
> **Phiên bản:** 2.1 (Bổ sung điều kiện an toàn telemetry, check-in và triển khai SSR)  
> **Ngày cập nhật:** 08/11/2026  
> **Trạng thái:** Cập nhật kế hoạch; chỉ bắt đầu từng hạng mục sau khi các tiêu chí kiểm chứng tương ứng được chốt  
> **Phạm vi:** Android App (`app/`), Web Portal (`web/`), Dữ liệu (`Supabase`), Giám sát (`Firebase`), Triển khai (`Vercel`)

---

## 1. Bối cảnh & Tầm nhìn Kiến trúc Lai (Hybrid Architecture)

Hệ thống **UTH Connect** được định hình theo mô hình kiến trúc lai hiện đại:
* **Supabase Cloud (PostgreSQL, GoTrue Auth, Storage)**: Đóng vai trò là "Trái tim dữ liệu" và quản lý phân quyền (RBAC/RLS) cho sinh viên, giảng viên và quản trị viên.
* **Firebase (Google Mobile Services)**: Đảm nhận hạ tầng vận hành di động chuẩn mực (Mobile Ops) gồm báo cáo lỗi chuyên sâu (Crashlytics) và phân tích hành vi (Analytics).
* **Vercel Cloud**: Hạ tầng triển khai Web Portal & Admin Dashboard Next.js SSR. Chi phí và giới hạn sử dụng phụ thuộc gói hiện hành, chính sách nhà cung cấp và mức dùng thực tế; cần xác minh trước khi phát hành.

```mermaid
flowchart TD
    subgraph Client_Layer["Tầng Thiết bị & Người dùng"]
        AndroidApp["UTH Connect Mobile App\n(Kotlin, Jetpack Compose, Hilt)"]
        WebAdmin["UTH Connect Web Portal\n(Next.js 14 App Router, Refine)"]
    end

    subgraph Firebase_Ops["Firebase Cloud (Mobile Ops)"]
        Crashlytics["Firebase Crashlytics\n(Báo cáo lỗi Crash, ANR, Coroutine)"]
        Analytics["Firebase Analytics\n(Đo lưu lượng màn hình Navigation)"]
    end

    subgraph Supabase_Core["Supabase Cloud (Core Backend)"]
        PostgresDB[("PostgreSQL Database\n(Profiles, Events, LostFound, RLS)")]
        SupabaseAuth["Supabase GoTrue Auth\n(JWT, Role-Based Claims)"]
        SupabaseStorage["Supabase Storage\n(Avatar, Ảnh Lost & Found)"]
    end

    subgraph Vercel_Infra["Vercel Cloud (Web Hosting)"]
        VercelCDN["Vercel Edge Network\n(Next.js SSR; hạn mức theo gói hiện hành)"]
    end

    AndroidApp -- "Lỗi & Telemetry" --> Firebase_Ops
    AndroidApp -- "REST API / JWT" --> Supabase_Core
    WebAdmin -- "REST / RPC" --> Supabase_Core
    WebAdmin -. "Hosted on" .-> VercelCDN
```

---

## 2. Bảng Quyết định Công nghệ & Xác định Phạm vi (Architectural Guardrails)

Dưới đây là các quyết định kỹ thuật đã được cân nhắc kỹ lưỡng giữa lý thuyết và tính khả thi trên mã nguồn thực tế:

| Phân hệ / Tính năng | Giải pháp Lựa chọn | Giải pháp Bị Loại trừ | Lý do Lựa chọn & Đánh giá Rủi ro |
| :--- | :--- | :--- | :--- |
| **Lưu trữ Media (Ảnh)** | **Supabase Storage + Nén WebP Client-side** | Cloudflare R2 | Cloudflare R2 dù miễn phí băng thông nhưng **bắt buộc phải add thẻ Visa/Mastercard** để kích hoạt bucket. Chọn Supabase Storage (1 GB có sẵn) kết hợp nén ảnh WebP xuống ~100 KB giúp chứa được >10.000 ảnh mà không cần thẻ tín dụng. |
| **Hiển thị Ảnh Android** | **Coil 3 Compose** (`io.coil-kt.coil3`) | Glide / Picasso | Thư viện Coil được viết 100% bằng Kotlin Coroutines, tối ưu tuyệt đối cho Jetpack Compose và có sẵn Disk/Memory Cache giúp giảm lượt tải khi cache hit; phải đo băng thông thực tế và đối chiếu hạn mức dự án Supabase. |
| **Điểm danh & Soát vé** | **Smart Polling / Pull-to-refresh** | Supabase Realtime (WebSocket) | [`SupabaseRestClient.kt`](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/data/repository/SupabaseRestClient.kt) là HTTP REST Client thuần. Kéo thêm WebSocket engine sẽ làm phình APK, nhanh chóng cạn kiệt 200 connection pool của Supabase Free và làm nóng máy, tốn pin sinh viên. |
| **Thông báo (Notifications)** | **In-App Notifications (Bảng thông báo)** | Deep Link FCM Type-Safe | Tạm hoãn Push Notifications (FCM) để tập trung hoàn thiện tính năng cốt lõi. Bỏ qua luồng mapping Deep Link phức tạp vào Navigation. Chừa sẵn kiến trúc bảng `user_fcm_tokens` để tích hợp sau. |
| **Báo cáo sự cố** | **Firebase Crashlytics + Timber** | Tự ghi log vào DB | Crashlytics là công cụ miễn phí mạnh nhất trên Android, tự động giải mã ProGuard/R8, gom nhóm lỗi theo dòng code và thiết bị. |
| **Triển khai Web** | **Vercel** | Firebase App Hosting | Firebase App Hosting yêu cầu nâng cấp gói trả phí Blaze (cần thẻ Visa). Vercel hỗ trợ triển khai Next.js từ GitHub và SSR; cần kiểm tra hạn mức, điều kiện sử dụng và chi phí hiện hành trước khi chọn cho production. |

---

## 3. Thiết kế Kiến trúc Chi tiết từng Phân hệ

### 3.1. Phân hệ Giám sát & Báo cáo lỗi (Observability Layer)
* **Giảm dữ liệu định danh trong Analytics/CrashIdentity**: Riêng đường đi `AnalyticsTracker`/`CrashIdentity` không gửi MSSV, email, mật khẩu, access/refresh token, payload cá nhân hoặc UUID tài khoản lên Crashlytics/Analytics. Khi khởi động app, đường đi này xóa user ID Firebase Analytics và Crashlytics đã lưu trên thiết bị bởi phiên bản cũ; các lượt gửi mới không gắn UUID vào sự kiện. Quy tắc này không khẳng định các logger khác đã được kiểm tra.
* **Phân tầng Clean Architecture hiện tại**: `AnalyticsTracker` nằm trong `com.giathinh.uthconnect.domain.analytics`; `FirebaseAnalyticsTracker` nằm ở tầng data và được bind qua `AnalyticsDataModule`. `CrashIdentity` cũng thuộc data, giữ role của Crashlytics và breadcrumb màn hình. ViewModel chỉ gọi interface domain, không gọi SDK Firebase.
* **Hợp đồng GA4 và phạm vi báo cáo**: Firebase Analytics chỉ nhận tên event và tham số enum cố định. `user_role` là user-scoped custom dimension (USER property); `checkin_reason` là event-scoped custom dimension (EVENT parameter). Hai custom dimension này đã được tạo/xác minh trên GA4 property `561314271`. Giá trị `checkin_reason` giới hạn ở `expired`, `not_registered`, `network`, `other`. Không tạo custom dimension cho ID, MSSV, email, route thô hoặc nội dung người dùng.
* **Event catalog Android**: `screen_view` gửi `screen_name` và `screen_class` từ `AnalyticsScreen` có tên ổn định; `event_checkin_failed` gửi duy nhất `checkin_reason`; các event nghiệp vụ cố định gồm `uth_verification_submitted`, `uth_verification_activated`, `ticket_qr_issued`, `lostfound_posted`. Không truyền map tham số tùy ý qua domain.
* **Di chuyển phép đo**: Sau khi phát hành bản có contract này, dashboard cần dùng các tên event ổn định ở trên. App mới xóa user ID trong Firebase Analytics và Crashlytics trên thiết bị để các lượt telemetry sau không tiếp tục dùng UUID. Việc này không xóa dữ liệu đã ghi trước đó trong GA4 hoặc Crashlytics; báo cáo lịch sử vẫn giữ nguyên. So sánh dữ liệu trước/sau migration cần đánh dấu ngày phát hành và lưu ý rằng các lượt mới không còn được nối theo UUID.
* **Cấu hình Timber Logging Tree trong [`UTHConnectApplication.kt`](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/UTHConnectApplication.kt)**:
  * Bản `DEBUG`: Chạy `Timber.DebugTree()` in ra Logcat.
  * Bản `RELEASE`: Chỉ gửi log đã kiểm soát tới Crashlytics. Không chuyển log tùy ý một cách mặc định; rà soát các lời gọi `Timber` để loại dữ liệu nhạy cảm, tránh log request/response/token, và kiểm thử rằng dữ liệu nhạy cảm không xuất hiện trong event/log gửi đi.

### 3.2. Phân hệ Media & Tối ưu hóa Supabase Storage
* **Chiến lược Nén ảnh Client-side (Trước khi Upload)**:
  * Khi sinh viên chụp hoặc chọn ảnh đồ thất lạc:
    1. Downscale cạnh dài nhất về tối đa **1080px hoặc 1280px**.
    2. Nén định dạng **WebP Lossy (Chất lượng 75–80%)**.
    3. File dung lượng từ 4–6 MB sẽ giảm xuống còn **~80 KB – 120 KB**.
* **Hiển thị & Caching qua Coil 3**:
  * Tích hợp `io.coil-kt.coil3:coil-compose:3.6.3` và `io.coil-kt.coil3:coil-network-okhttp:3.6.3`.
  * Disk Cache có thể giảm băng thông khi ảnh còn trong cache và cache key/URL còn hiệu lực. Lần tải đầu, cache bị xóa hoặc URL/key thay đổi vẫn cần tải ảnh; theo dõi cache hit và tổng dung lượng tải để lập ngân sách. Không coi cache là bảo đảm không phát sinh băng thông.

### 3.3. Phân hệ Điểm danh Sinh viên (Attendance & Check-in)
* **Cơ chế Smart Polling & Pull-to-refresh**:
  * Màn hình danh sách điểm danh của Ban tổ chức ([`SupabaseAttendanceRosterRepository.kt`](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/data/repository/SupabaseAttendanceRosterRepository.kt)) duy trì cơ chế kéo để làm mới (Pull-to-refresh).
  * Khi quét QR bằng camera, app gửi RPC `check_in_ticket_qr` trực tiếp, không phụ thuộc WebSocket. Trước khi phát hành, xác minh RPC thực hiện ghi nhận nguyên tử và xử lý quét đồng thời / gửi lại sau timeout theo cách idempotent (một vé không bị check-in lặp); kiểm thử ít nhất hai request cùng vé và tình huống server đã ghi nhưng client timeout.

### 3.4. Phân hệ Thông báo & Chừa đường cho FCM Tương lai
* **Giai đoạn hiện tại (In-App Notifications)**:
  * Sử dụng màn hình Thông báo chung truy vấn dữ liệu từ bảng `notifications` trong Supabase.
* **Điểm nối kiến trúc (Future-Proof Hook)**:
  * Supabase chuẩn bị sẵn bảng `user_fcm_tokens(id, user_id, fcm_token, device_name, updated_at)`.
  * Sau này chỉ cần tạo service kế thừa `FirebaseMessagingService` để hứng token và đẩy vào bảng này mà không làm xáo trộn bất kỳ dòng code UI/Data nào của hệ thống.

### 3.5. Dọn dẹp Mã nguồn & Tránh nhầm lẫn Khái niệm
* Thêm chú thích `@Deprecated` vào [`FirestoreEventRepository.kt`](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/data/repository/FirestoreEventRepository.kt):
  ```kotlin
  @Deprecated(
      message = "Đã chuyển sang dùng SupabaseEventRepository theo kiến trúc Supabase toàn hệ thống.",
      replaceWith = ReplaceWith("SupabaseEventRepository"),
      level = DeprecationLevel.WARNING
  )
  ```
* Bật lại `alias(libs.plugins.google.services)` và thêm `firebase-crashlytics` gradle plugin trong [`app/build.gradle.kts`](file:///d:/APP/UTH-Connect/app/build.gradle.kts).

### 3.6. Quy chuẩn Triển khai Web Portal lên Vercel
* Soạn thảo tài liệu chuẩn [`docs/web/VERCEL_DEPLOYMENT_GUIDE.md`](file:///d:/APP/UTH-Connect/docs/web/VERCEL_DEPLOYMENT_GUIDE.md):
  * Root Directory: `web`.
  * Framework Preset: `Next.js`.
  * Cấu hình `NEXT_PUBLIC_SUPABASE_URL` và `NEXT_PUBLIC_SUPABASE_ANON_KEY` riêng cho Development, Preview và Production; đây là cấu hình public, không đặt service-role key ở client. Xác minh code không âm thầm dùng giá trị fallback trong production khi thiếu env.
  * Đăng ký callback URL `/auth/callback` cho từng domain preview/production trong cấu hình Supabase Auth; kiểm tra OAuth, email confirmation và luồng cookie SSR trên từng môi trường. Không đưa secret vào Git hoặc biến `NEXT_PUBLIC_*`.
  * Ghi nhận giới hạn/gói Vercel đang áp dụng và người chịu trách nhiệm theo dõi usage trước khi bật production.

### 3.7. Hồ sơ Triển khai Vercel Live Preview (Milestone M1 — 2026-11-13)
* **Vercel Project ID**: `prj_KiOeJtlZcQVKJ88sYzxX1oLkHAJQ` (`uth-connect-web`)
* **Team**: `team_HAWtY4VoL7QdsLqohTF6zZwm` (Owner: `nguyenthinhk52005-5982`)
* **Root Directory**: `web`
* **Node.js Version**: `24.x`
* **Deployments**:
  * **Preview Deployment (Branch `develop`)**:
    * Deployment ID: `dpl_9jWuihY4C1XJu3cM1NS496EJXisb`
    * Unique URL: `https://uth-connect-4ynxduvvn-nguyenthinhk52005-5982.vercel.app`
    * Branch Alias: `https://uth-connect-web-git-develop-nguyenthinhk52005-5982.vercel.app`
    * Health Status: HTTP 200 OK trên `/` và `/login`.
  * **Preview Deployment (Branch `main`)**:
    * Deployment ID: `dpl_A9tFfExfWbxe9ckDyJPvejmBPA7F`
    * Unique URL: `https://uth-connect-4l9sn55uk-nguyenthinhk52005-5982.vercel.app`
    * Branch Alias: `https://uth-connect-web-git-main-nguyenthinhk52005-5982.vercel.app`
    * Health Status: HTTP 200 OK trên `/` và `/login`.
* **Biến môi trường đã cấu hình**:
  * `NEXT_PUBLIC_SUPABASE_URL`: `https://bvxilfcctwmgmrwrncvd.supabase.co`
  * `NEXT_PUBLIC_SUPABASE_ANON_KEY`: `sb_publishable_-tCoKaUA7cXMETDFwAnOjw_Z-VOPzTo`
* **Observability Logs**: 0 runtime errors (`get_runtime_logs` & `get_runtime_errors` clean).

---

## 4. Lộ trình Triển khai 3 Giai đoạn (Phased Implementation Roadmap)

```mermaid
flowchart LR
    subgraph P1["GIAI ĐOẠN 1 (Ưu tiên số 1)"]
        direction TB
        G1["Kích hoạt Google Services\n& Crashlytics Plugin"]
        G2["Xây dựng core.telemetry\n(Analytics & Crashlytics DI)"]
        G3["Timber Tree trong UTHConnectApp"]
        G4["Deprecate FirestoreEventRepository"]
        G5["Tài liệu Vercel Deployment"]
    end

    subgraph P2["GIAI ĐOẠN 2 (Media & Storage)"]
        direction TB
        M1["Thêm Coil 3 vào libs.versions.toml"]
        M2["Tiện ích nén ảnh WebP client-side"]
        M3["Tạo Supabase Storage Bucket & RLS"]
        M4["Cập nhật LostFoundRepository có ảnh"]
    end

    subgraph P3["GIAI ĐOẠN 3 (Engagement Tương lai)"]
        direction TB
        F1["Tạo bảng user_fcm_tokens"]
        F2["Tích hợp Firebase Messaging Service"]
        F3["Edge Function gửi Push Notification"]
    end

    P1 ==> P2 ==> P3
```

---

## 5. Kế hoạch Kiểm chứng Kỹ thuật (Verification Gates)

Trước khi hoàn thành mỗi giai đoạn, hệ thống bắt buộc phải vượt qua các cửa kiểm tra tự động:

```powershell
# 1. Kiểm tra tĩnh phong cách code Kotlin và Compose rules
./gradlew detekt

# 2. Kiểm tra định dạng mã nguồn tự động
./gradlew spotlessCheck

# 3. Chạy toàn bộ Unit Tests của tầng Data và Domain
./gradlew testDebugUnitTest

# 4. Kiểm tra đóng gói build Web Portal
cd web; npm run build; cd ..
```

---
*Tài liệu này là căn cứ kiến trúc thống nhất giữa lập trình viên và trợ lý ảo, tuân thủ tuyệt đối [AGENTS.md](file:///d:/APP/UTH-Connect/AGENTS.md) và tiêu chuẩn Clean Architecture Now in Android.*
