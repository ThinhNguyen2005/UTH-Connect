# UTH-Connect — Đối chiếu nguồn kết nối ngày 07/12/2026

> Snapshot lịch sử ngày 07/12. Xem [cập nhật ngày 08/12](2026-12-08-final-validation.md) cho push, PR, CI và môi trường mới; các trạng thái dưới đây không phải trạng thái hiện tại.

Đây là checkpoint audit, chưa phải báo cáo nghiệm thu cuối. Không có cập nhật trạng thái Jira, gửi comment, push, merge hoặc thao tác production trong lần đối chiếu này.

## Jira: phạm vi đầy đủ

Đã truy vấn `assignee = currentUser() ORDER BY key ASC`, nhận 35 ticket, `isLast=true`. Đã phân loại theo nội dung và task cha: 19 ticket UTH-Connect; 16 ticket ngoài phạm vi (KAN-24 đo Wi-Fi; KAN-122 và KAN-169–180 Canteen ERP; KAN-213/214 ChatSocket). Không phát hiện ticket UTH-Connect mới ngoài danh sách người dùng giao.

Đã đọc Description/AC và truy vấn comments riêng cho đủ 19 ticket với maxResults=100; mọi kết quả comments có isLast=true. Trạng thái nguồn trước/sau audit giống nhau: 12 Done/Closed, 2 In Progress, 5 To Do. Trạng thái Jira không đồng nghĩa đã kiểm thử lại trên HEAD hiện tại.

| Ticket | Nội dung | Jira hiện tại | Số comment |
|---|---|---|---|
| [KAN-32](https://nguyenthinhk52005.atlassian.net/browse/KAN-32) | Phụ trách Module Xác thực & Hồ sơ sinh viên (Authentication & Profile). | Done | 0 |
| [KAN-42](https://nguyenthinhk52005.atlassian.net/browse/KAN-42) | [AUTH-1][31/10] Mở rộng StudentProfile, UserRole và uthVerified (chặn tích hợp) | Done | 0 |
| [KAN-43](https://nguyenthinhk52005.atlassian.net/browse/KAN-43) | [AUTH-2][31/10] Hoàn thiện đăng nhập, hồ sơ, session và unit tests | Done | 0 |
| [KAN-54](https://nguyenthinhk52005.atlassian.net/browse/KAN-54) | [AUTH-1.1] Nâng cấp StudentProfile và enum UserRole | Done | 0 |
| [KAN-55](https://nguyenthinhk52005.atlassian.net/browse/KAN-55) | [AUTH-1.2] Chuẩn studentId và push hợp đồng cho Events, Check-in | Done | 0 |
| [KAN-56](https://nguyenthinhk52005.atlassian.net/browse/KAN-56) | [AUTH-2.1] LoginValidator, SignInUseCase và session | Done | 0 |
| [KAN-57](https://nguyenthinhk52005.atlassian.net/browse/KAN-57) | [AUTH-2.2] ProfileScreen, verified/organizer badge và logout | Done | 0 |
| [KAN-58](https://nguyenthinhk52005.atlassian.net/browse/KAN-58) | [AUTH-2.3] Test Auth và Profile ViewModel ít nhất 6 ca | Done | 1 |
| [KAN-75](https://nguyenthinhk52005.atlassian.net/browse/KAN-75) | [Auth3-1] Đăng nhập thật bằng Google & email @ut.edu.vn (Firebase Auth) | Closed | 0 |
| [KAN-85](https://nguyenthinhk52005.atlassian.net/browse/KAN-85) | [QA-AUTH] Kiểm thử đăng nhập, xác thực email và đặt lại mật khẩu với backend thực | Closed | 0 |
| [KAN-95](https://nguyenthinhk52005.atlassian.net/browse/KAN-95) | [CAMPUS-DIRECTORY] Xây dựng màn hình Tra cứu Cơ sở & Danh bạ UTH | Done | 0 |
| [KAN-102](https://nguyenthinhk52005.atlassian.net/browse/KAN-102) | [OBSERVABILITY] Cấu hình Firebase Crashlytics & Remote Config cho Android | In Progress | 1 |
| [KAN-108](https://nguyenthinhk52005.atlassian.net/browse/KAN-108) | [CORE/MEDIA] Tích hợp Thư viện Coil 3 & Xây dựng Tiện ích Nén ảnh WebP Client-side | Done | 0 |
| [KAN-116](https://nguyenthinhk52005.atlassian.net/browse/KAN-116) | [UX-REPORT] Đề xuất UX/UI, phân quyền 4 role, đối chiếu app–web (Thời khóa biểu, Sự kiện, Chợ sách) và viết báo cáo | To Do | 0 |
| [KAN-183](https://nguyenthinhk52005.atlassian.net/browse/KAN-183) | Triển khai tính năng Reels cho UTH-Connect | In Progress | 0 |
| [KAN-190](https://nguyenthinhk52005.atlassian.net/browse/KAN-190) | Web TypeScript/SSR, Kiểm chứng SQL Migrations & Đồng bộ Tài liệu | To Do | 0 |
| [KAN-195](https://nguyenthinhk52005.atlassian.net/browse/KAN-195) | [OBSERVABILITY] Thiết lập và publish tham số Remote Config trên Firebase Console (uthconnect-d4d91) | To Do | 0 |
| [KAN-196](https://nguyenthinhk52005.atlassian.net/browse/KAN-196) | [OBSERVABILITY] Nghiệm thu thực tế Crashlytics UID/Role và Kill-switch Remote Config trên APK Release | To Do | 0 |
| [KAN-201](https://nguyenthinhk52005.atlassian.net/browse/KAN-201) | [WEB-QA] Hoàn thiện trạng thái Guest trên Shell/AdminGuard, tách <title> Portal vs Admin & /settings/security | To Do | 2 |

Các comment ảnh hưởng quyết định:

- KAN-58, comment 10147: ghi nhận 31 AuthViewModelTest + 6 ProfileViewModelTest tại SHA 89c46e5d; PR #16 đã merge và Android CI 47786719848 thành công. Đây là bằng chứng lịch sử, không phải lần chạy mới trên các nhánh local.
- KAN-102, comment 10076: code/Release CI đã được Leader ghi nhận; thiếu nghiệm thu Console UID và kill-switch. KAN-195/196 là điều kiện để đưa KAN-102 về In Review. Không lấy code PASS thay cho runtime PASS.
- KAN-201, comments 10084/10087: yêu cầu guard trang tạo sự kiện/thông báo từng được bổ sung, sau đó đã xác nhận hoàn thành trong bản phân tách bốn role. Phần còn lại là Guest/hydration, AdminGuard UI, metadata và security settings.
- KAN-190: không có comment mới; AC vẫn yêu cầu xóa explicit any, tách books/admin reports, SSR bốn route, chạy chuỗi migration sạch và đồng bộ tài liệu. Các số 26 any/62 migration trong mô tả là mốc cũ.

## Phụ thuộc đã đọc

KAN-188, KAN-189, KAN-197, KAN-198 đều đang Done và do thành viên khác phụ trách. Chỉ đọc, không chỉnh sửa ticket.

- KAN-190 mô tả thứ tự khuyến nghị KAN-188/190 trước KAN-189. Trạng thái hiện tại cho thấy 188/189 đã Done; vẫn phải dùng code main thực tế khi tích hợp.
- KAN-197 quản lý versionCode/versionName động và mapping Release.
- KAN-198 quản lý Analytics/BOM và sự kiện không chứa PII.
- KAN-102 yêu cầu tập trung Console/Release acceptance, tránh thay đổi trùng Gradle/workflow nếu không cần thiết. Bản fail khi thiếu Firebase config ở nhánh local phải được review riêng, không được coi là đã tích hợp cùng 197/198.

## GitHub

Nguồn: repository ThinhNguyen2005/UTH-Connect; tìm PR theo author AnhPhu2306 (all, limit100) trả 10 PR, trong đó #93 là Canteen ERP và bị loại khỏi phạm vi. Không tìm thấy PR riêng của AnhPhu2306 cho KAN-190/201 trong kết quả này; không tạo PR trùng.

- [PR #105](https://github.com/ThinhNguyen2005/UTH-Connect/pull/105): open, remote head 6fdfa8d4067a4a3c427fe17e128f992552817e1e. Hai review CHANGES_REQUESTED. Review Leader ngày 04/12 có đủ 3 blocker (migration trùng, BottomBar padding, đồng bộ main) và 6 warning (onReady, immutable, tokens, Community lặp, psql path, seed/playback). Không có inline review thread trong kết quả công cụ; điều đó không xóa yêu cầu trong review body.
- [PR #129](https://github.com/ThinhNguyen2005/UTH-Connect/pull/129): open, head 69c5b97c341be3e62b3d206db1f2412c64f1849d, CHANGES_REQUESTED. Đã đọc danh sách 11 file và patch của books/moderation/reports/users. Cả bốn file trùng phạm vi KAN-190. Phải giữ mobile cards, bộ lọc và responsive classes của Đức khi tích hợp; không được dùng file local để ghi đè toàn bộ.
- PR #129 review yêu cầu giữ security Zalo/HTTPS từ #127, xử lý nullable campus, button a11y và mobile layout. #127 đã nằm trong main theo Git log.
- PR #68 (Observability), #71 (Media), #16 và #4 (Auth) có thông tin merged trong kết quả tìm PR. PR đóng #1/#35/#36/#61 không được mặc định là merged khi kết quả không cung cấp merged_at.

`git fetch origin` thành công, xác nhận main = f21d61a939d33275b3c8767a58a64157c8b41b22. Metadata base SHA từ công cụ PR trả về các mốc lịch sử khác nhau; dùng Git refs làm baseline code.

Các workflow push trên đúng SHA main trên, đọc qua GitHub connector:

| Workflow | Run | Kết quả |
|---|---|---|
| Static Analysis & Code Quality | [47808618350](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47808618350) | completed / success |
| Android CI | [47808618475](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47808618475) | completed / success |
| Android release APK | [47808618446](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47808618446) | completed / success |

Đây không phải CI cho các commit local chưa push, không xác nhận APK đã cài trên máy thật, SHA-256 APK hay Crashlytics runtime.

## Thay đổi local mới trong lần tiếp tục

Nhánh feature/kan190-web-ssr-type-audit:

| Commit | Nội dung | Bằng chứng |
|---|---|---|
| 509daf2a | Chặn phản hồi sự kiện/đăng ký cũ cập nhật account/event mới; khóa join trùng | 100 test, tsc/lint/build PASS; docs/qa-evidence/kan190/2026-12-07-event-detail-session.md |
| 6f46ba4b | Xóa 10 explicit any cuối trong admin books/moderation | AST 78 file: 0 any; 100 test, tsc/lint/build PASS; 2026-12-07-explicit-any-zero.md |
| 29c91514 | Tách báo cáo 549 → 270 dòng; xử lý lỗi CSV, khóa xuất trùng, sửa cột profile | 107 test, 0 fail/skip; tsc/lint/build PASS; AST 81 file: 0 any; 2026-12-07-admin-reports.md |

Các báo cáo chi tiết nằm trên worktree KAN-190; không mặc định các commit đó có trên nhánh tài liệu này hoặc main. Build web dùng cấu hình public placeholder, không chứng minh backend thật.

## Còn phải thực hiện

- KAN-190/201: tích hợp local giữa hai nhánh, kiểm thử browser/session/RLS/role thật; kiểm tra phối hợp PR #129; SQL sạch và migration history; hoàn tất đối chiếu tài liệu.
- KAN-183: tích hợp main mới nhất, kiểm tra lại 9 finding trên SHA tích hợp; DB QA sạch và playback/âm thanh thực tế. Xác nhận của người dùng rằng migration Reels chưa áp dụng shared QA đã có; không suy rộng sang các migration trùng khác.
- Android local vẫn thiếu JDK hợp lệ theo chẩn đoán trước; các test mới của Campus/Gradle chưa được chạy. CI main xanh không thay thế kết quả đó.
- Chưa có công cụ Firebase trong danh sách hiện tại để đọc template/version của uthconnect-d4d91. KAN-195/196 và nghiệm thu KAN-102 còn CHƯA THỰC HIỆN; không publish hay bật maintenance trên môi trường dùng chung.
- Báo cáo KAN-116 Word/Markdown hiện có chưa có toàn bộ ảnh/video và nghiệm thu thực tế mới. Báo cáo tổng hợp Word/Markdown cuối cùng còn phải hoàn thiện.
- Chưa thực hiện push, reviewer re-review, nghiệm thu của Leader hoặc đóng Jira. Không có ticket nào được đánh dấu hoàn tất bởi agent trong audit này.
