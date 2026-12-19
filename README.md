<div align="center">

# UTH Connect

**Ứng dụng độc lập do sinh viên xây dựng, phục vụ sinh viên, ban tổ chức và quản trị viên UTH.**

`Android (Kotlin · Jetpack Compose · Material 3) · Web Portal & Admin (Next.js · Refine · Tailwind) · Supabase (PostgreSQL · RLS · pgvector · Edge Functions)`

[![Platform](https://img.shields.io/badge/platform-Android%20%7C%20Web-2ea44f?style=flat-square)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compose BOM](https://img.shields.io/badge/Jetpack%20Compose-BOM%202026.09.00-4285F4?style=flat-square)](https://developer.android.com/jetpack/compose)
[![Min SDK](https://img.shields.io/badge/minSdk-31-informational?style=flat-square)](https://developer.android.com/about/versions/12)
[![Next.js](https://img.shields.io/badge/Web-Next.js%2014.2-000000?style=flat-square&logo=next.js)](https://nextjs.org)
[![Supabase](https://img.shields.io/badge/Backend-Supabase%20%2B%20pgvector-3FCF8E?style=flat-square&logo=supabase&logoColor=white)](https://supabase.com)
[![Android CI](https://github.com/ThinhNguyen2005/UTH-Connect/actions/workflows/android-ci.yml/badge.svg)](https://github.com/ThinhNguyen2005/UTH-Connect/actions/workflows/android-ci.yml)
[![Detekt & Spotless](https://github.com/ThinhNguyen2005/UTH-Connect/actions/workflows/detekt.yml/badge.svg)](https://github.com/ThinhNguyen2005/UTH-Connect/actions/workflows/detekt.yml)
[![Web CI](https://github.com/ThinhNguyen2005/UTH-Connect/actions/workflows/web-ci.yml/badge.svg)](https://github.com/ThinhNguyen2005/UTH-Connect/actions/workflows/web-ci.yml)
[![Release](https://img.shields.io/badge/tag-v1.0.554-blue?style=flat-square)](#11-lộ-trình-roadmap)
[![License](https://img.shields.io/badge/license-MIT%20(chưa%20có%20file%20LICENSE)-lightgrey?style=flat-square)](#14-giấy-phép)

</div>

---

UTH Connect là ứng dụng độc lập hỗ trợ các việc thường ngày của sinh viên UTH: tìm/ghép trọ quanh trường, mua hoặc trao đổi giáo trình, tìm đồ thất lạc, đăng ký sự kiện và check-in QR, gửi báo cáo sự cố, xem lịch học và hỏi đáp quy chế UTH. Ứng dụng không kết nối trực tiếp với hệ thống quản lý đào tạo của nhà trường.

> **Repo phục vụ học tập & học kỳ doanh nghiệp:** README này mô tả tiến độ mã nguồn, kiến trúc và các giới hạn đã biết để người học có thể kiểm tra lại.

**Bộ tài liệu chuẩn** (đọc theo phạm vi của từng tài liệu):

| File | Nội dung |
|---|---|
| [`docs/Design.md`](docs/Design.md) | Phạm vi, nghiệp vụ, dữ liệu, bảo mật và NFR |
| [`docs/Design-system.md`](docs/Design-system.md) | Token, component và quy tắc giao diện Android/Web |
| [`docs/UI-UX.md`](docs/UI-UX.md) | Chuẩn tương tác, responsive và accessibility (WCAG AA) |
| [`docs/web/ANTI_AI_DESIGN_SYSTEM.md`](docs/web/ANTI_AI_DESIGN_SYSTEM.md) | Quy chuẩn giao diện Web Portal và Admin |
| [`docs/CODING_STANDARDS.md`](docs/CODING_STANDARDS.md) | Chuẩn Kotlin/Compose/Web, kiến trúc và kiểm tra |
| [`docs/data/DATABASE_SCHEMA.md`](docs/data/DATABASE_SCHEMA.md) | Lược đồ cơ sở dữ liệu Supabase |
| [`docs/data/DATA_LAYER_GUIDE.md`](docs/data/DATA_LAYER_GUIDE.md) | Tổng quan tầng dữ liệu và build với Supabase |
| [`docs/AI_STUDENT_SEARCH_PLAN.md`](docs/AI_STUDENT_SEARCH_PLAN.md) | Đặc tả và kế hoạch UTH Buddy (tìm kiếm & hỏi đáp AI) |
| [`docs/superpowers/specs/2026-12-18-uth-buddy-hybrid-ai-rag-design.md`](docs/superpowers/specs/2026-12-18-uth-buddy-hybrid-ai-rag-design.md) | Thiết kế UTH Buddy Hybrid AI RAG (`pgvector` + Viettel AI + Groq + Remote Config) |
| [`docs/plans/cache-architecture/FINAL_REPORT.md`](docs/plans/cache-architecture/FINAL_REPORT.md) | Báo cáo nghiệm thu kiến trúc cache cô lập phiên & benchmark Chợ sách |
| [`docs/web/SYSTEM_MONITORING.md`](docs/web/SYSTEM_MONITORING.md) | Thiết kế giám sát hệ thống (GA4, Crashlytics, Performance, BigQuery) |
| [`docs/web/VERCEL_DEPLOYMENT_GUIDE.md`](docs/web/VERCEL_DEPLOYMENT_GUIDE.md) | Hướng dẫn triển khai Web Portal lên Vercel |
| [`docs/process/GIT_WORKFLOW.md`](docs/process/GIT_WORKFLOW.md) | Quy trình nhánh và đóng góp |
| [`docs/process/REPO_TREE.md`](docs/process/REPO_TREE.md) | Snapshot cấu trúc thư mục và quyền sở hữu |
| [`docs/CHANGELOG.md`](docs/CHANGELOG.md) | Lịch sử rà soát bộ tài liệu chuẩn |
| [`docs/sessions/`](docs/sessions/) | Nhật ký bàn giao theo từng mốc công việc |
| [`supabase/README.md`](supabase/README.md) | Hướng dẫn migration, bootstrap admin và staging acceptance test |
| [`web/README.md`](web/README.md) | Ghi chú onboarding cho Web Portal & Admin |

> **Lưu ý:** Tham chiếu `docs/security/AUTH_CONSTRAINTS.md` từng xuất hiện trong phiên bản README cũ nhưng file này hiện chưa có trong cây `docs/` của repo; ràng buộc xác thực hiện nằm trong `docs/Design.md`, `supabase/README.md` và mã nguồn/test auth.

UTH Connect là sản phẩm độc lập dành cho sinh viên, ban tổ chức và quản trị viên UTH.

---

## Mục lục

1. [Bối cảnh và vấn đề](#1-bối-cảnh-và-vấn-đề)
2. [Định vị sản phẩm](#2-định-vị-sản-phẩm)
3. [Preview chi tiết các phân hệ](#3-preview-chi-tiết-các-phân-hệ)
4. [Preview giao diện](#4-preview-giao-diện)
5. [Kiến trúc](#5-kiến-trúc)
6. [Data model](#6-data-model)
7. [Cấu trúc thư mục](#7-cấu-trúc-thư-mục)
8. [Bắt đầu nhanh & CI/CD](#8-bắt-đầu-nhanh--cicd)
9. [Cấu hình môi trường](#9-cấu-hình-môi-trường)
10. [Phạm vi học kỳ doanh nghiệp](#10-phạm-vi-học-kỳ-doanh-nghiệp)
11. [Lộ trình (Roadmap)](#11-lộ-trình-roadmap)
12. [Đo lường hiệu quả](#12-đo-lường-hiệu-quả)
13. [Đóng góp](#13-đóng-góp)
14. [Giấy phép](#14-giấy-phép)
15. [Cẩm nang học tập từ repository](#15-cẩm-nang-học-tập-từ-repository)
16. [Hạn chế hiện tại & cổng kiểm chứng còn mở](#16-hạn-chế-hiện-tại--cổng-kiểm-chứng-còn-mở)

---

## 1. Bối cảnh và vấn đề

### 1.1. Bài toán cần giải quyết

Sinh viên cần một nơi tin cậy để xử lý các việc gắn với đời sống học đường: tra cứu học vụ, đăng ký sự kiện, nhận vé và điểm danh QR, tìm trọ quanh cơ sở, trao đổi giáo trình, báo cáo sự cố khuôn viên, tìm đồ thất lạc và hỏi đáp quy chế đào tạo có trích dẫn nguồn. UTH Connect tập trung vào các luồng có giá trị trong môi trường UTH và xác thực quyền truy cập bằng tài khoản phù hợp (email trường / MSSV do quản trị viên xác minh).

### 1.2. Nguyên tắc chọn tính năng

Một tính năng chỉ được vào UTH Connect khi hội đủ **cả 4** điều kiện:

1. **Độc quyền theo trường** — không thể thay bằng Facebook/Zalo/TikTok.
2. **Có người dùng thật trong khuôn viên UTH** đo được trong 1 học kỳ (≥ 100 user hoạt động).
3. **Sinh viên chủ động tạo nội dung** — nhà trường không cần biên tập viên.
4. **Demo trực quan trong 3 phút** — có dòng "đăng → tìm → gặp/hoàn thành" khép kín.

---

## 2. Định vị sản phẩm

| Yếu tố | Nội dung |
|---|---|
| **Người dùng chính** | Sinh viên UTH (các cơ sở), ưu tiên năm 1–3 ở trọ/thành phố lạ |
| **Người dùng phụ** | Ban tổ chức CLB/Đoàn–Hội và quản trị viên hệ thống |
| **Giá trị thực tế** | Tìm trọ, trao đổi giáo trình, tìm đồ thất lạc, đăng ký sự kiện, báo cáo sự cố và tra cứu quy chế UTH |
| **Lợi thế** | Danh tính sinh viên được xác thực (MSSV/email trường) + phân quyền server (Supabase RLS/RPC) → an toàn hơn chợ mạng xã hội |
| **Không làm** | Tin tức đa chuyên mục, feed xã hội tổng hợp, story, chat group tự do, thanh toán online trong MVP, tích hợp trực tiếp hệ thống quản lý đào tạo của trường |

---

## 3. Preview chi tiết các phân hệ

### Ma trận tiến độ tổng thể (cập nhật 2026-12-19)

Tóm tắt tình trạng mã nguồn hiện tại; migration trong repo không đồng nghĩa với việc đã được áp dụng lên môi trường dùng chung.

| Phân hệ | Mô tả ngắn | Công nghệ chính | Nền tảng (Android / Web / Backend) | Tiến độ |
|---|---|---|---|---|
| Xác thực & hồ sơ | Đăng nhập và xác minh tài khoản UTH | Kotlin, Next.js, Supabase Auth/RLS | Android, Web, Backend | Đã có; còn 3 vai trò: sinh viên, ban tổ chức, quản trị viên |
| Sự kiện & check-in QR | Tạo sự kiện, đăng ký, nhận vé, check-in hai chiều và xuất danh sách | Kotlin, Compose, PostgreSQL RPC | Android, Web, Backend | Luồng check-in hai chiều đã có mã nguồn; cần QA vận hành thực tế |
| Tìm trọ | Đăng tin, tìm kiếm, bản đồ và kiểm duyệt | Kotlin, Next.js, PostgreSQL | Android, Web, Backend | Đã có; cần QA và kiểm duyệt trước khi mở rộng |
| Lịch học & Sự kiện (Calendar view) | Xem lịch học và sự kiện tổng hợp | Kotlin, Jetpack Compose, Supabase | Android, Backend | Có tiện ích lịch học cơ bản; Web chưa có màn lịch riêng |
| Đồ thất lạc | Tìm, đăng, sửa và xử lý tin đồ mất/nhặt | Kotlin, Next.js, Supabase Storage/RLS | Android, Web Portal, Admin, Backend | Portal và màn quản trị đã có mã nguồn; migration mới cần triển khai theo quy trình môi trường |
| Chợ sách | Đăng bán/trao đổi sách và kiểm duyệt tin | Kotlin, Next.js, TanStack Query, PostgreSQL | Android, Web, Backend | Đã có; một số cổng QA và triển khai DB còn mở |
| UTH Buddy | Hỏi đáp quy chế có truy xuất tri thức | Kotlin, Supabase Edge Functions, pgvector, Groq | Android, Web Admin, Backend | Đã tích hợp; cần kiểm chứng live đầy đủ |
| Sự cố & kiểm duyệt | Gửi báo cáo và hỗ trợ kiểm duyệt | Kotlin, Gemini, Supabase | Android, Web Admin, Backend | Đã có mã nguồn; cần QA trước khi mở rộng |
| Thông báo & tiện ích | Thông báo, Reels, danh bạ cơ sở và học vụ | Kotlin, Next.js, FCM, Supabase | Android, Web, Backend | Đã có; dữ liệu vận hành phụ thuộc cấu hình môi trường |
| Admin & giám sát | Quản trị người dùng, nội dung và số liệu vận hành | Next.js, GA4, Firebase | Web, Backend | Đã có; một số dữ liệu giám sát live chưa đầy đủ |

> Không mở module mới khi module đang làm chưa đạt Definition of Done (mục 10.2) hoặc chưa hoàn tất kiểm chứng bảo mật/staging tương ứng.

---

### 3.1. Sự kiện & CLB với QR check-in — `P0` · MVP

> *Quản lý sự kiện/CLB: tạo sự kiện, đăng ký, quét QR điểm danh, thống kê tham gia (gần với điểm rèn luyện).*

**Bài toán.** CLB gửi thông báo qua fanpage → sinh viên đọc xong quên → tới nơi không ai biết mình đã đăng ký → trưởng CLB tổng hợp danh sách bằng Excel.

**Luồng chính.**

```
[Trưởng CLB] Tạo sự kiện ──▶ [BTC] Duyệt ──▶ [SV] Xem & đăng ký ──▶ [SV] Nhận QR cá nhân
                                                                     │
                          [BTC] Quét QR tại cửa ──▶ Ghi nhận check-in ◀┘
                                     │
                          [SV] Nhận xác nhận + giờ vào ──▶ [BTC] Export CSV / bảng tổng kết
```

**Luồng check-in ở mức API** (mỗi vé chỉ được ghi nhận một lần, kể cả khi 2 máy BTC quét cùng lúc):

```mermaid
sequenceDiagram
    participant SV as App (TicketQr)
    participant SB as Supabase RPC
    participant PG as PostgreSQL
    participant BTC as App (AttendanceScanner)

    SV->>SB: REST/RPC cấp ticket token
    SB->>PG: đọc registration và ticket
    PG-->>SB: tồn tại + chưa check-in
    SB-->>SV: mã vé ổn định có chữ ký server
    SV->>SV: hiển thị QR ổn định do server ký
    BTC->>SB: RPC check_in_ticket_qr(token)
    SB->>SB: xác minh quyền, vé và thời hạn
    SB->>PG: ghi attendance nguyên tử
    alt hợp lệ và chưa quét
        SB->>PG: ghi attendance (checked_in_at, checked_in_by)
        SB-->>BTC: kết quả check-in
        BTC->>BTC: beep + haptic + panel Success
    else token hết hạn / đã quét / chưa đăng ký
        SB-->>BTC: lỗi vé hết hạn / trùng / chưa đăng ký
        BTC->>BTC: báo lỗi, không ghi lần 2
    end
```

**Màn hình.**

| Màn hình | Nội dung |
|---|---|
| `EventList` | Card sự kiện: ảnh bìa, tiêu đề, cơ sở, thời gian, số chỗ còn, nhãn CLB, trạng thái `ĐANG MỞ / SẮP DIỄN RA / ĐÃ KẾT THÚC` |
| `EventDetail` | Mô tả, lịch trình, người tổ chức, bản đồ, nút **Đăng ký / Hủy đăng ký**, đếm ngược |
| `TicketQr` | QR ổn định có chữ ký server, trạng thái check-in |
| `AttendanceScanner` | Camera + overlay, beep + haptic + kết quả "Đã điểm danh: Nguyễn Văn A — MSSV …", chống quét lại |
| `EventStats` | Tỷ lệ tham gia, danh sách chưa đến, tìm theo MSSV, xuất CSV |

**Chức năng MVP / chưa làm**

- [x] CRUD sự kiện, phân loại theo CLB và cơ sở
- [x] Đăng ký có giới hạn số chỗ + danh sách chờ (transaction phía server)
- [x] Check-in QR hai chiều: sinh viên quét QR sự kiện và BTC quét QR vé cá nhân; có ghi nhận thời gian và chặn quét trùng
- [x] **QR vé ổn định**: mã có chữ ký được server cấp và xác minh
- [x] Thống kê phần trăm tham gia + export CSV

**API (Supabase REST / RPC).**

Các migration trong [`supabase/migrations/`](supabase/migrations/) định nghĩa hợp đồng server. Luồng chính dùng `register_for_event`, `issue_ticket_qr` và `check_in_ticket_qr`; app hiển thị lỗi server và cho phép thử lại khi phù hợp.

**Tiêu chí nghiệm thu.**

- Quét QR thành công dưới ánh sáng yếu trong ≤ 1.5 s, phản hồi lỗi rõ khi vé không hợp lệ.
- Hai thiết bị quét cùng một vé → chỉ **một** lần ghi nhận (chống race bằng transaction).
- Sự kiện 300 sinh viên: bảng tổng kết load < 2 s, export CSV đủ cột `Họ tên, MSSV, Lớp, Giờ vào`.

**Rủi ro & giảm thiểu.** QR chụp màn hình gửi cho bạn → QR ổn định có thể bị chia sẻ; cần đánh giá biện pháp chống gian lận (`docs/Design.md` mục 4.2); RPC Supabase kiểm tra quyền và ghi nhận check-in nguyên tử; camera bị từ chối quyền → hướng dẫn cấp quyền hoặc thử lại.

---

### 3.2. Ghép trọ / tìm bạn ở ghép — `P2` · Backlog ban đầu *(đã có mã nguồn Android/Web/Supabase)*

**Bài toán.** Sinh viên năm nhất tìm phòng quanh trường qua nhóm Facebook đầy môi giới và tin ảo; cần lọc theo **giá, khoảng cách tới cơ sở, giới tính, giờ giấc**, và người đăng **được xác thực là sinh viên UTH**.

**Luồng.** `Đăng bài (ảnh + giá + vị trí + mô tả) → Duyệt tự động theo rule → Bộ lọc (giá / khoảng cách / giới tính) → Liên hệ trong app (không lộ SĐT) → Đánh dấu "Đã tìm được"`.

| Trường dữ liệu | Ghi chú |
|---|---|
| `price`, `deposit`, `utilities` | VND, có/không kể điện nước |
| `campusDistanceM` | Khoảng cách tới cơ sở, tính từ toạ độ chuẩn UTH |
| `roommates[]`, `genderPref`, `schedulePref` | Giờ giấc sinh hoạt, hút thuốc, nuôi thú cưng… |
| `verifiedBy` | `email_uth` \| `mssv` — gắn badge trên card |

**Tiến độ triển khai thực tế.**
- [x] Android (`presentation/housing/` — 39 file): danh sách, lọc, chi tiết, tạo/sửa tin, `mylistings`, bản đồ chọn vị trí **OpenStreetMap (`osmdroid`)** + GPS (`play-services-location`).
- [x] Web (`/housing`, `/housing/create`, `/housing/[id]`) và hàng đợi kiểm duyệt trên `/admin/moderation`.
- [x] Migration khoảng cách đường bộ (`20261216000000_housing_road_distance.sql`) và kiểm duyệt triage (`20261218113000_housing_moderation_triage.sql`).
- [ ] Chưa áp dụng cache pilot kiểu ID-keyed/TanStack như Chợ sách (đề xuất nhân rộng ở `FINAL_REPORT.md`).

**Chống lạm dụng.** Tối đa 2 tin đang mở / user; báo cáo tin ảo → ẩn sau 3 báo cáo; ảnh trùng hash với tin đã ẩn → chặn (kiểm chứng đầy đủ quy tắc trên server trước khi mở rộng công khai).

**Tiêu chí nghiệm thu.** Lọc 500 tin < 300 ms trên thiết bị; badge xác thực hiển thị ở mọi card; chủ tin có thể đánh dấu "hết phòng" để gỡ khỏi danh sách.

---

### 3.3. Lịch học & Sự kiện (Calendar view)

Tiện ích xem lịch học và sự kiện trong một chế độ lịch tổng hợp. Android có màn thời khóa biểu cơ bản; các dữ liệu học vụ khác nằm trong các tiện ích riêng. Web hiện chưa có màn lịch tổng hợp riêng.

---

### 3.4. Đồ thất lạc (Lost & Found)

Sinh viên có thể đăng tin món đồ bị mất hoặc nhặt được kèm mô tả, địa điểm, ngày xảy ra, thông tin liên hệ và ảnh. Web Portal hỗ trợ tìm kiếm, lọc, xem chi tiết; chủ tin có thể sửa, đánh dấu đã xử lý hoặc xóa tin. Admin có trang quản trị để lọc, ẩn/hiện, xử lý và xóa tin.

Android có luồng danh sách và chi tiết. Mã nguồn migration Web bổ sung trạng thái ẩn; việc áp dụng migration lên staging/production cần được xác nhận riêng trước khi dùng các thao tác quản trị ở môi trường đó.

---

### 3.6. Chợ sách giáo trình trong khuôn viên — `P2` · Backlog ban đầu *(đã có Android/Web + Cache Pilot)*

**Bài toán.** Đầu học kỳ, nhiều bạn mua sách chuyên ngành giá bìa trong khi sách của khoá trước nằm im trong ký túc xá. UTH Connect chỉ xây luồng đăng và tìm sách trong khuôn viên trường, không mở rộng thành mạng xã hội tổng hợp.

**Luồng.** `Đăng sách (quét barcode hoặc chụp bìa → tự điền tên/tác giả/NXB) → Người tìm lọc theo mã môn, học kỳ, tình trạng → Nhắn tin trong app → Giao tại trường → Xác nhận đã bán`.

| Trường dữ liệu | Ghi chú |
|---|---|
| `isbn`, `title`, `author`, `edition` | Tự động nạp từ barcode (ML Kit) khi quét *(định hướng)* |
| `courseRefs[]` | Gắn với môn trong thời khóa biểu → gợi ý "sách bạn cần học kỳ này" |
| `condition`, `price`, `bundle` | Tình trạng, giá, bán kèm tài liệu photo |
| `tradeMode` | `MUA` \| `TRAO_DOI` \| `TANG` \| `CHO_MUON` |

**Tiến độ thực tế.**
- [x] Android (`presentation/books/`) và Web (`/books`, `/books/create`, `/books/[id]`, `/admin/books`) đã triển khai đầy đủ hiển thị ảnh không cắt (`FullImageFrame`), đề xuất sách liên quan, kiểm duyệt sách (`20261212120000_book_moderation.sql`).
- [x] **Thí điểm kiến trúc Cache cô lập phiên (`PR #226`):** phân trang xác định 25 tin/trang, truy vấn/lọc/sắp xếp toàn cục trên PostgreSQL, cập nhật theo `id` qua `Prefer: return=representation`, chặn stale `GET` bằng `BookFetchFence` / `bookMutationRevision` (xem mục 5.4).
- Migration `is_hidden` đã có trong repo tại `20261212120000_book_moderation.sql`; cần xác nhận migration đã được áp dụng ở môi trường đang triển khai. Các kịch bản thiết bị thật/TalkBack của Cache Pilot vẫn đang ở trạng thái `PARTIAL`.

**Khác biệt so với nhóm Facebook.** Tra cứu theo **mã môn học** chứ không theo từ khóa tự do; người bán đã xác thực MSSV; cuối học kỳ gợi ý "bán lại cho khoá sau" đúng thời điểm.

**Tiêu chí nghiệm thu.** Quét barcode → hiện thông tin sách < 2 s; mục "Sách cần cho học kỳ này" tự dựng từ thời khóa biểu (3.3); đổi trạng thái `DANG_BAN → DA_BAN` trong một chạm.

---

### 3.7. UTH Buddy — Trợ lý AI Quy chế & Tìm kiếm sinh viên *(Mở rộng đã triển khai)*

- **Mục tiêu:** Giải đáp quy chế đào tạo UTH có trích dẫn điều khoản xác minh và hỗ trợ tìm trọ/sách/sự kiện bằng ngôn ngữ tự nhiên, **tuyệt đối không bịa số liệu** khi thiếu bằng chứng.
- **Kiến trúc Hybrid RAG (`PR #212` → `#221`):**
  - `supabase/functions/student-assistant/`: khử PII (SĐT/email/MSSV), giải mã ngữ cảnh hội thoại nhiều lượt (`context.ts`, HMAC 5 phút), kiểm tra `Cohort Guard` (`TC211`), `Facet Guard` (`TC212`).
  - **Tìm kiếm ngữ nghĩa lai (`pgvector 0.8.2`):** Viettel AI (`VAI Embedding 1B`, timeout `1.200 ms`, trần `2.000` lượt/ngày) kết hợp FTS/`pg_trgm` qua RRF trong hàm `SECURITY INVOKER` `search_uth_regulation_passages` (fallback êm về lexical khi mạng kém).
  - **Tổng hợp 1 lượt Groq (`openai/gpt-oss-20b`):** sinh tóm tắt 2–3 câu bám nguồn + 2–3 chip hỏi tiếp (`timeout 1.800 ms`), hậu kiểm `citedIds`, niên khóa và PII/URL trước khi hiển thị.
  - **Điều khiển từ xa:** cờ `student_assistant_ai_enabled` trên **Firebase Remote Config** (`RemoteConfigGateCoordinator.kt`) cùng công tắc server `AI_ENABLED` / `VIETTEL_AI_ENABLED`.
  - **HITL Knowledge Pipeline (`PR #221`):** Edge Function `student-assistant-drafter` + trang `/admin/knowledge` cho quy trình Human-in-the-Loop duyệt tri thức trước khi đưa vào RAG.

---

### 3.8. Báo cáo sự cố khuôn viên & Kiểm duyệt nội dung AI *(Mở rộng đã triển khai)*

- **Android (`presentation/incidents/`):** sinh viên gửi và theo dõi báo cáo sự cố kèm ảnh đầy đủ khung (`FullImageFrame`).
- **Web Admin:** `/admin/incidents`, `/admin/incidents/[id]`, `/admin/moderation` xử lý trùng lặp sự cố (`20261212130000_incident_duplicate_original.sql`) và kiểm duyệt sách/trọ.
- **Triage AI phía server (`PR #222` → `#224`):** route `/api/admin/moderation/triage` và `/api/admin/assistant/briefing` tích hợp `@google/genai` (Gemini Decision 2 triage & Flash-Lite executive briefing), toàn bộ cache RAM được cô lập theo `SessionEpoch` để không rò chéo tài khoản/quyền.

---

### 3.9. Reels, Thông báo đẩy & Tiện ích học vụ *(Mở rộng đã triển khai)*

- **Reels (`presentation/reels/`):** phát video ngắn bằng `Media3 ExoPlayer` (`1.11.1`), `androidyoutubeplayer` (`13.0.0`) và `NewPipeExtractor` (`v0.27.1`), dữ liệu demo tại [`supabase/seeds/reels_demo.sql`](supabase/seeds/reels_demo.sql).
- **Thông báo (`notification`, `announcement`, `publishannouncement` & Web `/notifications`):** Edge Function [`dispatch-notification`](supabase/functions/dispatch-notification/README.md) chạy transactional outbox + cron 6 phút + cursor keyset + retry backoff qua FCM; có đồng bộ trạng thái đã đọc cá nhân/campus.
- **Tiện ích (`presentation/utilities/`):** danh bạ cơ sở (`campuses`), cài đặt song ngữ vi/en (`settings`), điểm rèn luyện (`trainingpoint`), học phí (`tuition`), truy cập nhanh UTH Buddy (`assistant`).

---

### 3.10. Web Portal, Admin Dashboard & Giám sát hệ thống *(Đã triển khai)*

- **Các trang Next.js App Router và API route handlers** phục vụ sinh viên, ban tổ chức và quản trị viên.
- **Đồ thất lạc:** `/lost-found`, `/lost-found/create`, `/lost-found/[id]` và `/admin/lost-found`.
- **Các trang Admin:** `/admin`, `/admin/users`, `/admin/events`, `/admin/books`, `/admin/moderation` (duyệt tin trọ & sách), `/admin/incidents`, `/admin/announcements`, `/admin/knowledge`, `/admin/reports`, `/admin/monitoring`.
- **Giám sát vận hành (`/admin/monitoring` & `/api/admin/system-monitoring`):** tích hợp GA4 (xác nhận hoạt động 7/30 ngày), Firebase Crashlytics & Performance Monitoring kèm mẫu SQL BigQuery trong [`docs/web/sql/`](docs/web/sql/). Lưu ý: tại mốc kiểm tra gần nhất (`2026-12-18`), Crashlytics/Performance aggregate chưa có dữ liệu live. Xem [`docs/web/SYSTEM_MONITORING.md`](docs/web/SYSTEM_MONITORING.md).

---

## 4. Preview giao diện

> Các khung **wireframe** dưới đây được giữ lại làm tài liệu thiết kế ban đầu; ảnh chụp **Web Portal** thật đã có sẵn ở mục 4.6, còn ảnh chụp **Android** sẽ tiếp tục được bổ sung.

**Thiết kế:** [Link Figma — UTH Connect]() *(cập nhật link khi dựng file thiết kế)*

### 4.1. Tab Sự kiện + vé QR

```
UTH Connect                            [Tìm]  [Thông báo]
──────────────────────────────────────────────────────────
Cơ sở:  (•) Quang Trung   ( ) Nguyễn Tất Thành   ( ) Thủ Đức
CLB: Tất cả ▾                                  Sắp diễn ra ▾

  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓  ảnh bìa 16:9  ▓▓▓▓▓▓▓▓▓▓▓▓▓▓
  Hội thao Sinh viên UTH 2026
  12/11 · 07:00 · CS Quang Trung · CLB Thể Thao
  42/200 đã đăng ký          [ Đăng ký ]   [ Lưu lại ]
  ──────────────────────────────────────────
  Giao lưu CLB Ánh Sáng
  15/11 · 18:30 · CS Nguyễn Tất Thành
  Sắp diễn ra · còn 8 chỗ        [ Đăng ký ]

  [ Sự kiện ]   [ Vé của tôi ]   [ CLB ]   [ Cá nhân ]
```

### 4.2. Màn hình quét QR check-in

```
← Quét điểm danh                  Sự kiện: Hội thao 2026
──────────────────────────────────────────────────────────
        ▛▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▀▜
        ▌                      ▌
        ▌    khung lấy QR      ▌   <─ vùng CameraX
        ▌                      ▌
        ▙▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▄▟

  Đã quét 128  ·  Trùng 2  ·  Còn vắng 44
  ──────────────────────────────────────────
  [OK] Nguyễn Văn A · 2023040123 · 07:04:12
  [ERR] Vé không tồn tại (mã 812390)
  [OK] Trần Thị B · 2023040177 · 07:04:31
  ──────────────────────────────────────────
  [ Nhập mã 6 số thủ công ]   [ Danh sách chưa đến ]
```

### 4.3. Lịch học & Sự kiện (Calendar view)

```
LỊCH HỌC & SỰ KIỆN
  Thứ Hai  07:00–09:00  Anh văn 3       B102
  Thứ Ba   09:15–11:00  PT Ứng dụng     A203
  Thứ Tư   13:00–15:00  Hệ thống Web    Lab 3
  Thứ Sáu  17:00–19:00  Hội thao UTH    Cơ sở Quang Trung
```

### 4.4. Màn hình ghép trọ có bộ lọc

```
Ghép trọ                        [Lọc ▾]  [Bản đồ]  [+ Đăng tin]
──────────────────────────────────────────────────────────
Giá ≤ 2.500.000đ · ≤ 3 km · Nữ · Chỉ hiện tin đã xác thực

  [ảnh]  Phòng 2 người · Quận 12
         2.300.000đ/tháng (điện nước tách)
         1.8 km → CS Nguyễn Tất Thành · ✔ SV đã verify
         Ưu tiên: ở dài hạn, không hút thuốc
         [ Xem chi tiết ]   [ Nhắn tin ]
  ────────────────────────────────────────
  [ảnh]  Tìm bạn ở ghép · Thủ Đức
         1.500.000đ/tháng · 3.6 km · ✔ SV đã verify
         [ Xem chi tiết ]   [ Nhắn tin ]
```

### 4.5. Chợ sách theo mã môn học

```
Sách giáo trình                    [Tìm sách]  [+ Đăng bán]
──────────────────────────────────────────────────────────
SÁCH CẦN CHO HỌC KỲ NÀY (từ thời khóa biểu của bạn)
  Anh văn 3 · Nguyễn Thị X · NXB Tổng Hợp     90.000đ  [Xem]
  Cấu trúc dữ liệu · Clayton Anderson         145.000đ  [Xem]
──────────────────────────────────────────────────────────
Lọc:  Mã môn ▾   Tình trạng ▾   Chỉ trao đổi ▾  CS ▾

  Giáo trình HT Web (2024) · ít ghi chú  120.000đ · TRAO_DOI
  Bán kèm: slide + đề cương 2025          [ Nhắn tin ]
```

### 4.6. Gallery

**Web Portal & Admin Console** *(ảnh chụp thực tế từ [`docs/sessions/screenshots/`](docs/sessions/screenshots/))*

| Đăng nhập | Đăng ký | Xác minh email |
|:---:|:---:|:---:|
| ![Portal Login](docs/sessions/screenshots/01_portal_login.png) | ![Portal Register](docs/sessions/screenshots/02_portal_register.png) | ![Verify Email](docs/sessions/screenshots/03_verify_email.png) |

| Trang chủ Portal | Cài đặt bảo mật | Danh bạ cơ sở | Admin Console |
|:---:|:---:|:---:|:---:|
| ![Portal Home](docs/sessions/screenshots/04_portal_sidebar_home.png) | ![Security Settings](docs/sessions/screenshots/05_settings_security.png) | ![Campuses Directory](docs/sessions/screenshots/06_campuses_directory.png) | ![Admin Console](docs/sessions/screenshots/07_admin_console.png) |

**Android** *(cập nhật ảnh chụp build mới nhất sau khi chụp màn hình kiểm thử)*

| Sự kiện | Quét QR | Thời khóa biểu | Ghép trọ | Chợ sách | UTH Buddy |
|---|---|---|---|---|---|
| _(ảnh)_ | _(ảnh)_ | _(ảnh)_ | _(ảnh)_ | _(ảnh)_ | _(ảnh)_ |

---

## 5. Kiến trúc

> Quyết định kiến trúc và phạm vi nghiệp vụ nằm trong [`docs/Design.md`](docs/Design.md) (mục 3, 4, 5). Hệ thống token giao diện/component nằm trong [`docs/Design-system.md`](docs/Design-system.md). Mục này tóm tắt + đối chiếu trực tiếp với mã nguồn thật.

### 5.1. Tổng quan

```mermaid
flowchart LR
  subgraph Client["Android: Kotlin + Compose"]
    UI["Presentation (Route / Screen / VM)"] --> Domain["Domain (UseCase / Model)"] --> Data["Data (Repositories / Cache)"]
  end
  subgraph Web["Web Portal & Admin: Next.js 14 + Refine"]
    Pages["App Router Pages"] --> Providers["Auth / Access / Data Providers + TanStack Query"]
    WebApi["Server API Routes"]
  end
  subgraph Supabase["Supabase"]
    Auth["Auth"]
    API["PostgreSQL + RLS + RPC + pgvector"]
    Storage["Storage"]
    Edge["Edge Functions"]
  end
  subgraph Firebase["Firebase Mobile Operations"]
    Crash["Crashlytics"]
    Perf["Performance"]
    Remote["Remote Config"]
    FCM["FCM Topics / Push"]
    GA4["Analytics"]
  end
  subgraph AI["AI Providers (server-only)"]
    Viettel["Viettel VAI Embedding 1B"]
    Groq["Groq (1-pass synthesis)"]
    Gemini["Gemini (Triage & Briefing)"]
  end

  Data --> Auth
  Data --> API
  Data --> Storage
  Data --> Edge
  UI --> Firebase
  Providers --> Auth
  Providers --> API
  Providers --> Storage
  WebApi --> Gemini
  WebApi --> Firebase
  Edge --> Viettel
  Edge --> Groq
  Edge --> FCM
  Web --> Vercel["Vercel"]
```

### Quyết định kiến trúc đã chốt (khớp mã nguồn hiện tại)

- **Dữ liệu và xác thực:** Supabase PostgreSQL, RLS, RPC, Auth, Storage; Android dùng `SupabaseRestClient.kt` cùng `supabase-kt` (`realtime-kt` BOM `3.8.0`) và `ktor-client-okhttp`.
- **Vận hành di động (Firebase BOM `35.2.0`):** Đã tích hợp Crashlytics, Performance Monitoring, Remote Config (gồm cờ `student_assistant_ai_enabled`), FCM Messaging và Analytics vào Gradle build (debug tắt thu thập Crashlytics/Performance; release yêu cầu `app/google-services.json`).
- **Thông báo đẩy:** Edge Function `dispatch-notification` xử lý transactional outbox, cron 6 phút, keyset cursor, retry backoff và gửi FCM; không dùng deep link FCM quá phức tạp.
- **Điểm danh và vé:** QR vé ổn định có chữ ký server; RPC `check_in_ticket_qr` chống race/trùng nguyên tử; Smart Polling / Pull-to-refresh kết hợp kiểm soát trạng thái phiên.
- **Media:** Supabase Storage + Coil 3 (`coil-compose`, `coil-network-okhttp`); ảnh hiển thị đầy đủ không cắt bằng `FullImageFrame` ở Chợ sách/Sự cố; Reels dùng Media3 ExoPlayer, YouTube Player và NewPipeExtractor.
- **Bản đồ:** OpenStreetMap (`osmdroid`) + `play-services-location` (không cần API key bản đồ trả phí).
- **Auth Android:** Modern Minimalist, Identifier-first; Google SSO dùng Android Credential Manager (`credentials-core`, `googleid`); phiên Supabase ưu tiên an toàn bộ nhớ (`supabase/README.md`), quên mật khẩu có cooldown.
- **AI phía server (zero-trust):** Không gọi LLM/Embedding key trực tiếp từ Android hoặc trình duyệt. UTH Buddy gọi qua Edge Function `student-assistant` (Viettel Embedding + Groq + guards); Admin Triage/Briefing gọi qua Next.js API routes (Gemini).
- **Web:** Next.js `14.2.x` App Router, React `18.3.1`, TypeScript `5.7.3`, Refine (`@refinedev/core`, `@refinedev/supabase`), TanStack Query `v4.36.1`, Tailwind CSS `3.4.17`, Anti-AI Design System, triển khai Vercel.

### 5.2. Layer và quy ước

| Layer | Vị trí thực tế | Vai trò | Ràng buộc |
|---|---|---|---|
| `ui` | `presentation/<module>/*Screen.kt` | Composable, `@Preview`, stateless | Không gọi repository, không `hiltViewModel()`, không logic nghiệp vụ |
| `route` | `presentation/<module>/*Route.kt` | Nối ViewModel với Screen, collect state bằng `collectAsStateWithLifecycle()` | Chỗ **duy nhất** trong module được chạm `hiltViewModel()` |
| `viewmodel` | `presentation/<module>/*ViewModel.kt` | `@HiltViewModel` + `@Inject constructor`, giữ `StateFlow<UiState>`, điều phối use case | Không tham chiếu `Context`/`Modifier`/`@StringRes`; dùng `SharingStarted.WhileSubscribed(5_000)` cho flow public |
| `domain` | `domain/model` · `domain/repository` · `domain/usecase` · `domain/qr` · `domain/validation` · `domain/analytics` | UseCase + entity thuần Kotlin, `suspend` trả `Result<T>` | Không import `android.*`/`androidx.*` (chỉ thêm `javax.inject`) |
| `data` | `data/repository` · `data/di` · `data/network` · `data/push` · `data/reels` · `data/analytics` | Repository, Supabase REST/mapper, cache in-memory (`BookListingCacheStore`), DataStore/WorkManager, `@Binds` module của từng feature | Ẩn toàn bộ chi tiết backend khỏi domain |
| `core` | `core/designsystem` · `core/util` | Design system tokens & component (`UthComponents.kt`, `Color.kt`, `Type.kt`, `Dimens.kt`, `Theme.kt`) | Feature không import lẫn nhau |

**Pattern:** Clean Architecture + **MVVM/UDF** (Screen nhận `UiState`/phát `Action`, ViewModel giữ `StateFlow`, UseCase gọi Repository), single-activity (`MainActivity.kt`), **5 tab cấp 1 type-safe** trong [`UthDestination.kt`](app/src/main/java/com/giathinh/uthconnect/presentation/navigation/UthDestination.kt): `HOME`, `REELS`, `SCANNER` (nút QR squircle nổi ở giữa), `UTILITIES`, `PROFILE`. **Hilt** đảm nhận DI, **không cài `androidx.room`** (ưu tiên cache RAM cô lập theo `sessionGeneration` + `DataStore` cho preferences). Chi tiết chuẩn kiến trúc xem [`docs/CODING_STANDARDS.md`](docs/CODING_STANDARDS.md).

### 5.3. Tech stack (theo mã nguồn hiện tại)

| Hạng mục | Phiên bản / lựa chọn | Nguồn |
|---|---|---|
| **Android Gradle Plugin** | `9.3.3` | `gradle/libs.versions.toml` |
| **Kotlin** | `2.4.21` (+ Compose & Serialization plugin) | `gradle/libs.versions.toml` |
| **Compose BOM / Material 3** | `2026.09.00` / Material 3 `1.5.0` | `gradle/libs.versions.toml` |
| **SDK** | `compileSdk = 37`, `targetSdk = 36`, `minSdk = 31` (Android 12) | `app/build.gradle.kts` |
| **Namespace / applicationId** | `com.giathinh.uthconnect` | `app/build.gradle.kts` |
| **Java / Desugaring** | `VERSION_17`, `JvmTarget.JVM_17`, `desugar_jdk_libs_nio 2.1.5` | `app/build.gradle.kts` |
| **Lifecycle & Activity** | `runtime-ktx` / `viewmodel-compose` / `runtime-compose` `2.11.0`, `activity-compose 1.13.0` | `gradle/libs.versions.toml` |
| **Navigation** | Navigation Compose `2.10.2` (5 tab `@Serializable` type-safe) | `UthDestination.kt` |
| **DI** | Hilt `2.60.1` + KSP `2.3.14` + `androidx.hilt` `1.4.0` | `gradle/libs.versions.toml` |
| **Async & Serialization** | Kotlin Coroutines, `kotlinx-serialization-json 1.13.0`, `kotlinx-collections-immutable 0.5.2` | `gradle/libs.versions.toml` |
| **Backend Client (Android)** | `supabase-kt` BOM `3.8.0` (`realtime-kt`), Ktor `3.6.1` (`ktor-client-okhttp`), `SupabaseRestClient.kt` | `app/build.gradle.kts` |
| **Google Sign-In** | Credential Manager `1.6.0`, `play-services-auth`, `googleid 1.2.1` | `gradle/libs.versions.toml` |
| **QR & Camera** | CameraX `1.6.2`, ML Kit Barcode `17.3.0`, ZXing `3.5.4` | `gradle/libs.versions.toml` |
| **Media & Image** | Coil 3 `3.6.3` (`compose`, `network-okhttp`), Media3 `1.11.1`, `androidyoutubeplayer 13.0.0`, `NewPipeExtractor v0.27.1` | `gradle/libs.versions.toml` |
| **Maps & Location** | `osmdroid 6.1.20` (OpenStreetMap), `play-services-location 21.4.0` | `gradle/libs.versions.toml` |
| **Local Storage & Work** | `datastore-preferences 1.3.0`, `work-runtime-ktx 2.12.0` *(không dùng Room)* | `gradle/libs.versions.toml` |
| **Firebase** | BOM `35.2.0`: Crashlytics, Performance, Remote Config, FCM Messaging, Analytics | `app/build.gradle.kts` |
| **Static Analysis (Android)** | Detekt `1.23.8` (+ `detekt-compose 0.6.8`), Spotless `8.11.0` (`ktlint`) | `app/build.gradle.kts` |
| **Test (Android)** | JUnit `4.13.2`, Robolectric `4.18`, `kotlinx-coroutines-test 1.11.0`, Compose UI Test, Espresso `3.7.0`, AndroidX JUnit `1.3.0` (`116` unit test + `27` androidTest files) | `app/src/test`, `app/src/androidTest` |
| **Web Framework** | Next.js `14.2.x` (`^14.2.24`), React `18.3.1`, TypeScript `5.7.3`, Tailwind CSS `3.4.17` | `web/package.json` |
| **Web State / Admin / AI** | Refine (`@refinedev/core ^4.58.0`, `@refinedev/supabase ^5.9.8`), TanStack Query `^4.36.1`, `@supabase/ssr ^0.5.2`, `@supabase/supabase-js ^2.49.1`, `@google/genai ^3.11.1`, `qrcode`, `jsqr`, `lucide-react` | `web/package.json` |
| **Web Tooling & Test** | Node.js `26.x`, ESLint `8.57.0`, Node test runner (`46` file `*.test.[cm]js`) | `web/package.json` |
| **Backend & Database** | Supabase PostgreSQL, RLS, RPC, Storage, `pgvector 0.8.2`, Edge Functions (`dispatch-notification`, `student-assistant`, `student-assistant-drafter`), PGlite SQL tests | `supabase/` |
| **CI/CD & Hosting** | GitHub Actions (`android-ci.yml`, `detekt.yml`, `web-ci.yml`, `android-release.yml`), Vercel (Web) | `.github/workflows/` |
| **Design Tokens** | Material 3 `ColorScheme` + `Typography` + `Shapes` (`core/designsystem/theme/`); Web Anti-AI Design System | `docs/Design-system.md` |

> **Ghi chú lịch sử — snapshot M0 ban đầu, đã supersede:** `:app:assembleDebug` và `:app:testDebugUnitTest` từng xanh với 5 test. Mô tả cũ về palette Navy/Gold, 4 tab placeholder, slice mẫu Utilities và việc chưa có Hilt/CI/Firebase phản ánh trạng thái lúc khởi tạo; không mô tả implementation hiện tại.
>
> **Ghi chú màu lịch sử — đã supersede:** các nhận xét về `dynamicColor` và Navy/Gold phản ánh bản v0.3. Token hiện hành được quy định tại [`docs/Design-system.md`](docs/Design-system.md); xác minh trực tiếp trong `core/designsystem` trước khi mô tả trạng thái runtime.

### 5.4. Kiến trúc Cache cô lập theo phiên (Book Marketplace Pilot — `PR #224` & `#226`)

Điểm học tập nổi bật mới nhất của repo ([`docs/plans/cache-architecture/FINAL_REPORT.md`](docs/plans/cache-architecture/FINAL_REPORT.md)):

- **Cô lập phiên & quyền (`PR #224`):** loại bỏ lưu briefing quản trị trong `localStorage`; quản lý cache theo `SessionEpoch` (`generation`, `userId`, `authScope`), `authRevocationFence`, và đồng bộ cross-tab qua `BroadcastChannel` có dedupe `eventId`. Tự dọn cache khi logout, `401`, `403` hoặc hạ quyền.
- **Tối ưu Chợ sách Android & Web (`PR #226`):** phân trang `25` tin/trang (`(created_at DESC, id ASC)`), đối soát theo `id` sau mutation (`Prefer: return=representation` / `.select(...)`) thay vì tải lại toàn bảng, chặn response cũ ghi đè bằng `BookFetchFence` / `bookMutationRevision`, đẩy search/filter/price sort lên PostgreSQL (`debounce 300ms`), `staleTime` `30s`.
- **Kết quả benchmark local 500 tin (0 ms RTT):**
  - **Web** (`node scripts/benchmark_book_cache_500.mjs`): HTTP request `-42.9%` (`7 → 4`), số dòng DB `-97.9%` (`2,502 → 52`), JSON payload `-97.9%` (`~1.06 MiB → ~22.6 KiB`), RAM cache `-95.0%`, request trùng đồng thời `-100%`.
  - **Android** (`BookListingCacheBenchmarkTest.kt`): HTTP request `-50.0%` (`6 → 3`), số dòng DB `-98.6%` (`2,002 → 28`), số entity giữ ban đầu `-95.0%` (`500 → 25`), request trùng đồng thời `-100%`.
- **Trạng thái phát hành pilot:** `GO` cho Dev, `GO` có điều kiện cho Staging (cần test thiết bị thật cho 5 kịch bản `PARTIAL`), **`NO-GO` Production** cho tới khi hoàn tất review con người và QA Staging. Migration `is_hidden` của sách và đồ thất lạc có trong repo; trạng thái áp dụng lên từng DB cần được xác nhận trước khi triển khai.

---

## 6. Data model

```mermaid
erDiagram
  USER ||--o{ EVENT_REGISTRATION : registers
  USER ||--o{ LISTING : posts
  USER ||--o{ LOST_FOUND : posts
  ORGANIZER ||--o{ EVENT : organizes
  EVENT ||--o{ EVENT_REGISTRATION : has
  EVENT_REGISTRATION ||--o| ATTENDANCE : checked_in_as
  EVENT ||--o{ ATTENDANCE : records
  LISTING ||--o{ REPORT : receives
```

> **QR không phải một entity.** QR vé ổn định được RPC Supabase ký và xác minh ở server; trạng thái "đã điểm danh" lấy từ `attendance` (theo `docs/Design.md` mục 4.2).
>
> Trong mô hình ý tưởng ban đầu, 3.2 ghép trọ và 3.6 chợ sách dùng chung khái niệm `LISTING`; trong schema triển khai thực tế trên Supabase hiện có các bảng chuyên biệt như `housing_posts` và `book_listings` để tối ưu ràng buộc và lọc riêng.

**Dữ liệu Supabase PostgreSQL.**

Các file migration trong [`supabase/migrations/`](supabase/migrations/) là những thay đổi có phiên bản cho cơ sở dữ liệu. Có thể hình dung đây là hướng dẫn để tạo hoặc cập nhật cấu trúc dữ liệu theo thứ tự: tài khoản, sự kiện và chỗ ngồi (giúp tránh cấp trùng khi nhiều người đăng ký/quét vé cùng lúc), tin trọ, sách, đồ thất lạc và các quyền truy cập. File trong repo chưa có nghĩa là đã chạy trên mọi môi trường; staging/production cần được cập nhật và xác nhận riêng.
- **Lõi & học vụ:** `profiles`, `events`, `registrations`, `attendance`, `notifications`, `notification_inbox`, `notification_dispatch_progress`, `schedules`, `grades`.
- **Cộng đồng & tiện ích:** `housing_posts` (kèm khoảng cách đường bộ & triage), `book_listings` (kèm kiểm duyệt sách), bảng đồ thất lạc (`lost_found`), báo cáo sự cố (`incidents` kèm đánh dấu trùng lặp), Reels.
- **Trợ lý AI & tri thức:** `uth_document_passages` (`pgvector 0.8.2`), bộ đếm quota (`student_assistant_quota_counters`), pipeline duyệt tri thức HITL.
- Các bảng phục vụ tính năng tương lai trong sơ đồ ý tưởng không mặc nhiên đã tồn tại trên DB.

**Bảo mật:** Supabase Auth xác thực người dùng; RLS và RPC thực thi quyền ở server (ví dụ sinh viên không tự sửa `role`, `student_id`, `student_id_verified`). Quyền truy cập Storage kiểm tra theo chính sách bucket. **Không đưa `service_role` key, `GEMINI_API_KEY`, `VIETTEL_AI_API_KEY` hay `GROQ` key vào client.** Chi tiết schema xem [`docs/data/DATABASE_SCHEMA.md`](docs/data/DATABASE_SCHEMA.md).

---

## 7. Cấu trúc thư mục

### 7.1. Cấu trúc monorepo hiện tại

Repo dùng một Gradle module Android (`:app`), ứng dụng Web trong `web/`, backend Supabase trong `supabase/`, và bộ script kiểm tra chất lượng trong `scripts/`:

```text
UTH-Connect/
├── app/                                      # Android app (:app)
│   └── src/
│       ├── main/java/com/giathinh/uthconnect/
│       │   ├── core/                         # designsystem/ (component, theme), util/
│       │   ├── data/                         # analytics/, di/, network/, push/, reels/, repository/
│       │   ├── domain/                       # analytics/, model/, qr/, repository/, usecase/, validation/
│       │   └── presentation/                 # announcement, attendance, auth, books, common, eventdetail,
│       │                                     # events, home, housing, incidents, lostfound, navigation,
│       │                                     # notification, profile, publishannouncement, reels, scanner,
│       │                                     # schedule, studentassistant, tickets, utilities
│       ├── main/res/values{,-en}/            # chuỗi song ngữ Việt / Anh
│       ├── test/                             # 116 file unit test JVM / Robolectric
│       └── androidTest/                      # 27 file Compose UI / instrumented test
├── web/                                      # Next.js 14 App Router + Refine + Tailwind CSS
│   ├── src/
│   │   ├── app/                              # Next.js pages + admin API route handlers
│   │   ├── components/ · features/ · providers/ · types/ · utils/
│   ├── .env.example                          # mẫu biến môi trường Web & server-only
│   └── *.test.{cjs,mjs}                      # 46 file test Web (Node test runner)
├── supabase/
│   ├── migrations/                           # các file SQL thay đổi cấu trúc và quyền dữ liệu
│   ├── functions/                            # dispatch-notification, student-assistant, student-assistant-drafter
│   ├── seeds/                                # issue_151_demo.sql, reels_demo.sql
│   └── tests/                                # 29 file SQL/Python/Node/Deno contract & acceptance test
├── scripts/                                  # agent-quality.mjs, architecture-check.mjs, backfill_uth_passage_embeddings.mjs, benchmark_book_cache_500.mjs
├── config/detekt/                            # cấu hình Detekt & baseline
├── docs/                                     # tài liệu chuẩn, plans/, process/, sessions/, superpowers/, web/, data/
├── .github/                                  # workflows/ (4 CI/CD) + scripts/inject_google_services.py
├── gradle/libs.versions.toml                 # Version catalog duy nhất cho Android
├── settings.gradle.kts                       # Hiện chỉ khai báo include(":app")
└── AGENTS.md                                 # Hướng dẫn & ràng buộc dành cho coding agent
```

> Cây chi tiết theo từng file có snapshot ở [`docs/process/REPO_TREE.md`](docs/process/REPO_TREE.md); dùng `rg --files` hoặc `git ls-files` để đối chiếu working tree hiện hành. Ranh giới tầng có thẩm quyền tại [`docs/CODING_STANDARDS.md`](docs/CODING_STANDARDS.md).

### 7.2. Đề xuất multi-module (lịch sử, chưa triển khai)

Repo hiện chỉ khai báo `:app` trong `settings.gradle.kts`. Sơ đồ dưới đây là proposal lưu từ roadmap cũ, không phải cấu trúc hiện hành hoặc quyết định tách module đã duyệt. Thực hiện chỉ sau quyết định kiến trúc theo `docs/Design.md` và `docs/CODING_STANDARDS.md`.

```
app/                    # shell: navigation, DI graph, theme
core/
 ├─ designsystem/       # tokens và UI primitives
 ├─ model/              # entity thuần Kotlin
 ├─ data/               # repository, Supabase/Room sources
 └─ common/             # Result, date/money fmt, dispatchers
feature/
 ├─ events/             # sự kiện + QR check-in
 ├─ housing/            # ghép trọ
 ├─ schedule/           # thời khóa biểu
 ├─ lostfound/          # đồ thất lạc
 ├─ books/              # chợ sách
 └─ auth/               # đăng nhập, verify MSSV/email trường
web/                    # Next.js App Router + TailwindCSS
docs/                   # tài liệu thiết kế và kỹ thuật
```

---

## 8. Bắt đầu nhanh & CI/CD

### 8.1. Yêu cầu

- **Android:** Android Studio **Quail 3 (2026.1.3)** hoặc bản tương thích mới hơn với AGP `9.3.3`, cùng **SDK platform Android 37** (`compileSdk = 37`)
- **JDK:** JDK 17+ (khuyến nghị **JDK 21** để đồng bộ daemon JVM với GitHub Actions)
- **Thiết bị/emulator:** **Android 12 (API 31)** trở lên
- **Web:** Node.js **`26.x`** (theo `web/package.json` và `web-ci.yml`; kiểm tra `node -v` trước khi cài)
- **Backend:** Supabase project cho staging/dev (hoặc tài khoản test staging theo `supabase/README.md`)
- **Tùy chọn:** Python 3.10+ (chạy `supabase/tests/staging_acceptance.py`), Deno (kiểm thử Edge Functions offline)

### 8.2. Build và chạy Android

> **Lưu ý repository:** Repo chính thức là `https://github.com/ThinhNguyen2005/UTH-Connect.git` (`applicationId = com.giathinh.uthconnect`). `gradle.properties` hiện đặt sẵn cờ `useSupabase=true` và cấu hình URL/publishable key dev công khai; khi trỏ sang staging/production hãy truyền qua `-P...`. File `app/google-services.json` **không** được commit trong Git — debug build vẫn chạy được nếu thiếu (Crashlytics/Google Services sẽ tự tắt kèm cảnh báo).

**Windows PowerShell** (`&&` không được hỗ trợ trên PS 5.1, dùng `;`):

```powershell
git clone https://github.com/ThinhNguyen2005/UTH-Connect.git
cd UTH-Connect
.\gradlew.bat :app:assembleDebug             # build APK debug
.\gradlew.bat :app:installDebug              # cài lên thiết bị đang kết nối
.\gradlew.bat :app:testDebugUnitTest         # unit test JVM / Robolectric
.\gradlew.bat :app:detekt :app:spotlessCheck # static analysis & formatting
.\gradlew.bat :app:connectedDebugAndroidTest # Compose UI / Espresso test (cần máy/emulator)
.\gradlew.bat :app:lintDebug                 # Android lint
```

**macOS / Linux:**

```bash
git clone https://github.com/ThinhNguyen2005/UTH-Connect.git
cd UTH-Connect
./gradlew :app:assembleDebug
./gradlew :app:installDebug
./gradlew :app:detekt :app:spotlessCheck :app:testDebugUnitTest
./gradlew :app:lintDebug
```

Build trỏ sang project Supabase staging riêng:

```powershell
.\gradlew.bat :app:assembleDebug -PuseMockData=false -PuseSupabase=true `
  '-PsupabaseUrl=https://YOUR-PROJECT.supabase.co' `
  '-PsupabasePublishableKey=sb_publishable_YOUR_KEY'
```

### 8.3. Chạy Web Portal & Admin Dashboard

```powershell
cd web
Copy-Item .env.example .env.local   # điền NEXT_PUBLIC_SUPABASE_URL và NEXT_PUBLIC_SUPABASE_ANON_KEY
npm ci
npm run dev                         # http://localhost:3000
```

Kiểm tra Web trước khi mở PR:

```powershell
cd web
npm run typecheck   # tsc --noEmit
npm run lint        # next lint
npm test            # node --test *.test.cjs *.test.mjs (46 test files)
npm run build       # next build
```

### 8.4. Backend Supabase & dịch vụ vận hành

- **Migrations & Staging Acceptance:** Xem hướng dẫn tại [`supabase/README.md`](supabase/README.md) về cập nhật schema, bootstrap admin đầu tiên, `tests/security_contract.sql` và `tests/staging_acceptance.py`.
- **Push Notifications (`dispatch-notification`):** Xem [`supabase/functions/dispatch-notification/README.md`](supabase/functions/dispatch-notification/README.md) (Vault secrets, Database Webhooks, cron 6 phút, cấu hình FCM).
- **UTH Buddy AI (`student-assistant` & `student-assistant-drafter`):** Xem [`supabase/functions/student-assistant/DEPLOYMENT.md`](supabase/functions/student-assistant/DEPLOYMENT.md) và script backfill vector `scripts/backfill_uth_passage_embeddings.mjs`.
- **Dữ liệu mẫu có sẵn trong repo:** [`supabase/seeds/issue_151_demo.sql`](supabase/seeds/issue_151_demo.sql), [`supabase/seeds/reels_demo.sql`](supabase/seeds/reels_demo.sql) (chỉ chạy trên môi trường dev/staging cô lập).

### 8.5. Quy trình CI/CD (GitHub Actions — 4 workflows)

| Workflow | File | Trigger | Công việc chính |
|---|---|---|---|
| **Android CI** | [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) | push/PR `main`, `develop`, `workflow_dispatch` | JDK 21, inject `google-services.json` (nếu có secret), `assembleDebug assembleDebugAndroidTest`, `testDebugUnitTest`, publish kết quả & upload artifacts (14 ngày) |
| **Static Analysis & Code Quality** | [`.github/workflows/detekt.yml`](.github/workflows/detekt.yml) | push/PR `main`, `develop`, `workflow_dispatch` | `./gradlew :app:detekt :app:spotlessCheck`, upload `detekt-reports` |
| **Web CI** | [`.github/workflows/web-ci.yml`](.github/workflows/web-ci.yml) | push/PR `main`, `develop`, `workflow_dispatch` | Node 26, `npm ci`, `architecture-check.mjs`, script tests, `typecheck`, `lint`, `npm test`, `npm run build` |
| **Android release APK** | [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml) | push/PR `main`, `workflow_dispatch` | PR validation (Python Firebase test + detekt + spotless + unit test + debug build); trên `main`/`workflow_dispatch`: yêu cầu `google-services.json` + keystore, build & sign APK release (`zipalign` + `apksigner`), upload artifact (30 ngày) và phát hành GitHub Release `v1.0.<run_number>` |

#### 1. Cơ chế chung & Báo cáo Artifacts
- **Concurrency:** tự hủy run cũ của cùng nhánh/PR (`cancel-in-progress: true`; riêng `android-release.yml` không hủy trên `main`).
- **PR checks & summary:** `android-ci.yml` xuất kết quả test trực tiếp qua `EnricoMi/publish-unit-test-result-action@v2`, ghi bảng `Total / Passed / Failures / Skipped` vào `$GITHUB_STEP_SUMMARY` và lưu 3 artifacts 14 ngày: `unit-test-reports`, `unit-test-results-xml`, `app-debug-apk`.
- **Android Release:** lưu artifact `uth-connect-release-apk` (30 ngày) và tự tạo GitHub Release `v1.0.${{ github.run_number }}`.
- **Quy tắc trạng thái:** workflow **FAILED** nếu bất kỳ bước build, static analysis, test hoặc kiểm tra kiến trúc nào thất bại.

#### 2. Chạy kiểm thử cục bộ & Script chất lượng
Xem [`.agents/skills/uth-quality/SKILL.md`](.agents/skills/uth-quality/SKILL.md). Từ thư mục gốc, chạy:

```powershell
# Chạy cổng chất lượng trọn gói
node scripts/agent-quality.mjs verify android
node scripts/agent-quality.mjs verify web
node scripts/agent-quality.mjs verify all
node scripts/agent-quality.mjs dslop

# Kiểm tra kiến trúc, token và vệ sinh secret
node scripts/architecture-check.mjs
node --test scripts/architecture-check.test.mjs scripts/agent-quality.test.mjs

# Benchmark cache Chợ sách (500 tin cục bộ)
node scripts/benchmark_book_cache_500.mjs

# Smoke test cục bộ (yêu cầu Web đang chạy ở cổng 3000)
node scripts/agent-quality.mjs verify smoke http://localhost:3000
```

`verify` trả nguyên mã lỗi của lệnh con; `dslop` gợi ý review diff từ merge-base `main` tới working tree cùng file chưa theo dõi. Smoke chỉ gọi loopback để kiểm tra HTTP 200 tại `/login` và chuyển hướng HTTP 307 từ `/admin` về `/login`. Không lệnh nào tự stage, commit hoặc gọi backend.

#### 3. Cấu hình GitHub Secrets & Variables
Cấu hình tại **Repository Settings → Secrets and variables → Actions**:

| Secret / Variable | Loại | Bắt buộc / Tùy chọn | Mục đích |
|---|---|:---:|---|
| `SUPABASE_URL` | Secret | Bắt buộc cho Release (tùy chọn ở Debug CI) | URL endpoint Supabase |
| `SUPABASE_PUBLISHABLE_KEY` | Secret | Bắt buộc cho Release (tùy chọn ở Debug CI) | Publishable key `sb_publishable_...` |
| `GOOGLE_WEB_CLIENT_ID` | Secret | Tùy chọn | OAuth Web Client ID cho Supabase Google Auth |
| `GOOGLE_SERVICES_JSON` | Secret | Bắt buộc cho Release (tùy chọn ở Debug CI) | Nội dung `app/google-services.json` (được validate qua `.github/scripts/inject_google_services.py`) |
| `FIREBASE_PROJECT_ID` | Variable | Bắt buộc cho Release (tùy chọn ở Debug CI) | Project ID Firebase để đối chiếu an toàn |
| `ANDROID_KEYSTORE_BASE64` | Secret | Bắt buộc cho Release | Keystore ký APK mã hóa Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | Secret | Bắt buộc cho Release | Mật khẩu keystore |
| `ANDROID_KEY_ALIAS` | Secret | Bắt buộc cho Release | Alias khóa ký release |
| `ANDROID_KEY_PASSWORD` | Secret | Bắt buộc cho Release | Mật khẩu khóa ký |
| `NEXT_PUBLIC_SUPABASE_URL` | Variable | Tùy chọn (`web-ci.yml`) | URL Supabase lúc `next build` |
| `NEXT_PUBLIC_SUPABASE_ANON_KEY` | Variable | Tùy chọn (`web-ci.yml`) | Publishable key lúc `next build` |

> **Lưu ý với Pull Request từ Fork:**
> - GitHub mặc định cấp token chỉ đọc (`read-only`) và không cấp Secrets cho PR từ fork ngoài.
> - `android-ci.yml` tự fallback về cấu hình dev mặc định và bỏ qua bước ghi comment/check khi không có quyền, giúp PR từ fork vẫn build và kiểm thử an toàn mà không dính lỗi `Resource not accessible by integration`.

---

## 9. Cấu hình môi trường

| Thành phần / biến | Vai trò | Commit? |
|---|---|:---:|
| `local.properties` | Đường dẫn Android SDK local | **Không** |
| `app/google-services.json` | Cấu hình Firebase SDK (debug thiếu sẽ tắt Firebase; release bắt buộc) | **Không** |
| `gradle.properties` | JVM args, `configuration-cache`, `android.useAndroidX=true`, cấu hình Supabase dev công khai mặc định | Có |
| `web/.env.example` | Mẫu biến môi trường Web | Có |
| `NEXT_PUBLIC_SUPABASE_URL`, `NEXT_PUBLIC_SUPABASE_ANON_KEY` | Supabase public client cho Web (không dùng `service_role`) | **Không** (đặt ở `.env.local` / Vercel) |
| `OBSERVABILITY_ADMIN_IDS`, `GA4_PROPERTY_ID`, `GA4_ANDROID_STREAM_ID`, `GA4_PROPERTY_TIMEZONE`, `GOOGLE_WIF_AUDIENCE`, `GOOGLE_SERVICE_ACCOUNT_EMAIL`, `FIREBASE_PROJECT_ID`, `OBSERVABILITY_BQ_*` | Giám sát hệ thống Web server-only (**không** gắn prefix `NEXT_PUBLIC_`) | **Không** |
| `GEMINI_API_KEY`, `GEMINI_TRIAGE_MODEL`, `GEMINI_SUMMARY_MODEL` | Gemini Admin Moderation Triage & Executive Briefing server-only | **Không** |
| Supabase Edge secrets (`WEBHOOK_SHARED_SECRET`, `FCM_SERVICE_ACCOUNT_JSON`, `VIETTEL_AI_API_KEY`, `AI_*`, `ASSISTANT_CONTEXT_SECRET`, ...) | Thông báo đẩy FCM & UTH Buddy Hybrid AI RAG | **Không** (lưu trong Supabase Secrets / Vault) |

**Seeding dữ liệu demo:**
- File seed hiện có trong repo: [`supabase/seeds/issue_151_demo.sql`](supabase/seeds/issue_151_demo.sql) (kèm [`issue_151_demo.md`](supabase/seeds/issue_151_demo.md)) và [`supabase/seeds/reels_demo.sql`](supabase/seeds/reels_demo.sql).
- *Ghi chú lịch sử:* lệnh `node scripts/seed.mjs --events 12 --rooms 30 --lostfound 25 --semester 2026-2` từng được lên kế hoạch ở README cũ nhưng **file `scripts/seed.mjs` hiện chưa tồn tại** trong repo.

---

## 10. Phạm vi học kỳ doanh nghiệp

### 10.1. Cắt / giữ (theo `docs/Design.md` mục 3 — đối chiếu thực tế)

| Nhóm | Nội dung | Quyết định / Hiện trạng |
|---|---|---|
| **Bắt buộc (MVP / Phase 1)** | Auth + Profile xác thực MSSV/email trường · 3.1 Sự kiện + QR check-in (trọn luồng, có export CSV) · Admin Dashboard duyệt Organizer | Đã triển khai Android + Web + Supabase |
| **Phase 2** | 3.3 Lịch học & Sự kiện (Calendar view) | Có màn thời khóa biểu Android cơ bản; Web chưa có lịch tổng hợp |
| **Phase 3** | 3.4 Lost & Found | Android, Web Portal, trang quản trị và migration đã có trong repo; cần xác nhận triển khai migration trên môi trường dùng chung |
| **Backlog (đã mở rộng sớm)** | 3.2 Ghép trọ · 3.6 Chợ sách · Báo cáo sự cố · Reels · UTH Buddy AI RAG · Admin AI Triage · Monitoring | Đã có mã nguồn; cần kiểm soát kiểm duyệt, QA máy thật & cổng prod trước khi mở rộng công khai |
| **Backlog (chưa mở)** | Thanh toán · iOS | Giữ ngoài bản triển khai hiện tại |
| **Không làm** | Tin tức đa chuyên mục, feed xã hội, story, video mạng xã hội tổng hợp, chat group, tích hợp API trực tiếp hệ thống quản lý đào tạo | Loại khỏi scope hiện tại |

### 10.2. Definition of Done của một feature

- [ ] Dùng token + component đã có trong `core/designsystem/` (`UthCard`, `UthPrimaryButton`, `UthStatusBadge`, `UthEmptyState`) — không tự khai màu/bo góc mới trong màn hình
- [ ] UI có `@Preview` cho trạng thái loading / empty / error, cả light + dark (dùng `UthPreview`)
- [ ] Đạt checklist design token & accessibility trong [`docs/Design-system.md`](docs/Design-system.md) mục 8 (không hardcode `.dp`/hex/`.sp`, vùng chạm ≥ `48dp`, tương phản đạt, trạng thái có icon + chữ)
- [ ] UseCase + Repository có unit test; luồng chính có Compose UI test
- [ ] Supabase RLS/RPC/Storage policies đã rà soát và kiểm chứng trên staging
- [ ] Hỗ trợ offline hoặc thông báo mất kết nối rõ ràng
- [ ] Chuỗi tiếng Việt + tiếng Anh đầy đủ trong `res/values{,-en}/strings.xml`, không hardcode trong Composable
- [ ] Layout không vỡ ở font scale lớn (preview `fontScale = 1.3f` đến `2.0f`)
- [ ] Có screenshot/GIF demo trong PR và cập nhật `docs/`
- [ ] Nhánh đặt theo `feature/<module>-<tên>` (PR thực tế gần đây nhắm vào `main`; xem ghi chú trong [`docs/process/GIT_WORKFLOW.md`](docs/process/GIT_WORKFLOW.md))
- [ ] Reviewer thứ hai approve; các cổng bắt buộc (`detekt`, `spotlessCheck`, `:app:testDebugUnitTest`, Web `typecheck`/`lint`/`test`/`build` nếu chạm Web) xanh

---

## 11. Lộ trình (Roadmap)

Ánh xạ các giai đoạn trong `docs/Design.md` mục 3 sang 12 tuần của học kỳ doanh nghiệp, kèm trạng thái thực tế trong repo:

| Mốc | Tuần | Kết quả cần đạt | Trạng thái thực tế |
|---|---|---|---|
| **M0** | 1 | Dựng nền dự án, Hilt, Navigation, Design System, CI/CD, auth cơ bản | **Đã vượt qua** (Hilt `2.60.1`, 5 tab type-safe, 4 workflow CI/CD, Detekt/Spotless; ghi chú M0 cũ đã supersede) |
| **M1** | 2–4 | 3.1 tạo/đăng ký sự kiện, `issue_ticket_qr` + `TicketQr`, RPC `check_in_ticket_qr` chống trùng | **Đã có mã nguồn & migration** |
| **M2** | 5–6 | `AttendanceScanner`, `EventStats` + export CSV, Admin Dashboard duyệt Organizer | **Đã có mã nguồn Android & Web Admin** |
| **M3** | 7–8 | Pilot 1 CLB + 60 sinh viên chạy **một sự kiện thật**; sửa lỗi bảo mật/hiệu năng ghi nhận từ pilot | *Cần ghi nhận bằng chứng vận hành thật (repo lưu test kỹ thuật, chưa thay thế pilot thực địa)* |
| **M4** | 9–10 | 3.3 Lịch học & Sự kiện (Calendar view) | **Một phần** (đã có thời khóa biểu Android cơ bản) |
| **M5** | 11–12 | 3.4 Lost & Found, báo cáo và tài liệu demo | **Có mã nguồn Android/Web; cần QA và xác nhận migration trên môi trường dùng chung** |
| **Mở rộng sau M5** | 12/2026 | Ghép trọ OSM + road distance · Chợ sách + Cache Pilot (`#224`, `#226`) · Incidents · Reels · UTH Buddy Hybrid AI RAG + HITL (`#212`–`#221`) · Gemini Triage/Briefing (`#222`–`#223`) · Observability (`#219`) · Release APK (`v1.0.554`) | **Đã merge vào `main`** (một số hạng mục còn chờ QA thiết bị thật / migration môi trường — xem mục 16) |

**Bẫy scope cần tránh:** module chưa đạt DoD thì ưu tiên gia cố chất lượng, bảo mật và kiểm thử trước khi mở rộng thêm.

**Backlog V1:** thống kê điểm rèn luyện xuất được cho Đoàn trường · mở rộng kiến trúc Cache Pilot sang `Housing`, `Events`, `Notifications`.

---

## 12. Đo lường hiệu quả

### 12.1. KPI mục tiêu cuối học kỳ (sản phẩm)

| Metric | Mục tiêu cuối học kỳ | Cách đo |
|---|---|---|
| Sinh viên đã verify (email trường hoặc MSSV do Admin duyệt) | ≥ 300 | `student_id_verified = true` |
| Sự kiện do Organizer tạo / học kỳ | ≥ 20 | `events` theo `start_at`, `status = published` |
| Tỷ lệ check-in thành công trên tổng đăng ký | ≥ 70 % | `attendance` / `registrations` |
| Vé quét lại/sai bị chặn đúng lúc | 100 % | mã lỗi trùng / hết hạn / chưa đăng ký |
| Thời gian quét một QR (p95) | ≤ 1.5 s | đo trên device tầm trung |
| Crash-free sessions | ≥ 99.5 % | Firebase Crashlytics |
| App cold start (p90) | ≤ 2 s | Macrobenchmark / Firebase Performance |
| Màn hình đạt checklist a11y/token | 100 % UI MVP | [`docs/Design-system.md`](docs/Design-system.md) mục 8 |

**Metric cho module có nội dung do người dùng đăng** (3.2, 3.4, 3.6 — chỉ đo khi đã mở chính thức): tin còn mở ≥ 90, tỷ lệ tin đã giải quyết ≥ 40 %, số tin bị báo cáo chưa xử lý ≤ 2 %.

**Dashboard giám sát:** Web Admin (`/admin/monitoring`) hiển thị GA4 (hoạt động 7/30 ngày), sẵn sàng kết nối Crashlytics & Performance Monitoring qua BigQuery SQL templates.

### 12.2. Số đo kỹ thuật hiện có trong repo

| Hạng mục | Số liệu gần nhất | Nguồn |
|---|---|---|
| Quy mô lịch sử repo | `816` commits trên `main`, tag mới nhất `v1.0.554` (`0873bf95`) | `git` |
| Android tests | `116` file unit test + `27` file `androidTest` *(báo cáo `FINAL_REPORT.md` ghi `913/913` unit tests PASS trên bản pilot)* | `app/src/` · `FINAL_REPORT.md` |
| Web tests | `46` file `*.test.[cm]js` *(báo cáo `FINAL_REPORT.md` ghi `305/305` PASS, `36/36` route build)* | `web/` · `FINAL_REPORT.md` |
| Supabase | SQL migrations · file test/contract trong `supabase/tests/` | `supabase/` |
| Benchmark Cache Chợ sách (500 tin, local) | Web: `-42.9%` HTTP, `-97.9%` rows/JSON · Android: `-50.0%` HTTP, `-98.6%` rows | `FINAL_REPORT.md` |

> Lưu ý minh bạch: số liệu `913/913` và `305/305` được trích từ báo cáo nghiệm thu trong repo tại ngày `2026-12-18`, không phải chạy lại trong lần cập nhật README này.

---

## 13. Đóng góp

### 13.1. Workflow

> `docs/process/GIT_WORKFLOW.md` ghi nhận cả `main` và `develop` tồn tại trên remote; các PR gần nhất (`#182`–`#226`) đều nhắm vào `main`. Kiểm tra nhánh đích với người giữ repo trước khi mở PR.

```powershell
git checkout main; git pull origin main
git checkout -b feature/events-qr-checkin-anh   # feature/<module>-<tên-bạn> — xem docs/process/GIT_WORKFLOW.md
# … code + test …
.\gradlew.bat detekt spotlessCheck :app:testDebugUnitTest :app:assembleDebug
# (máy RAM thấp có thể nối '-Pkotlin.compiler.execution.strategy=in-process')
git commit -m "feat(events): add QR check-in with duplicate guard"
git push -u origin feature/events-qr-checkin-anh   # rồi mở Pull Request
```

### 13.2. Quy ước commit (Conventional Commits)

`feat:` tính năng mới · `fix:` sửa lỗi · `ui:` thay đổi giao diện · `data:` repository/rules · `docs:` tài liệu · `refactor:` · `perf:` · `test:` · `chore:`
Phạm vi trong ngoặc: `(events) (housing) (schedule) (lostfound) (books) (auth) (assistant) (incidents) (reels) (web-admin) (web-security) (core) (admin)`.

### 13.3. Quy ước code

Quy tắc Kotlin/Compose/Web và kiểm thử nằm tại [`docs/CODING_STANDARDS.md`](docs/CODING_STANDARDS.md). Cây thực tế/ownership nằm tại [`docs/process/REPO_TREE.md`](docs/process/REPO_TREE.md).
- Không `runBlocking` trên main thread; DI qua Hilt, không singleton toàn cục giữ dependency, không `CompositionLocal` mang dependency.
- Chuỗi nằm trong `res/values/strings.xml` (vi) + `res/values-en/strings.xml` (en); màu/typography/spacing lấy từ `core/designsystem/theme`.
- Rethrow `CancellationException` trong khối `catch` của coroutine; không nới lỏng hoặc bỏ qua assertion test chỉ để build xanh.
- Quyết định kiến trúc lớn hiện được lưu trong `docs/plans/`, `docs/superpowers/` và `docs/sessions/` *(thư mục `docs/adr/` và `README.md` trong từng feature folder chưa được tạo)*.

### 13.4. Pull Request

Reviewer cần thấy: mô tả ngắn gọn (làm gì, vì sao), screenshot/GIF (nếu đổi UI), kết quả thực tế của các gate (`detekt`, `spotlessCheck`, unit test, Web `typecheck`/`lint`/`test`/`build`), danh sách migration/RLS/rule bảo mật đã đổi, và hướng dẫn kiểm thử từng bước.
*(Lưu ý: `.github/PULL_REQUEST_TEMPLATE.md` và `.github/CODEOWNERS` chưa có trong repo hiện tại.)*

### 13.5. Đóng góp nhỏ

Báo lỗi qua Issues với: các bước tái hiện, thiết bị/phiên bản Android hoặc trình duyệt, log hoặc ảnh chụp. Góp ý tính năng: mô tả **tình huống sử dụng thật** trong trường trước, tính năng sau.

---

## 14. Giấy phép

Dự án định hướng phát hành dưới **MIT License** *(lưu ý: file `LICENSE` hiện chưa có ở thư mục gốc của repository — chủ repo cần bổ sung trước khi phát hành công khai)*.

**Liên hệ:** `com.giathinh.uthconnect` · maintainer **ThinhNguyen2005**.

---

## 15. Cẩm nang học tập từ repository

Nếu bạn đang dùng UTH Connect để **học Android, Full-stack Next.js, Supabase hoặc AI Engineering**, dưới đây là các chủ đề thực chiến có sẵn mã nguồn & test để đọc theo:

| Chủ đề học tập | Có gì đáng xem trong repo? | Điểm bắt đầu |
|---|---|---|
| **Clean Architecture + MVVM/UDF** | Tách `Route` / `Screen` / `ViewModel` / `UseCase` / `Repository`, `StateFlow` bất biến, `SharingStarted.WhileSubscribed(5_000)` | [`docs/CODING_STANDARDS.md`](docs/CODING_STANDARDS.md), `presentation/utilities/`, `presentation/books/` |
| **DI với Hilt + Type-Safe Navigation** | `@HiltViewModel`, `@Binds` theo module, route `@Serializable` 5 tab không dùng chuỗi tự do | `data/di/`, [`UthDestination.kt`](app/src/main/java/com/giathinh/uthconnect/presentation/navigation/UthDestination.kt) |
| **Jetpack Compose Design System & a11y** | Token màu/spacing/type, font scale lớn, vùng chạm `48dp`, chuỗi song ngữ vi/en | `core/designsystem/`, [`docs/Design-system.md`](docs/Design-system.md) |
| **QR & Transaction chống race** | CameraX + ML Kit + ZXing, QR ký server, RPC chống quét trùng nguyên tử | `presentation/tickets/`, `presentation/scanner/`, `supabase/migrations/` |
| **Supabase RLS/RPC & Outbox Push** | Column privileges, khóa tự sửa role/MSSV, `dispatch-notification` outbox + cron + keyset cursor | [`supabase/README.md`](supabase/README.md), [`dispatch-notification/README.md`](supabase/functions/dispatch-notification/README.md) |
| **Hybrid AI RAG + Guardrails** | `pgvector` + Viettel Embedding + RRF, hậu kiểm chống bịa đặt, Cohort/Facet Guard, khử PII, HITL Knowledge Pipeline | [`2026-12-18-uth-buddy-hybrid-ai-rag-design.md`](docs/superpowers/specs/2026-12-18-uth-buddy-hybrid-ai-rag-design.md), `supabase/functions/student-assistant/` |
| **Cache Architecture & Benchmarking** | Cô lập phiên (`SessionEpoch`, `BroadcastChannel`), Keyset pagination, `Single-Flight`, chống stale `GET`, đo trước/sau 500 tin | [`FINAL_REPORT.md`](docs/plans/cache-architecture/FINAL_REPORT.md), `scripts/benchmark_book_cache_500.mjs` |
| **Web Next.js + Refine + AI Triage** | SSR + TanStack Query, RBAC server-side, Gemini triage/briefing server-only, Anti-AI Design System | [`web/README.md`](web/README.md), `web/src/app/admin/`, `web/src/app/api/admin/` |
| **Testing & CI/CD thực chiến** | JUnit/Robolectric, Compose UI test, PGlite SQL test, Node test, Detekt/Spotless, APK release signing trên GitHub Actions | `.github/workflows/`, `supabase/tests/`, `scripts/agent-quality.mjs` |

**Lộ trình đọc code gợi ý cho người mới (30–60 phút):**
1. Đọc [`docs/Design.md`](docs/Design.md) (nắm scope & vai trò) và [`docs/CODING_STANDARDS.md`](docs/CODING_STANDARDS.md) (nắm luật kiến trúc).
2. Mở [`UthDestination.kt`](app/src/main/java/com/giathinh/uthconnect/presentation/navigation/UthDestination.kt) rồi đọc 1 module gọn như `presentation/utilities/` để quen luồng `Route → Screen → ViewModel`.
3. Đọc `presentation/books/` + `web/src/app/books/` + [`FINAL_REPORT.md`](docs/plans/cache-architecture/FINAL_REPORT.md) để thấy cách Android & Web đồng bộ một bài toán thật.
4. Đọc [`supabase/README.md`](supabase/README.md) và `supabase/tests/staging_acceptance.py` để hiểu cách kiểm thử bảo mật quyền ở phía server.

---

## 16. Hạn chế hiện tại & cổng kiểm chứng còn mở

Ghi nhận trung thực theo đúng tài liệu và trạng thái repo tại ngày `2026-12-19`:

- **File còn thiếu so với tài liệu cũ:** `LICENSE`, `scripts/seed.mjs`, `.github/PULL_REQUEST_TEMPLATE.md`, `.github/CODEOWNERS`, `docs/adr/`, `docs/security/AUTH_CONSTRAINTS.md`.
- **Phân hệ chưa triển khai:** xử lý ảnh nhạy cảm tự động cho tin đồ thất lạc chưa triển khai.
- **Thư mục rỗng / legacy:** `supabase/functions/student-search-intent/` hiện không có file mã nguồn.
- **Database môi trường dùng chung:** repo có migration `is_hidden` cho sách và đồ thất lạc; việc đã áp dụng lên staging/production cần xác nhận với người vận hành. Không tự ý chạy migration hoặc seed lên production.
- **Cache Pilot (`PR #226`):** `NO-GO` production cho tới khi hoàn tất review con người, QA trên thiết bị thật cho 5 kịch bản `PARTIAL` (Airplane mode, xung đột 2 thiết bị, RLS đổi live, xoay màn hình/kill process, TalkBack/GPU profiler) và xác nhận schema `is_hidden` đã áp dụng ở môi trường triển khai.
- **Observability (`/admin/monitoring`):** GA4 hoạt động ở mốc 7/30 ngày; Crashlytics và Performance aggregate chưa có dữ liệu live trên dashboard tại phiên `2026-12-18` (cần phát sinh traffic từ bản release và xác minh export BigQuery).
- **Android QA thực địa:** các kịch bản camera thật, pilot CLB ngoài thực tế, và push FCM qua mọi trạng thái OS cần bằng chứng chạy trên thiết bị thật trước khi công bố vận hành rộng rãi.

---

<sub>Tài liệu này được đối chiếu trực tiếp với mã nguồn, manifests, workflows và báo cáo phiên tại `main` @ `0873bf95` (`2026-12-19`). Mọi hạng mục chưa có dữ liệu thật hoặc chưa kiểm thử thiết bị vật lý đều được ghi rõ trạng thái.</sub>

Tổng quan repository và cách build với Supabase: [Data Layer Guide](docs/data/DATA_LAYER_GUIDE.md).
