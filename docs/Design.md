# UTH Connect — Design Document

> **Tên sản phẩm:** *UTH Connect* — thống nhất theo `rootProject.name`, `applicationId = com.giathinh.uthconnect` và `app_name` trong `res/values/strings.xml`. Tên cũ *UTH Campus* / *CampusHub* không dùng trong code, tài liệu hay UI.
> **Nền tảng:** Android (Kotlin, Compose), Supabase và Web Portal/Admin. Firebase được chọn cho vận hành di động; xem trạng thái thực tế ở README.
> Tài liệu này mô tả **cái gì** và **vì sao**. Các quy định mới trong revision 2026-12-12 là chuẩn đích chờ áp dụng/kiểm chứng qua PR, không phải báo cáo code đã triển khai.

**Bộ tài liệu và quyền ưu tiên khi mâu thuẫn — revision 2026-12-12 (đề xuất chuẩn hóa)**

| Phạm vi quyết định | Nguồn chân lý duy nhất theo phạm vi |
|---|---|
| Nghiệp vụ, quyền, phạm vi, NFR, quyết định sản phẩm | `docs/Design.md` |
| Ranh giới tầng, kiến trúc kỹ thuật, cách viết code, kiểm thử kỹ thuật | `docs/CODING_STANDARDS.md` |
| Màu, typography, spacing, radius, motion, token và hợp đồng component | `docs/Design-system.md` (Android + quy ước Web ở mục 11) |
| Luồng, bố cục nghiệp vụ, accessibility, tương tác và UX acceptance | `docs/UI-UX.md` |
| Định hướng thẩm mỹ Web Portal/Admin; anti-pattern thị giác | `docs/web/ANTI_AI_DESIGN_SYSTEM.md` (không override token, UX hoặc bảo mật) |
| Chi tiết feature, API và AC đã được phê duyệt | `README.md` (không tự mở rộng scope) |
| Cây repo thực tế và quyền sở hữu file | `docs/process/REPO_TREE.md` (phải tuân ranh giới tầng của Coding Standards) |
| Quy trình Git, PR, quyền push/merge | `docs/process/GIT_WORKFLOW.md` |

**Quy tắc áp dụng:** `MUST` = bắt buộc, vi phạm chặn merge trong phạm vi thay đổi; `SHOULD` = mặc định khuyến nghị, ngoại lệ có lý do/test; `MAY` = tùy nhu cầu. Từ “bắt buộc/cấm” tương đương MUST/MUST NOT. Bảo mật, quyền truy cập, tính đúng dữ liệu và accessibility không bị hạ để đạt thẩm mỹ. Yêu cầu thay đổi scope/token/architecture đã chốt phải được người có thẩm quyền duyệt, cập nhật đúng nguồn chân lý và ghi PR/ADR; không tự chọn file có lợi khi xung đột. Code/migration/lockfile và CI là bằng chứng **hiện trạng**, không tự trở thành chuẩn thiết kế. Nếu code lệch chuẩn, ghi nhận gap, xử lý trong phạm vi được giao hoặc lập issue; không sửa tài liệu để che vi phạm. Những quyết định phiên bản, test, rollout trong phần lịch sử phải được kiểm tra lại trước khi khẳng định hiện trạng.

---

## 1. Tổng quan

### 1.1. Vấn đề
Sinh viên UTH đang dùng Facebook, Zalo, Google Sheet và giấy tờ rời rạc cho những việc rất cụ thể của trường: đăng ký/điểm danh sự kiện CLB, nhớ lịch học và deadline, tìm trọ, tìm đồ thất lạc, đi chung xe. Các nền tảng này quá rộng, thiếu xác thực "đúng sinh viên UTH" và không có số liệu cho ban tổ chức.

### 1.2. Mục tiêu
- Một app **hẹp nhưng dùng thật** cho cộng đồng UTH, thay cho bản "mạng xã hội đa năng" cũ (tin tức đại trà, thể thao, giải trí đã bị loại bỏ vì trùng với app báo có sẵn).
- Mọi tài khoản đều **xác thực là sinh viên/giảng viên UTH**.
- Có **admin dashboard** để duyệt nội dung, quản lý báo cáo và xem thống kê (điểm nhấn khi demo với doanh nghiệp).

### 1.3. Ngoài phạm vi (Non-goals)
- Không làm tin tức tổng hợp, không làm feed mạng xã hội kiểu Facebook.
- Không xử lý thanh toán trong app ở giai đoạn đầu.
- **Không tích hợp API hệ thống đào tạo của trường**: chỉ nhập tay hoặc import từ ảnh/PDF do người dùng cung cấp (khác với "kết nối cổng thông tin điện tử").
- Không làm iOS trong học kì này.

---

## 2. Người dùng & vai trò

| Vai trò | Mô tả | Quyền chính |
|---|---|---|
| **Student** | Sinh viên UTH | Xem/đăng ký sự kiện, dùng các module, đăng bài trong module |
| **Organizer** | Người đại diện CLB/đoàn hội | Tạo sự kiện, quét QR điểm danh, xem thống kê sự kiện của mình |
| **Lecturer** | Giảng viên | Truy cập chức năng được cấp quyền |
| **Admin** | Quản trị hệ thống | Duyệt Organizer, kiểm duyệt nội dung, xem báo cáo, khóa tài khoản |

Vai trò `student`, `organizer`, `lecturer`, `admin` được kiểm soát trên Supabase bằng dữ liệu phân quyền, RPC và RLS; không tin giá trị role do client tự gửi. Các migration trong `supabase/migrations/` là nguồn đối chiếu hiện trạng.

**Web desk — quyền đã mô tả trong Anti-AI Playbook bản trước và menu hiện có (cần đối chiếu policy thực tế):** Admin có khu quản trị hệ thống; Organizer có khu sự kiện của mình; Organizer/Lecturer được phép soạn thông báo theo scope được cấp ở route thông báo, lịch sử gửi cá nhân dành cho Admin theo tài liệu cũ. Đây không phải quyền mới hay xác nhận backend đang thực thi đầy đủ. Nếu route, guard, role filter và RLS/RPC không khớp, ghi finding và đối chiếu ma trận quyền được duyệt; không tự mở rộng quyền bằng refactor UI.

---

## 3. Phạm vi sản phẩm & Roadmap

Ứng dụng chia thành các **module độc lập** (feature module), cùng dùng chung Auth, Profile, Notification, Design System.

Ghi chú nhãn: `docs/Design.md` (file này) là nguồn của **thứ tự giai đoạn**; `README.md` mục 3 mô tả chi tiết bài toán/API/tiêu chí nghiệm thu cho từng module và dùng cùng nhãn P0–P2 như bảng dưới.

| Giai đoạn | Module | Nhãn trong `README.md` | Mục tiêu | Ghi chú |
|---|---|---|---|---|
| **MVP (Phase 1)** | Auth + Profile (xác thực UTH) | 3.1 nền | Nền tảng cho mọi thứ | Bắt buộc |
| | **Sự kiện / CLB + QR check-in** | 3.1 `P0` | Module lõi để demo | Xem mục 4 |
| | Admin Dashboard (duyệt Organizer, xem thống kê) | — | Có sản phẩm "doanh nghiệp" | |
| **Phase 2** | Thời khóa biểu + Deadline tracker + nhóm học chung | 3.3 `P1` | Dùng hằng ngày | Nhắc lịch bằng local notification (`WorkManager`) |
| **Phase 3** | Đồ thất lạc (Lost & Found) | 3.4 `P1` | Nhỏ, demo trực quan | Ảnh + vị trí trong khuôn viên |
| **Backlog** | Ghép trọ / bạn ở ghép | 3.2 `P2` | Cần xác thực và kiểm duyệt kỹ | Rủi ro nội dung cao |
| | Chợ sách/giáo trình cũ + chat (từ bản cũ) | 3.6 `P2` | Có thể port lại từ repo cũ | Dùng chung listing engine với ghép trọ |
| | Ghép xe đi chung | 3.5 `P2` | Cần cân nhắc an toàn người dùng | |

> **Nguyên tắc:** chỉ bắt đầu module kế tiếp khi module trước đã đạt Definition of Done (mục 10). Module nào đang làm dở mà trễ milestone thì cắt bớt tính năng trong module đó, **không** mở thêm module mới.

---

## 4. Module lõi (MVP): Sự kiện / CLB + QR check-in

### 4.1. User stories
**Student**
- Xem danh sách sự kiện sắp diễn ra, lọc theo CLB/thời gian.
- Đăng ký / hủy đăng ký sự kiện (có giới hạn số lượng).
- Nhận nhắc nhở trước giờ diễn ra.
- Mở **vé QR** của mình để check-in.
- Xem lịch sử tham gia.

**Organizer**
- Tạo/sửa/hủy sự kiện (tên, mô tả, địa điểm, thời gian, số lượng, ảnh bìa).
- Xem danh sách đăng ký.
- Quét QR của sinh viên để điểm danh, xem kết quả ngay (hợp lệ / trùng / hết hạn / chưa đăng ký).
- Xuất thống kê tham gia (CSV).

**Admin**
- Duyệt yêu cầu trở thành Organizer, ẩn/xóa sự kiện vi phạm.

### 4.2. Luồng check-in

1. Sinh viên đã xác minh MSSV và đăng ký mở vé; app gọi RPC `issue_ticket_qr` để lấy mã vé có chữ ký server.
2. Organizer quét mã và gọi RPC `check_in_ticket_qr`; server kiểm tra chữ ký, quyền, đăng ký và thời gian sự kiện trước khi ghi `attendance`.
3. Server từ chối quét trùng; app hiển thị kết quả hoặc lỗi và cho phép tải lại. Danh sách điểm danh dùng pull-to-refresh/smart polling, chưa có WebSocket Realtime toàn app.

Migration `20261104000000_stable_ticket_qr.sql` hiện cấp QR ổn định, không tự hết hạn sau 60 giây. Ảnh chụp QR có thể được chia sẻ; cần cân nhắc rủi ro này và xác minh vận hành trên staging trước khi triển khai thực tế.

### 4.3. Trường hợp biên cần xử lý
- Mất mạng ở cửa vào: báo lỗi rõ và cho quét lại khi kết nối phục hồi; hàng đợi offline chỉ là phương án tương lai, chưa coi là đã có.
- Quét trùng hai lần → báo "đã điểm danh", không ghi thêm.
- Sự kiện bị hủy/đổi giờ sau khi đã đăng ký → thông báo cho người đã đăng ký.
- Đăng ký vượt số lượng (race condition) → dùng transaction phía server.
- Lệch đồng hồ thiết bị → mọi so sánh thời gian dựa trên **server time**.
- Camera bị từ chối quyền → fallback nhập mã 6 số (luồng không bị bế tắc).
- QR in trên giấy/vải cho sự kiện không cần đăng ký trước → tách sang chế độ "check-in mở", không bắt buộc có `registration`.

---

## 5. Kiến trúc

### 5.1. Tổng thể

```mermaid
flowchart LR
  UI[Android Compose] --> Domain[Domain contracts]
  Data[Data implementations] --> Domain
  Data --> SB[Supabase Auth, REST, PostgreSQL/RLS, Storage]
  Web[Web Portal/Admin] --> SB
  UI -. Vận hành dự kiến .-> Firebase[Crashlytics, Performance, Remote Config, FCM]
```

- **Clean Architecture + Feature Packaging** (cấu trúc package đã dựng ở mục 5.1.1; cấu trúc Gradle đa module đích ở `README.md` mục 7.2; quy ước code chi tiết ở `docs/CODING_STANDARDS.md` mục 3).
- **MVVM + UDF đã dựng sườn và có slice mẫu:** tab Tiện ích đi đủ một chiều `UiState → Screen → Action → ViewModel → UseCase → Repository` (`presentation/utilities/`), ViewModel do **Hilt** dựng. Các module khác giữ 5 trách nhiệm nền tảng của slice đó; feature phức tạp được chia package theo Coding Standards mục 3.2, không giới hạn số file.
- **UDF:** Screen nhận `UiState`, phát `Action`; ViewModel giữ trạng thái nghiệp vụ/UI cấp màn hình; UI giữ state trình bày cục bộ. Screen **không** gọi repository.
- **Offline-first ở mức vừa đủ:** Room có thể lưu dữ liệu thời khóa biểu; các luồng khác phải nêu rõ khả năng offline và lỗi mất mạng, không mặc định hỗ trợ offline.

### 5.1.1. Cấu trúc package đã dựng (ảnh chụp lịch sử; đối chiếu repo) (`app/src/main/java/com/giathinh/uthconnect/`)

```
com/giathinh/uthconnect/
├── MainActivity.kt                  # single activity, @AndroidEntryPoint — điểm vào DI
├── UTHConnectApplication.kt         # @HiltAndroidApp — gốc của SingletonComponent
├── core/
│   └── designsystem/
│       ├── theme/                   # Color.kt · Type.kt · Dimens.kt · Theme.kt
│       └── component/               # UthComponents.kt · UthStatusBadge.kt
├── data/
│   ├── repository/                  # implementation thật (repository, remote, local)
│   └── di/                          # <Module>DataModule.kt — @Binds của riêng từng module
├── domain/
│   ├── model/                       # data class thuần Kotlin, không import Android
│   ├── repository/                  # interface — UI không biết implementation
│   └── usecase/                     # một nghiệp vụ một file, `@Inject constructor`, `suspend` + `Result<T>`
└── presentation/
    ├── navigation/                  # UthDestination.kt (4 tab) · UthApp.kt (Scaffold + NavHost)
    └── home/ · schedule/ · utilities/ · profile/
```

**Sườn một module trong `presentation/<module>/`** — 5 trách nhiệm nền tảng theo slice `utilities/`; đây là mẫu nhỏ, không phải số lượng file bắt buộc:

| File | Vai trò | Ràng buộc |
|---|---|---|
| `<Module>Screen.kt` | render `UiState`, phát `Action` | stateless; không `hiltViewModel()`, không repository |
| `<Module>Route.kt` | nối ViewModel với Screen | chỗ duy nhất chạm `hiltViewModel()`; NavHost gọi file này |
| `<Module>ViewModel.kt` | `@HiltViewModel` + `@Inject constructor`, giữ `StateFlow<UiState>`, điều phối UseCase | không `Context`/`Modifier`/resource ID giao diện; `_uiState` private |
| `<Module>UiState.kt` | data class bất biến hoặc sealed state, mặc định = trạng thái an toàn theo nghiệp vụ | loading ≠ empty; thất bại bằng enum, không bằng chuỗi |
| `<Module>Action.kt` | sealed interface ý định người dùng | không chứa dẫn đường giữa các tab |

Không còn file factory: `AppContainer` + `CompositionLocal` DI + `ViewModelFactory` đã bị xoá khi chuyển sang Hilt. Binding interface→impl nằm trong `data/di/<Module>DataModule.kt` của chính module (`@Binds`), UseCase chỉ cần `@Inject constructor`.

**Chiều phụ thuộc bắt buộc:** `presentation → domain ← data`, và trong `presentation`: `Route → ViewModel → UseCase`. `domain` không import `androidx` (chỉ thêm `javax.inject`), không phụ thuộc SDK/backend; `presentation` gọi use case theo hợp đồng domain, không biết implementation repository.

Một feature mới cần xác định hợp đồng và trách nhiệm: (1) model/repository interface/use case ở `domain` khi có nghiệp vụ/dữ liệu mới (tái sử dụng hợp đồng hiện có nếu phù hợp), (2) implementation/datasource ở `data` khi có nguồn dữ liệu mới, (3) các trách nhiệm `Screen/Route/ViewModel/UiState/Action` trong `presentation/<module>/` (phân package khi phức tạp theo Coding Standards mục 3.2), (4) `data/di/<Module>DataModule.kt` với `@Binds` nếu có interface repository — **không** đăng ký ở file DI chung nào, (5) unit test ViewModel theo mẫu `UtilitiesViewModelTest` (new trực tiếp bằng fake, không cần rule Hilt) + `@Preview` cho các trạng thái áp dụng, light/dark, (6) token/component dùng lại từ `core/designsystem` — không tự khai màu/`.dp` riêng.

Phạm vi file từng người được tạo/sửa: `docs/process/REPO_TREE.md` mục 3–5.

### 5.2. Tech stack

| Lớp | Công nghệ |
|---|---|
| UI | Jetpack Compose, Material 3, Navigation Compose **type-safe** (`composable<T>`) |
| DI | Hilt `2.60.1` + KSP (version kiểm tra catalog; tài liệu cũ chưa đồng nhất) — **đã vào code** (`@HiltAndroidApp` · `@AndroidEntryPoint` · `@Binds` · `@HiltViewModel`) |
| Serialization | Kotlin serialization plugin (`2.4.21`) + `kotlinx-serialization-json 1.13.0` — **đã vào code** cho route `@Serializable` |
| Async | Kotlin Coroutines + Flow |
| Local | Room, DataStore |
| Backend | Supabase Auth, PostgreSQL/RLS, REST/RPC, Storage |
| Mobile ops (định hướng) | Firebase Crashlytics, Performance, Remote Config, FCM Topics |
| Web | Next.js App Router + TailwindCSS, Vercel; hiện dùng Next.js 14, mục tiêu 15 |
| Quét / tạo QR | CameraX + ML Kit Barcode Scanning; ZXing cho phía sinh mã vé |
| Test | JUnit, MockK, Turbine, Compose UI Test, Supabase staging |
| Crash & hiệu năng | Firebase Crashlytics, Macrobenchmark (cold start) |
| CI | GitHub Actions (build, lint, unit test) |

> **Trạng thái:** Firebase mobile ops, nén WebP/Coil 3 và Next.js 15 là quyết định đích; kiểm tra dependency và triển khai thực tế trước khi coi là hoàn thành. Xác minh hạn mức và chi phí của nhà cung cấp trước phát hành.

### 5.3. Xác thực "là người UTH"
- Đăng nhập bằng email trường (tên miền do trường cấp) và xác minh email.
- Kiểm tra tên miền ở **server** (blocking function hoặc security rule), không chỉ ở client.
- Chi tiết tên miền/quy tắc cụ thể: *cần xác nhận với trung tâm quản lý email của trường*.
- **Fallback khi trường không cấp email:** duyệt tay bằng mã số sinh viên trong Admin Dashboard (xem mục 11).

---

### 5.4. Kiến trúc Web Portal và Admin Console (chuẩn đích)

Web dùng kiến trúc feature-first, App Router và adapter/provider hiện có. Tách route/layout khỏi UI nghiệp vụ, data access, validation và policy. Chi tiết cấu trúc/import ở `docs/CODING_STANDARDS.md` mục 14; không tự thêm framework, đổi Next.js, Supabase, Refine hoặc cấu trúc triển khai.

- Portal là không gian self-service: tra cứu, thao tác cá nhân, ưu tiên mobile, khả năng khám phá nội dung. Admin/Organizer/Lecturer desk là không gian vận hành: tra cứu nhanh, xử lý danh sách, kiểm duyệt, lọc và hành động theo quyền.
- Cả Android và Web dùng cùng hợp đồng dữ liệu, vai trò, trạng thái nghiệp vụ và chính sách truy cập; không bắt buộc dùng cùng component hoặc cùng bố cục pixel. Route, menu và nhãn không được tự cấp quyền.
- Không mở rộng danh sách tính năng chỉ vì tham khảo một dashboard mẫu. Khi nghiệp vụ/quyền thay đổi, có ma trận role × action × resource/ownership và AC tương ứng trước khi code.
- Mục tiêu kiến trúc: high cohesion, low coupling, explicit ownership, dependency acyclic, testability; tách Gradle module hoặc package mới theo lợi ích đo được, không chia lớp rỗng.

### 5.5. Quản trị quyết định kiến trúc

Thay đổi ranh giới tầng, cơ chế auth/state/cache, schema/RPC, public API, dependency chủ đạo hoặc theme toàn sản phẩm phải có quyết định được duyệt và ADR ngắn: context, constraints, lựa chọn thay thế, quyết định, trade-off, migration, rollback, test. Chọn thư mục ADR theo repo; nếu chưa có, đề xuất `docs/adr/`. Không coi một bản refactor là đã nghiệm thu nếu chưa có build/test thực tế.

Mỗi feature có owner, public entry point và boundary; cập nhật `REPO_TREE.md` khi di chuyển package/file dùng chung. Refactor cơ học và thay đổi behavior/UI nên tách commit/PR nếu có thể review độc lập. Không ép migration toàn repo trong PR sửa lỗi nhỏ; ghi nợ có owner, issue và tiêu chí hoàn tất.

---

## 6. Mô hình dữ liệu (Supabase PostgreSQL)

Các migration trong `supabase/migrations/` mô tả schema và là nguồn kiểm tra hiện trạng. Các bảng lõi gồm `profiles`, `events`, `registrations`, `attendance`, `notifications`, `schedules`, `grades`; migration bổ sung có `lost_found`, `housing_posts` và `user_roles`.

- Supabase Auth xác định người dùng; hồ sơ và vai trò được kiểm soát qua quyền/RLS ở server.
- Đăng ký và điểm danh dùng RPC; `attendance` dùng khóa `(event_id, user_id)` để chống trùng. Không cho client tự quyết quyền.
- Storage cho media theo chính sách truy cập tương ứng; ảnh được định hướng nén WebP tối đa 1280px, chất lượng 80% trước upload, dùng Coil 3 để hiển thị khi được triển khai.
- Các ý tưởng backlog không mặc nhiên là bảng đã tồn tại. Đối chiếu migration và chính sách triển khai tại môi trường đích.

## 7. Bảo mật & Quyền riêng tư

- **Supabase RLS và Storage policies** theo nguyên tắc từ chối mặc định; kiểm thử quyền và RPC trên môi trường staging. Quyền được thực thi ở tài nguyên/thao tác phía tin cậy, không chỉ ẩn menu, `AdminGuard`, role trên client hoặc middleware.
- Kiểm tra identity đã xác thực, action, đối tượng và ownership/phạm vi tổ chức cho mọi read/write/export; kiểm thử truy cập trực tiếp bằng URL/API với từng role và tài khoản khác. Không đưa service-role/secret vào browser/APK.
- Các thao tác quản trị nhạy cảm cần audit trail theo policy được duyệt (actor, action, resource, thời gian server, kết quả; trước/sau khi cần, redaction dữ liệu nhạy cảm). RLS không tự tạo audit log; không tuyên bố ghi log tất cả khi chưa có kiểm chứng.
- Kiểm tra validation phía server, replay/idempotency và race condition đối với mutation quan trọng; không dựa vào disable nút để đảm bảo an toàn. Không log token, mật khẩu, OTP hoặc dữ liệu cá nhân thừa. Dùng dữ liệu test được cấp phép; không dùng production để thử phá hủy.
- Student chỉ đọc/ghi hồ sơ và đăng ký của chính mình.
- Organizer chỉ sửa sự kiện thuộc tổ chức đã được duyệt của mình.
- Không lưu mật khẩu, khóa bí mật hay `google-services.json` thật trong repo công khai (dùng file mẫu và CI secrets).
- Chỉ thu thập dữ liệu tối thiểu; ảnh và vị trí (ở các module sau) cần xin quyền runtime rõ ràng.
- Có chức năng **báo cáo nội dung** và quy trình xử lý trong Admin Dashboard.
- Ảnh giấy tờ trong Lost & Found: làm mờ số CCCD/tên trước khi cho phép đăng.

---

## 8. Bản đồ màn hình

### 8.1. Khung điều hướng 5 vị trí (`presentation/navigation/UthDestination.kt`)

```
Trang chủ      → HomeDestination      → 4 vùng tối giản theo docs/Design-system.md mục 4.15 (Top Bar + 1 Hero + 4 Quick Actions + Bảng tin)
Lịch           → ScheduleDestination  → lịch học + sự kiện + deadline theo dải 7 ngày
Quét QR (giữa) → ScannerDestination   → nút squircle nổi #15BEC3 ở giữa thanh đáy, mở máy quét điểm danh
Tiện ích       → UtilitiesDestination → lưới 2 cột 8 tiện ích (Sự kiện, Vé QR, Trọ, Sách, Đồ thất lạc, Sự cố, Cơ sở, Cài đặt)
Cá nhân        → ProfileDestination   → hồ sơ xác thực + vé + khu vực quản lý theo vai trò (Organizer/Lecturer/Admin)
```

Màn **Cài đặt** (thông báo, ngôn ngữ EN/VI, giao diện Hệ thống/Sáng/Tối) nằm **dưới tab Tiện ích** (`UtilitiesDestination.Settings`), không phải tab Cá nhân.

Con số **5 vị trí (4 tab + 1 nút QR trung tâm)** giữ đúng chuẩn khuyến nghị của Google ("three to five destinations of equal importance") và tránh phình 6 tab như bản cũ. Các màn chi tiết (`events/EventsNavigation.kt`, `tickets/TicketsNavigation.kt`, `housing/...`) mở qua graph con của module, không cộng thêm entry vào `UthDestination`.

Route là **type-safe**: 5 destination là `@Serializable object` (không tham số), không còn chuỗi phẳng. NavHost đăng ký bằng `composable<T>`, chọn tab dùng `popUpTo(start) + saveState/restoreState + launchSingleTop` để mỗi tab giữ trạng thái riêng và không xếp chồng bản sao. Tab đang chọn suy ra bằng `NavDestination.hasRoute(T::class)` từ `currentBackStackEntry`, không so chuỗi và không nhân bản sang biến state riêng.

Trạng thái theo từng tab so với sườn MVVM mục 5.1.1 (đối chiếu code ngày 05/11/2026):

| Tab | Đã có | Còn thiếu |
|---|---|---|
| Tiện ích | đủ 5 file MVVM, **graph con đã dựng** (`UtilitiesNavigation.kt`: Học phí · Điểm RLL · Cơ sở · Cài đặt), 11 unit test, lưới two-tone | nguồn dữ liệu vẫn là repository tĩnh trong `data/` (`StaticUtilityModuleRepository`, học phí/ĐRL sample) — chưa nối Firebase/Supabase |
| Trang chủ | đủ 5 file (`HomeAction/Route/Screen/UiState/ViewModel`) | nội dung sự kiện vẫn là placeholder khi build không bật Supabase |
| Thời khóa biểu | đủ 5 file; **màu/shape/typography đã token-hoá toàn bộ** (05/11); tiết học đến từ `TimetableUseCase` + `InMemoryTimetableRepository` | danh sách sự kiện trong màn vẫn là `sampleEvents()`; `Timetable.deadlines` **chưa có UI**; bộ lọc nhóm sự kiện đặt sai tầng (filter trong Screen); chưa có nhánh Error |
| Cá nhân | đủ 5 file + luồng auth thật theo ghi nhận lịch sử (đăng nhập, Google SSO, quên mật khẩu, xác minh MSSV, đổi vai trò; sinh trắc học là ghi nhận cũ, không tự khôi phục phương thức đã loại khỏi Auth UI) | — |

### 8.2. Màn hình nghiệp vụ khi module vào code

```
Auth (đã dựng 05/11):   Identifier-first → Login / Register / Verify Email / Quên mật khẩu / Google SSO
Trong tab Trang chủ:    EventList → EventDetail → Register
Trong tab Cá nhân:      MyTickets → TicketQr (QR vé) · ProfileNavRow → Vé
Trong tab Cá nhân*:     OrganizerEvents → EventEditor → AttendanceScanner → EventStats
Trong tab Tiện ích:    Cài đặt (thông báo · ngôn ngữ EN/VI · giao diện) — đã dựng và có hiệu lực thật
Trong tab Tiện ích:    Học phí · Điểm RLL · Cơ sở (màn con của graph tiện ích)
Trong tab Tiện ích:    Events · LostFound (ô lưới đã bật) — Books · Housing · RideShare (ô lộ trình)
(*) chỉ hiện với Organizer
```

**Màn còn thiếu so với spec** (báo cáo khoảng trống 05/11/2026, chi tiết ở `docs/sessions/2026-11-05_schedule_colors_and_settings_locale.md` mục 4): Deadline tracker (domain có `Deadline` + `DeadlinePriority`, UI chưa nối), OCR nhập lịch, **Admin Dashboard** (README xếp MVP-bắt buộc), EventStats cho Organizer, màn chi tiết Đồ thất lạc, và ô `UtilityModuleId.TIMETABLE` vẫn `enabled = false` trong khi tab Thời khóa biểu đã tồn tại.

Wireframe từng màn hình: `README.md` mục 4. Giao diện tuân theo `docs/Design-system.md`; Figma là nguồn tham chiếu cho bố cục, **không** được override các token tương phản đã đo.

---

## 9. Yêu cầu phi chức năng

- **Hiệu năng:** màn hình danh sách hiển thị dữ liệu cache dưới 1 giây khi mở lại; phân trang danh sách; cold start p90 ≤ 2 s.
- **Độ tin cậy:** check-in có phản hồi rõ ràng trong 2 giây ở điều kiện mạng bình thường; crash-free sessions ≥ 99.5 %.
- **Khả năng tiếp cận:** theo `docs/Design-system.md` mục 6 — touch target ≥ 48.dp, TalkBack, font scale tới 200 %, không truyền trạng thái chỉ bằng màu.
- **Đa ngôn ngữ:** Tiếng Việt (mặc định) và Tiếng Anh; mọi chuỗi nằm trong `res/values{,-en}/strings.xml`.
- **Web accessibility:** WCAG 2.2 AA cho các luồng thuộc phạm vi phát hành; keyboard, focus, screen reader, reflow và zoom theo UI-UX. Android dùng các tiêu chí tương ứng và target riêng 48dp, không tuyên bố chứng nhận WCAG native tự động.
- **Web performance:** mục tiêu Core Web Vitals ở p75 của dữ liệu thực tế khi đủ mẫu: LCP ≤ 2.5s, INP ≤ 200ms, CLS ≤ 0.1; đo theo nhóm mobile/desktop và route phù hợp. Không coi Lighthouse lab là field percentile; admin chưa đủ mẫu dùng benchmark lab có cấu hình công bố, ghi rõ chưa có RUM. Phân trang và giới hạn payload; đánh giá regression theo tác vụ thay vì chỉ điểm Lighthouse.
- **Web discoverability:** chỉ index route public có giá trị, có metadata/canonical/sitemap theo phạm vi. Portal cá nhân, auth callback và admin không index; noindex không thay authorization. Không tự mở dữ liệu sinh viên vì SEO/GEO.
- **Hỗ trợ thiết bị:** `minSdk = 31` (Android 12) như `app/build.gradle.kts`; compileSdk theo version catalog/build thực tế (hai bản tài liệu trước ghi 37 và 37.1 khác nhau), targetSdk 36 theo ghi nhận trước; xác minh trước khi chỉnh. Muốn hỗ trợ Android 8–11 phải hạ `minSdk` có chủ đích và kiểm thử lại quyền camera/thông báo.

---

## 10. Kiểm thử & Phát hành

- **Definition of Done** cho một tính năng: TODO checklist hoàn tất; unit test cho logic nghiệp vụ pass; `@Preview` Android cho trạng thái áp dụng và light/dark; Web có kiểm tra browser, responsive, a11y và luồng chính; chuỗi EN/VI theo locale được hỗ trợ (Android bắt buộc cả hai); security rules + test cập nhật nếu đụng dữ liệu; build CI xanh. Evidence và gate kỹ thuật theo Coding Standards mục 15; gate UX theo UI-UX mục 13.
- **Nhánh:** `main` luôn build được; làm việc trên `feature/<module>-<tên>` theo `docs/process/GIT_WORKFLOW.md`, merge bằng Pull Request có review. Không push thẳng vào `main`/`develop`.
- **Build cục bộ trên máy RAM thấp:** nếu Kotlin daemon báo "paging file is too small", chạy `gradlew :app:assembleDebug "-Pkotlin.compiler.execution.strategy=in-process"`.
- **Phát hành:** APK debug/release đính kèm GitHub Releases cho giảng viên cài thử; có thể thêm Firebase App Distribution.

---

## 11. Rủi ro & phương án

| Rủi ro | Mức | Giảm thiểu |
|---|---|---|
| Phạm vi phình to (bài học từ bản cũ) | Cao | Làm theo roadmap mục 3, chỉ mở module mới khi module trước đạt DoD |
| QR ổn định có thể bị chia sẻ qua ảnh chụp | Cao | Đánh giá giải pháp chống gian lận; không khẳng định QR tự hết hạn (mục 4.2) |
| Khó có người dùng thật để demo | Trung bình | Hợp tác 1–2 CLB chạy thử một sự kiện thật |
| Nội dung vi phạm (module trọ, xe) | Cao | Để backlog, cần kiểm duyệt + xác thực trước khi mở |
| Không có email trường để xác thực | Trung bình | Duyệt tay qua mã số sinh viên trong dashboard |
| Thiết bị cũ không tương thích API 31 | Thấp | Thống kê thiết bị của nhóm thí sinh trước khi chốt minSdk |

---

## 12. Câu hỏi còn mở

1. Chốt **module MVP** là Sự kiện/CLB + QR check-in — **đã chốt** (mục 4); nếu đổi phải cập nhật cả `README.md`.
2. Có dùng được email trường để xác thực không, tên miền cụ thể là gì?
3. Phân công 6 người trong nhóm (bạn + 5 bạn): mỗi người một `feature/<module>-<tên>`; module nào cho ai, thời gian học kì doanh nghiệp còn lại bao nhiêu (để cắt phạm vi cho vừa).
4. Admin Dashboard trong repo cũ dùng công nghệ nào, giữ lại hay viết mới?
5. Có CLB nào sẵn sàng làm đối tác chạy thử không?
6. Khi nào cần thay QR ổn định bằng cơ chế chống chia sẻ mạnh hơn và kiểm thử trên staging?
7. Nhận diện UTH Teal đã chốt theo Design System; Android Roboto và Web Inter/system-ui theo nền tảng. Không khôi phục palette cũ. Nếu thay font cần đánh giá metric, accessibility và quyết định được duyệt.


## 13. Tài liệu tham chiếu cho quyết định mới

- [Android architecture](https://developer.android.com/topic/architecture) — khuyến nghị UDF, separation of concerns; chiều dependency của UTH là quyết định dự án.
- [Next.js App Router](https://nextjs.org/docs/app) — routing và server/client boundary; đối chiếu phiên bản cài đặt.
- [OWASP Authorization](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html) — kiểm tra quyền ở mỗi request, least privilege, deny by default.
- [WCAG 2.2](https://www.w3.org/TR/WCAG22/) và [Core Web Vitals](https://web.dev/articles/defining-core-web-vitals-thresholds/) — mục tiêu NFR.
