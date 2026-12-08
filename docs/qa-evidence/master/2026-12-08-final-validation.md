# UTH-Connect — Final validation / push checkpoint

Ngày 08/12/2026 (Asia/Bangkok). Đây là báo cáo để review code và bằng chứng, **không phải READY TO MERGE hoặc nghiệm thu Done**.
Baseline đầu phiên: `f21d61a939d33275b3c8767a58a64157c8b41b22`. Main mới nhất được xác minh: `85768615f251b6f469368c75cbcfd9b863522eb1` (merge PR #129 trong lúc validation chạy). KAN-190 đã đồng bộ main mới; các kết quả Android vẫn áp dụng vì main mới chỉ thay đổi Web.

## Push và PR

| Task | Branch | Local SHA | Remote SHA | Tests | Push | PR / review | CI | Còn thiếu |
|---|---|---|---|---|---|---|---|---|
| KAN-183 | feature/reels-youtube-shorts | 2b68afe5f418b04d1e51cd1c4a298fdc45c3a825 | 2b68afe5f418b04d1e51cd1c4a298fdc45c3a825 | Android gates PASS tái dùng output; SQL fixture 22 nhóm PASS | PASS exit 0 | #105 CLOSED, chưa merge; giữ đóng theo người dùng | NOT RUN trên 2b68afe5 | W06, ảnh/playback, app E2E và full migration |
| KAN-190 | feature/kan190-web-ssr-type-audit | ea7f71105fe5460ac56bb1df4b6ee7742298ad00 | ea7f71105fe5460ac56bb1df4b6ee7742298ad00 | 113 tests, tsc/lint/build PASS; 0 any / 82 files | PASS exit 0 | #130 Open, mergeable, chưa review | PENDING trên SHA mới | Full SQL/history và live RLS/browser |
| KAN-201 | feature/kan201-web-qa-anhph | 7a9da6883ad8034711695832a2d46f2216ad3993 | 7a9da6883ad8034711695832a2d46f2216ad3993 | tsc/lint/build + 74 test PASS | PASS | #131 Open, mergeable | 3 workflow SUCCESS | Bốn role trên browser/backend QA |
| KAN-95 | feature/kan95-campus-exact-addresses | 7ef07dd8240e18f2b56a4de088e0ec6a36c2feec | 7ef07dd8240e18f2b56a4de088e0ec6a36c2feec | Detekt/Spotless, 636 test, Debug/Release PASS | PASS exit 0 | #133 Open, mergeable | 3 workflow SUCCESS | Maps/Dialer và xác nhận cách ghi địa chỉ |
| KAN-102 | feature/kan102-analytics-audit | c0523bf36d2ad9cc5b1be938486c896249615a5a | c0523bf36d2ad9cc5b1be938486c896249615a5a | Detekt/Spotless, 636 test, Debug/Release và 5 CI validator tests PASS | PASS exit 0 | #134 Open, mergeable | 3 workflow SUCCESS | Console/device, signed CI Release và đối chiếu yêu cầu cũ |
| KAN-116 | feature/kan116-master-qa-report | 34171bb3 (checkpoint trước cập nhật này) | 34171bb3 (đã xác minh push) | Markdown/DOCX PASS | PASS exit 0 | #132 Open; bản cập nhật là commit chứa báo cáo này | 3 workflow SUCCESS trên 34171bb3; commit sau cần CI mới | QA thủ công / Leader nghiệm thu |
| KAN-195 | Không tạo branch mới | N/A | N/A | BLOCKED | N/A | Jira chưa đổi | N/A | Đọc template và publish QA được cấp quyền |
| KAN-196 | Không tạo branch mới | N/A | N/A | BLOCKED | N/A | Jira chưa đổi | N/A | Release thật, thiết bị, UID/role và kill-switch |

PR KAN-102: [#134](https://github.com/ThinhNguyen2005/UTH-Connect/pull/134).

PR bổ sung: [#132](https://github.com/ThinhNguyen2005/UTH-Connect/pull/132), [#133](https://github.com/ThinhNguyen2005/UTH-Connect/pull/133).

PR: [#105](https://github.com/ThinhNguyen2005/UTH-Connect/pull/105), [#130](https://github.com/ThinhNguyen2005/UTH-Connect/pull/130), [#131](https://github.com/ThinhNguyen2005/UTH-Connect/pull/131).

Báo cáo hiện tại bổ sung kết quả Android sau checkpoint 0aadda55; SHA cuối được đối chiếu tại GitHub PR #132 và trong báo cáo phiên làm việc. Không gán CI của 0aadda55 cho commit tài liệu mới.

**Phân biệt PR #105 và branch:** lệnh `git push origin feature/reels-youtube-shorts` đã thành công. GitHub branch bằng local `2b68afe5`; PR đã đóng vẫn giữ head snapshot `6fdfa8d4`. Không tuyên bố PR head đã đổi. Mô tả PR đã cập nhật SHA mới và 9 findings; không reopen, tạo PR thay thế, force push hoặc merge. Các run xanh cũ trên `6fdfa8d4` không chứng minh CI cho `2b68afe5`.

CI KAN-190 lịch sử trên 691d4114 (không thay thế CI ea7f7110): [Android](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47849344062), [release workflow](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47849344228), [static](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47849344094).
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
- KAN-102: Detekt/Spotless và 636 test mới PASS. Release thiếu config: expected exit 1, cache lưu thành công sau sửa lỗi script capture. Debug thiếu config PASS (2m23s). Release config thật PASS (10m9s, exit 0, 59 task thực thi), metadata đúng package / 267 / 1.0.267; bản sao config đã xóa, file gốc giữ nguyên. Mapping upload cố ý NOT RUN; APK local unsigned. 5/5 test validator CI PASS. lintVitalRelease PASS, full lint NOT RUN.
- KAN-95: 636 test mới PASS, Detekt/Spotless/Debug PASS. Release lần đầu FAIL vì Metaspace 512 MB; retry riêng Release với 1024 MB PASS (9m57s, exit 0), gồm lintVitalRelease. Không coi lintVital là full lint. File evidence trên branch KAN-95 lưu hash APK.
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
| Trung bình | Main đã merge PR #129; xung đột KAN-190 ở admin books/users đã giải quyết và test lại | Giữ mobile cards/filters/focus trap/custom campus; live browser vẫn NOT RUN. |
| Trung bình | KAN-95 AC ghi địa giới cũ, website hiện tại dùng phường mới | Giữ chuỗi Jira được giao; owner quyết định thay yêu cầu nếu muốn dùng địa giới mới. |
| Nhẹ | Cảnh báo deprecated/unused và JVM Metaspace trong Android build | Ghi nhận theo output, không coi warning là test failure; không sửa lan sang task khác. |

Các bước tay: Maps/Dialer; browser bốn role và ownership; screenshot schedule/events/books; crash test tạm QA kiểm Supabase UID/user_role rồi xóa code test; Remote Config force_update_min_version, maintenance_mode và update_url trong QA, Publish, xác nhận fetch/activate/cache, trả giá trị ban đầu; signed Release từ trusted CI; quản trị Firebase giới hạn API key package/SHA-1, xem App Check và rotation. Không sửa lịch sử chung chứa google-services.json. Phương án filter-repo chỉ là kế hoạch phối hợp quản trị, chưa thực hiện.

KAN-195/196 BLOCKED vì chưa có Firebase connection/ủy quyền template và thiết bị. KAN-116 còn NOT RUN các ca runtime trong ma trận; chưa xin final approval hoặc chuyển Done. Không gửi thông báo riêng cho Leader trong phiên này.

## CI bổ sung đã xác minh

- KAN-95, SHA 7ef07dd8: [Static](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47967893312), [Android](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47967893355), [release workflow PR validation](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47967893266): SUCCESS.
- KAN-116 checkpoint 0aadda55: [Static](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47966055063), [Android](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47966055034), [release workflow PR validation](https://github.com/ThinhNguyen2005/UTH-Connect/actions/runs/47966055006): SUCCESS. Không suy rộng sang SHA cập nhật tài liệu sau đó.

## Sao lưu và phạm vi Git

Branch và tag backup/kan183-prepush-20261208 giữ e8a7d7f3 trước push Reels. Các bản sao lưu branch/tag backup/{kan190,kan201,kan116,kan183,kan95,kan102}-prepush-20261207 đã được tạo trước đợt làm việc. Không rebase, squash, force push, merge main hoặc xóa nhánh của người khác. Root checkout và các untracked có sẵn (.idea, .android-reels, crash logs, tài liệu bàn giao) không được stage hoặc dọn.

## Bản sửa KAN-102 và giới hạn yêu cầu cũ

Bản fail-fast ban đầu 8b577918 bị lỗi configuration cache do doFirst giữ tham chiếu Kotlin Gradle script. c0523bf3 giữ File trong biến local của task; kiểm thử âm và dương đều lưu cache thành công. Chỉ app/build.gradle.kts và bằng chứng của KAN-102 thay đổi; không sửa workflow hoặc version/Analytics của KAN-197/198.

Current main dùng GOOGLE_SERVICES_JSON dưới dạng JSON trực tiếp (không phải base64), và Remote Config Release bình thường là 3600 giây nhưng user-initiated retry là 0. Hai hành vi này được giữ nguyên trong phạm vi bản fix fail-fast; không tuyên bố đáp ứng vô điều kiện mọi yêu cầu cũ. Cần đối chiếu với owner trước khi thay hợp đồng secret/workflow hoặc chính sách retry đã có. KAN-102/195/196 chưa được nghiệm thu 100%.

Release APK KAN-102 local unsigned: SHA-256 66a66da332f68ef4fba9172d61725311c7b795182838eebe993c4a0452f8bdfc. Không dùng hash này như bằng chứng APK signed do trusted CI phát hành.

Bằng chứng chi tiết: [KAN-95](https://github.com/ThinhNguyen2005/UTH-Connect/blob/7ef07dd8240e18f2b56a4de088e0ec6a36c2feec/docs/qa-evidence/kan95/2026-12-08-campus-validation.md), [KAN-102](https://github.com/ThinhNguyen2005/UTH-Connect/blob/c0523bf36d2ad9cc5b1be938486c896249615a5a/docs/qa-evidence/kan102/2026-12-08-release-guard.md). Không có nguồn secret/keystore trong các tài liệu.

## Cập nhật sau khi main thay đổi trong phiên

Main 85768615 đã merge PR #129 sau các build Android. Sao lưu branch và tag backup/kan190-sync-main-20261208 tại 691d4114, merge main vào KAN-190 và giải quyết hai file admin/books/page.tsx, admin/users/page.tsx. Giữ type checks của KAN-190 cùng mobile cards, filter widths, role filters, button types, drawer focus trap và custom event campus của main. Không sửa nhánh contributor khác, không force push.

Commit merge ea7f7110 đã push thường và xác minh local = remote. Kiểm thử mới ngày 08/12: 113 tests PASS, 0 fail/skip; tsc/lint/build PASS, 32 trang, bốn route SSR vẫn dynamic; AST: 82 file, 0 explicit any. Admin Reports hiện 274 dòng sau khi nhận responsive classes từ main. Nguồn: [main-sync evidence](https://github.com/ThinhNguyen2005/UTH-Connect/blob/ea7f71105fe5460ac56bb1df4b6ee7742298ad00/docs/qa-evidence/kan190/2026-12-08-main-sync.md).

Integration local mới 75bc80bc52a24e9ead7ebfc3339452b3c3c030b8, branch integration/kan190-kan201-validation-20261208: KAN-190 mới + code KAN-201, 114 tests PASS, tsc/lint/build PASS (32 trang). Code Web của be88234a và 7a9da688 giống nhau; commit sau chỉ thêm evidence. Không push integration hoặc merge main. Node 26.14.0 mới tải từ nodejs.org, kiểm SHA-256 chính thức, đúng engines 26.x.

GitHub snapshot sau lần tiếp tục: #105 CLOSED/unmerged, #130–#134 OPEN, draft=false, mergeable=true và chưa có review submission. Agent không chuyển chúng sang ready hoặc merge; mô tả vẫn ghi nghiệm thu thiếu. Trạng thái Draft ở các checkpoint trước là lịch sử. CI ea7f7110: Static SUCCESS, Android/release workflow PENDING tại thời điểm ghi; không lấy CI 691d4114 thay thế. KAN-102 c0523bf3 và báo cáo checkpoint 34171bb3 đều đã xanh cả ba workflow.

Một lần đọc GitHub bị automatic approval review chặn do credits; sau yêu cầu tiếp tục, GitHub connector đã đọc và cập nhật mô tả thành công. Không coi lệnh bị chặn trước đó là đã chạy.
