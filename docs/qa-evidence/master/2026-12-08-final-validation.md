# UTH-Connect — Final validation / push checkpoint

Ngày 08/12/2026 (Asia/Bangkok). Đây là báo cáo để review code và bằng chứng, **không phải READY TO MERGE hoặc nghiệm thu Done**.
Baseline `origin/main`: `f21d61a939d33275b3c8767a58a64157c8b41b22`.

## Push và PR

| Task | Branch | Local SHA | Remote SHA | Tests | Push | PR / review | CI | Còn thiếu |
|---|---|---|---|---|---|---|---|---|
| KAN-183 | feature/reels-youtube-shorts | 2b68afe5f418b04d1e51cd1c4a298fdc45c3a825 | 2b68afe5f418b04d1e51cd1c4a298fdc45c3a825 | Android gates PASS tái dùng output; SQL fixture 22 nhóm PASS | PASS exit 0 | #105 CLOSED, chưa merge; giữ đóng theo người dùng | NOT RUN trên 2b68afe5 | W06, ảnh/playback, app E2E và full migration |
| KAN-190 | feature/kan190-web-ssr-type-audit | 691d41145af3a8639900df475b907a3baf97edbf | 691d41145af3a8639900df475b907a3baf97edbf | tsc/lint/build + 107 test PASS | PASS | #130 Draft, clean | 3 workflow SUCCESS | Shared SQL history, live RLS/browser; phối hợp PR #129 |
| KAN-201 | feature/kan201-web-qa-anhph | 7a9da6883ad8034711695832a2d46f2216ad3993 | 7a9da6883ad8034711695832a2d46f2216ad3993 | tsc/lint/build + 74 test PASS | PASS | #131 Draft, clean | 3 workflow SUCCESS | Bốn role trên browser/backend QA |
| KAN-95 | feature/kan95-campus-exact-addresses | 7b085a6a | NOT PUSHED | PENDING Android run | PENDING | Chưa tạo | NOT RUN | Maps/Dialer và xác nhận cách ghi địa chỉ |
| KAN-102 | feature/kan102-analytics-audit | 8b577918 + sửa configuration cache | NOT PUSHED | Negative Release PASS; Debug PENDING | PENDING | Chưa tạo | NOT RUN | Release config thật, Firebase runtime |
| KAN-116 | feature/kan116-master-qa-report | Commit chứa báo cáo này | PENDING | Markdown/DOCX validation PENDING | PENDING | Chưa tạo | NOT RUN | QA thủ công / Leader nghiệm thu |
| KAN-195 | Không tạo branch mới | N/A | N/A | BLOCKED | N/A | Jira chưa đổi | N/A | Đọc template và publish QA được cấp quyền |
| KAN-196 | Không tạo branch mới | N/A | N/A | BLOCKED | N/A | Jira chưa đổi | N/A | Release thật, thiết bị, UID/role và kill-switch |

PR: [#105](https://github.com/ThinhNguyen2005/UTH-Connect/pull/105), [#130](https://github.com/ThinhNguyen2005/UTH-Connect/pull/130), [#131](https://github.com/ThinhNguyen2005/UTH-Connect/pull/131).

**Phân biệt PR #105 và branch:** lệnh `git push origin feature/reels-youtube-shorts` đã thành công. GitHub branch bằng local `2b68afe5`; PR đã đóng vẫn giữ head snapshot `6fdfa8d4`. Không tuyên bố PR head đã đổi. Mô tả PR đã cập nhật SHA mới và 9 findings; không reopen, tạo PR thay thế, force push hoặc merge. Các run xanh cũ trên `6fdfa8d4` không chứng minh CI cho `2b68afe5`.

CI KAN-190: [Android](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47849344062), [release workflow](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47849344228), [static](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47849344094).
CI KAN-201: [Android](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47963494408), [release workflow](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47963494032), [static](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47963494175).
“Android release APK” chạy trên PR là PR validation, không phải bằng chứng signed production APK.

## Phạm vi Jira: đủ 19 ticket

Nguồn AC/comments: connector ngày 07/12, không phải truy vấn mới ngày 08/12. Không thay đổi trạng thái Jira. 12 Done/Closed, 2 In Progress, 5 To Do. Done lịch sử không đồng nghĩa nghiệm thu lại trên HEAD hôm nay.

| Ticket | Nội dung | Jira snapshot 07/12 | Số comment |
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


## Kiểm thử và phạm vi bằng chứng

- Reels: Gradle 07/12 tại e8a7d7f3 (main đã merge): Detekt, Spotless, testDebugUnitTest, assembleDebug, assembleRelease, assembleDebugAndroidTest PASS, 4m51s, 144 task (142 up-to-date). XML 08/12: 670 test, 0 failure/error/skip. Không đổi Android sau đó. 7/7 instrumentation là lịch sử. Lint mới: NOT RUN trong đợt push này.
- SQL Reels: PostgreSQL 18 fixture cô lập, localhost, 22 nhóm PASS, gồm 40 toggle đồng thời. Runtime script hiện tại đã chạy. Temp raw output không còn ngày 08/12, kết quả ở transcript; không tạo log thay thế giả.
- Web KAN-190/201: test thực thi ngày 07/12, code không đổi sau đó; build 32 trang. Tích hợp riêng hai branch: 108 test PASS, tsc/lint/build PASS. Cấu hình placeholder chỉ dùng cho build; không chứng minh QA backend thật.
- Các thay đổi Reels gồm cd9a2e77, merge e8a7d7f3 và 2b68afe5 (test output override + evidence). Không squash/rewrite commit đã push.
- Android môi trường: đã tìm JBR 21 / SDK hợp lệ; không thêm đường dẫn cá nhân vào repo. ADB ngày 08/12 không có thiết bị.
- File Firebase thật đã kiểm tra project/package bằng kết quả boolean, không in key/config. Không stage credentials. Không khởi tạo/publish dữ liệu production.

## Reels: 9 review findings

| Finding | Kết quả | Bằng chứng / giới hạn |
|---|---|---|
| B01 sync main | PASS | e8a7d7f3; main là ancestor |
| B02 migration | PASS phần Reels | 20261206000000_reels_demo.sql duy nhất; người dùng xác nhận chưa áp dụng shared QA |
| B03 BottomBar | IMPLEMENTED | LocalUthBottomBarPadding; ảnh thiết bị NOT RUN |
| W01 lifecycle | IMPLEMENTED + unit evidence | ready/player trước RESUMED gate; resume/dispose guard |
| W02 immutable | IMPLEMENTED | ImmutableList/Set và @Immutable |
| W03 design tokens | IMPLEMENTED | ReelPlayerMinimum, ReelDescriptionMaxHeight, UthDimens |
| W04 Community | IMPLEMENTED | Bỏ lặp ở News; giữ ba segment, SaveableStateHolder và badge |
| W05 PostgreSQL | PASS fixture | PATH hoặc REELS_TEST_PSQL, PostgreSQL 18 đã chạy |
| W06 Shorts/playback | OPEN / NOT RUN | Ba video 16:9 vẫn draft; chưa xác minh 3–5 Shorts 9:16 và âm thanh thật |

## App–Web / RBAC

Xem [báo cáo KAN-116](../kan116/KAN-116-App-Web-QA-2026-12-07.md) và DOCX cùng tên: đủ Thời khóa biểu, Sự kiện, Chợ sách và Student/Lecturer/Organizer/Admin. Event management thuộc Organizer/Admin; Lecturer/Admin phát hành thông báo. Books ownership theo backend, không suy ra Admin được sửa mọi tin. Main còn Client Component, bản SSR nằm ở PR #130 chưa merge. Web thiếu route schedule là chênh lệch chức năng cần quyết định phạm vi, không tự tạo tính năng ngoài task.

## Rủi ro và nghiệm thu còn thiếu

| Mức | Vấn đề | Thao tác cần tiếp theo |
|---|---|---|
| Cao | Full migration chưa PASS; bốn nhóm timestamp trùng lịch sử: 20261107000000 x2, 20261108000000 x2, 20261114000000 x3, 20261117000000 x2 | DB owner cung cấp history QA; không tự rename các file đã áp dụng. Fixture Reels không thay thế full chain. |
| Cao | Firebase runtime KAN-102/195/196 chưa nghiệm thu | Cấp quyền QA/read template; dùng thiết bị và APK Release thật. Không bật kill-switch production. |
| Trung bình | Reels W06 + app playback/E2E còn thiếu; PR đóng | Giữ PR đóng; thu video dọc hợp lệ và ảnh/audio trước khi xin nghiệm thu theo quyết định tiếp theo của owner. |
| Trung bình | PR #129 chồng phạm vi admin books/moderation/reports/users với KAN-190; head đã đổi d76bf46c ngày 08/12 | Đối chiếu lại bản mới khi tích hợp; không ghi đè branch người khác. |
| Trung bình | KAN-95 AC ghi địa giới cũ, website hiện tại dùng phường mới | Giữ chuỗi Jira được giao; owner quyết định thay yêu cầu nếu muốn dùng địa giới mới. |
| Nhẹ | Cảnh báo deprecated/unused và JVM Metaspace trong Android build | Ghi nhận theo output, không coi warning là test failure; không sửa lan sang task khác. |

Các bước tay: Maps/Dialer; browser bốn role và ownership; screenshot schedule/events/books; crash test tạm QA kiểm Supabase UID/user_role rồi xóa code test; Remote Config force_update_min_version, maintenance_mode và update_url trong QA, Publish, xác nhận fetch/activate/cache, trả giá trị ban đầu; signed Release từ trusted CI; quản trị Firebase giới hạn API key package/SHA-1, xem App Check và rotation. Không sửa lịch sử chung chứa google-services.json. Phương án filter-repo chỉ là kế hoạch phối hợp quản trị, chưa thực hiện.

KAN-195/196 BLOCKED vì chưa có Firebase connection/ủy quyền template và thiết bị. KAN-116 còn NOT RUN các ca runtime trong ma trận; chưa xin final approval hoặc chuyển Done. Không gửi thông báo riêng cho Leader trong phiên này.
