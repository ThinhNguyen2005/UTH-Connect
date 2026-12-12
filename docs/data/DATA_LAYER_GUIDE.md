# Hướng dẫn Data Layer UTH Connect

Tài liệu này mô tả implementation hiện tại. Interface nghiệp vụ nằm trong
`domain/repository/`; implementation và Hilt bindings nằm trong
`data/repository/` và `data/di/`. UI đi theo luồng
`Route → ViewModel → UseCase → Repository`; Screen không gọi repository trực tiếp.

## Backend đang được build

`app/build.gradle.kts` hiện mặc định `useSupabase=true`, `useMockData=false`, đồng
thời yêu cầu Supabase URL và publishable key có tiền tố `sb_publishable_`.
Build không cấu hình các giá trị này sẽ dừng ở bước kiểm tra Gradle. Ví dụ
PowerShell từ thư mục gốc:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest `
  -PuseSupabase=true -PuseMockData=false `
  -PsupabaseUrl=https://YOUR-PROJECT.supabase.co `
  -PsupabasePublishableKey=sb_publishable_YOUR_KEY
```

Chỉ dùng URL/key của staging hoặc môi trường được phép. Publishable key không
thay thế RLS; không đưa `service_role`/secret key vào ứng dụng. Hướng dẫn migration,
bootstrap tài khoản và nghiệm thu staging ở [`../../supabase/README.md`](../../supabase/README.md).

## Luồng dữ liệu thực tế

- `SupabaseRestClient` là transport REST/GoTrue dùng `HttpURLConnection`,
  `kotlinx.serialization`, bearer token và publishable key. Repository gọi
  PostgREST tables/RPC; không phải Firebase SDK.
- Hilt modules hiện bind các interface cho Auth, User, Events, Tickets,
  Attendance Roster, Lost & Found, Schedule, Grades, Notifications và Announcements
  tới implementation Supabase. Ví dụ: `AuthDataModule`,
  `EventsDataModule`, `TicketDataModule` và
  `AttendanceRosterDataModule`.
- Auth gồm email/MSSV và Google token exchange. `PreferencesSessionRepository`
  điều phối khôi phục/lưu phiên; `SupabaseRestClient` giữ access credentials trong
  bộ nhớ và có đường lưu refresh token qua `SecureSessionStore` khi chính sách
  remember cho phép. Vì vậy không nên mô tả mọi phiên như luôn in-memory-only.
- Cụ thể, đăng nhập bằng mật khẩu truyền lựa chọn `rememberMe` từ UI vào
  `SignInUseCase` (giá trị UI mặc định hiện là `true`). Khi bật, `SecureSessionStore`
  mã hóa **UUID người dùng + refresh token** bằng AES-GCM với khóa trong Android
  Keystore trước khi lưu vào SharedPreferences. Lúc mở lại ứng dụng, client làm
  mới token và repository tải lại profile từ Supabase; token không được coi là
  danh tính đã xác minh chỉ vì được lưu trên máy. Khi không bật Remember Me,
  access credentials chỉ tồn tại trong phiên bộ nhớ. `AuthViewModel` hiện gọi
  `SignInWithGoogleUseCase` không truyền `remember`, vì vậy Google SSO dùng mặc
  định `remember = false` (phiên in-memory). Đăng xuất xóa phiên đã lưu; đăng
  nhập sinh trắc học vẫn bị vô hiệu hóa.
- Đăng ký sự kiện, quản lý sự kiện và check-in dùng RPC được migration định nghĩa.
  Vé QR hiện là mã ổn định có chữ ký server. Scanner kiểm tra quyền, sự kiện,
  đăng ký và chống check-in trùng; QR không tự hết hạn sau 60 giây.
- Schedule, grades, notifications và profile có Supabase repositories, nhưng
  việc có implementation không chứng minh dữ liệu production đã được nạp hoặc
  staging đã nghiệm thu.
- Phân biệt hai interface liên quan lịch học:
  `ScheduleRepository` được Hilt bind đến `SupabaseScheduleRepository`, đọc bảng
  `schedules` theo **thứ trong tuần**. Schema chưa có ngày họp lớp thực tế,
  nên `getScheduleByDate(date)` hiện kiểm tra cú pháp ngày rồi trả danh sách rỗng;
  không được suy diễn một buổi học theo tuần thành lịch học của ngày cụ thể.
  `TimetableRepository` lại được bind đến `LocalAccountTimetableRepository`:
  `Timetable.sessions` chưa có dữ liệu trường xác thực, còn deadline người dùng
  tự nhập được lưu trong SharedPreferences trên **thiết bị hiện tại**, tách theo
  Supabase UUID; chưa đồng bộ đa thiết bị hay lên Supabase.
- `UtilitiesDataModule` vẫn bind danh mục tiện ích tĩnh, học phí và điểm rèn
  luyện về repository báo chưa khả dụng, cài đặt về `PreferencesSettingsRepository`.
  Không mô tả các mục này như đã được tích hợp API học vụ.
- Fake, in-memory, static và Firebase repositories còn trong source tree. Tuy
  nhiên Gradle hiện từ chối `useMockData=true` hoặc `useSupabase=false`; sự tồn tại
  của các class đó không đồng nghĩa mock/Firebase build đang khả dụng.

## Ranh giới domain và UI

Khi thêm luồng dữ liệu:

1. Khai báo/điều chỉnh model và repository contract trong `domain/`.
2. Implement thao tác trong `data/repository/` và bind bằng Hilt ở module của feature.
3. Dùng `Flow` cho trạng thái theo dõi và `suspend`/`Result` cho thao tác một lần,
   theo contract hiện có của repository tương ứng.
4. Chuyển kết quả thành `UiState` trong ViewModel. Phân biệt loading, empty,
   content và error; không giả định network data là fixture.
5. Thêm migration/RLS/RPC khi thay đổi schema hoặc quyền; cập nhật tests và chạy
   kiểm tra staging phù hợp với thay đổi.

Không dùng tên hàm hay model trong tài liệu này làm hợp đồng thay thế source code.
Interface Kotlin, Hilt binding và migration mới nhất mới là căn cứ khi triển khai.

## Giới hạn đã biết

- `LocalAccountTimetableRepository.addDeadline/completeDeadline` đang nuốt lỗi
  `saveDeadlines` và vẫn cập nhật `StateFlow`. UI có thể hiển thị đã lưu dù
  ghi xuống thiết bị thất bại. **Đây là khoảng cách cần sửa trong code**, không
  phải hành vi hợp lệ để giảm yêu cầu về độ bền dữ liệu. Yêu cầu đích: thao tác
  lưu phải có kết quả lỗi tường minh, cập nhật UI sau khi ghi thành công và có
  test cho lỗi I/O, chuyển tài khoản, khởi động lại.
- `SupabaseScheduleRepository.getScheduleByDate` chỉ là khoảng trống chức năng;
  muốn lịch theo **ngày** phải có academic calendar/dated meetings đáng tin cậy
  và kiểm thử học kỳ, kỳ nghỉ, tuần học, trước khi nối dữ liệu vào UI.
- Firebase Auth/Firestore implementations và demo fixtures còn lưu trong source,
  dù build hiện khóa sang Supabase. Cần quyết định riêng có gỡ bỏ chúng hay khôi
  phục cấu hình demo; tài liệu không khẳng định chúng đang được dùng lúc chạy.
- Hạ tầng Firebase Crashlytics, Performance, Remote Config, FCM Topics, nén WebP
  và Coil 3 là quyết định kiến trúc; kiểm tra dependencies và wiring thực tế trước
  khi coi từng hạng mục đã triển khai.
- Chỉ build/test cục bộ không xác nhận migration đã áp dụng, RLS đúng trên project,
  Google OAuth đã cấu hình, hay deployment production hoạt động.
- Các sai lệch cần nâng cấp code/migration và mức ưu tiên nằm tại
  [`../reports/DATA_CODE_ALIGNMENT_AUDIT.md`](../reports/DATA_CODE_ALIGNMENT_AUDIT.md).

## Web Admin — từ điển metric vận hành

Nguồn truy vấn hiện tại là `web/src/utils/operationsDashboard.ts`. Web dùng
Supabase browser client với phiên người dùng; hàm `is_admin()` xác nhận vai trò
trước khi tải và RLS vẫn là ranh giới phân quyền thực thi. Mỗi metric lỗi được
trả thành trạng thái `error`, không đổi thành số 0. `attemptedAt` là thời điểm
kết thúc lần gọi hiện tại, không phải thời điểm refresh thành công gần nhất; UI
chỉ nên giữ thời điểm thành công trước đó trong state cục bộ khi snapshot có dữ
liệu dùng được. `authorization` phân biệt admin, bị từ chối và không xác minh
được do lỗi RPC. Tệp migration chỉ chứng minh
hợp đồng trong source; cần xác nhận trạng thái áp dụng và RLS trên môi trường
đích riêng.

| ID / nhãn | Nguồn và công thức | Phạm vi, thời gian, làm mới | Drill-down / giới hạn |
|---|---|---|---|
| `accounts` / Tài khoản | `profiles`; exact count các hồ sơ hiện có | Snapshot hiện tại; refresh thủ công hoặc khi vào trang | `/admin/users`; chưa mở sẵn bộ lọc |
| `roleDistribution` / Phân bố vai trò | `profiles.role`; exact count riêng cho `student`, `organizer`, `lecturer`, `admin` | Phân bố vai trò hiện tại theo profile; không lấy từ `user_roles` | `/admin/users`; chưa deep-link bộ lọc. `user_roles` có thể lệch role chính hiện tại |
| `eligibleStudents` / Sinh viên đủ điều kiện xác minh | `profiles`; `role = 'student'` | Mẫu số hiện tại; loại vai trò không phải student | Không đại diện cohort lịch sử |
| `verifiedStudents` / Sinh viên đã xác minh MSSV | `profiles`; `role = 'student' AND student_id_verified = true` | Cùng mẫu số role student hiện tại | Có thể hiển thị tỷ lệ với `eligibleStudents` nếu mẫu số khác 0; không dựng funnel lịch sử |
| `pendingVerification` / Chờ xác thực MSSV | `student_verification_requests`; `status = 'PENDING'` | Backlog hiện tại; không bị date range thay đổi | `/admin/users?verification=PENDING` mở đúng bộ lọc chờ MSSV |
| `oldestPendingAt` / Yêu cầu chờ lâu nhất | `student_verification_requests`; `status = 'PENDING'`, `created_at` tăng dần, đọc tối đa một dòng | Thời điểm tạo của yêu cầu PENDING hiện cũ nhất; null khi hàng đợi rỗng | Không gọi là SLA/overdue vì chưa có ngưỡng |
| `upcomingEvents` / Sự kiện sắp diễn ra | `events`; `status = 'PUBLISHED' AND start_at >= now` | Snapshot theo thời điểm tải; `start_at` là `timestamptz` | Chưa có worklist lọc tương ứng ở URL; đây không phải số sự kiện được tạo trong kỳ |
| `eventCapacity` / Sức chứa sự kiện sắp tới | Tối đa 8 dòng `events` PUBLISHED có `start_at >= now`, sắp tăng dần theo `start_at,id`; dùng `current_registered` và `max_participants` | Cửa sổ danh sách có giới hạn 8 sự kiện kế tiếp. `current_registered` được backfill theo REGISTERED và cập nhật bởi RPC đăng ký/hủy; registrations hủy không được tính. `max_participants = 0` là không giới hạn. Occupancy = registered/capacity khi capacity > 0; giá trị quá 100% và số chỗ âm được giữ nguyên | `/admin/events`; chỉ là các sự kiện kế tiếp trong cửa sổ hữu hạn, không khẳng định xếp hạng toàn bộ sự kiện. Không hiển thị attendance: hiện không có aggregate phía DB an toàn; tải toàn bộ attendance để đếm có thể không giới hạn |
| `unresolvedIncidents` / Sự cố chưa xử lý | `incident_reports`; status thuộc `SUBMITTED`, `ACKNOWLEDGED`, `IN_PROGRESS`, `REOPENED` | Backlog snapshot; không tự phân loại SLA | `/admin/incidents?status=OPEN` mở đúng nhóm trạng thái chưa xử lý |
| `housing-moderation` / Tin trọ chờ duyệt | `housing_posts`; `status = 'PENDING'` | Backlog snapshot; quy trình duyệt dùng RPC hiện có | `/admin/moderation?tab=pending` mở đúng tab chờ duyệt |
| `housing-reports` / Tin trọ có báo cáo | `housing_posts`; `report_count > 0` | Exact count theo cùng điều kiện tab “Có báo cáo” của trang kiểm duyệt; gồm tin có 1, 2 hoặc từ 3 báo cáo. `report_count` chỉ tăng khi có báo cáo từ người dùng duy nhất; từ 3 thì trạng thái tự chuyển sang `HIDDEN_BY_REPORTS` | `/admin/moderation?tab=reported` mở đúng tab. Không chỉ đếm trạng thái đã ẩn |
| `newAccounts` / Tài khoản mới | `profiles.created_at`; exact count trong khoảng | Kỳ chọn gồm hai ngày địa phương; khoảng trước có cùng số ngày để so sánh | Dữ liệu tạo hồ sơ, không phải lượt đăng ký Auth trực tiếp; không dựng chuỗi bucket |
| `activeRegistrations` / Đăng ký còn hiệu lực được ghi nhận | `registrations.registered_at`; exact count với `status = 'REGISTERED'` | Kỳ chọn; chỉ các dòng đang còn hiệu lực ở lúc đọc. Không phải lịch sử mọi lần đăng ký/hủy | Không suy ra chuyển trạng thái; `/admin/events` chưa nhận bộ lọc URL |
| `incidentsSubmitted` / Báo cáo sự cố được tạo | `incident_reports.created_at`; exact count, mọi trạng thái hiện tại | Kỳ chọn; khoảng trước có cùng số ngày để so sánh | Là số hồ sơ được tạo, không phải số sự cố còn mở hay thời gian xử lý |

Ngày bắt đầu và ngày kết thúc do người dùng chọn đều bao gồm theo lịch
`Asia/Ho_Chi_Minh`; truy vấn dùng `[start, day-after-end)` sau khi đổi sang UTC.
Metric hiện tại về backlog/account/event không bị kỳ lọc làm thay đổi. So sánh kỳ
trước là exact count độc lập, không suy ra trạng thái lịch sử.

Các truy vấn dùng `count: 'exact'` và `head: true`, nên không tải hàng loạt bản
ghi hay dữ liệu cá nhân về trình duyệt. Một số cột thời gian (như
`profiles.created_at` và `registrations.registered_at`) chưa có index dành riêng
cho cửa sổ dashboard trong migration đã kiểm tra. Không thêm index khi chưa có
query plan hoặc bằng chứng tải; cần đo hiệu năng trên staging nếu dữ liệu lớn.
Dashboard hiện không tuyên bố audit log, technical health, tỷ lệ đọc/gửi thông
báo, trạng thái moderation sách, attendance rate hay xu hướng theo ngày vì chưa
có nguồn/aggregate đã xác minh cho các chỉ số đó.
