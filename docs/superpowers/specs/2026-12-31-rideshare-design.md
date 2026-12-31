# Thiết kế: Ghép xe (Ride-Sharing) cho Sinh viên UTH

- **Ngày:** 2026-12-31
- **Trạng thái:** Đã duyệt (sau 3 vòng `/grill-me` và 3 làm rõ bổ sung)
- **Quy mô:** 1 tính năng liên tầng (`Supabase Postgres + pg_cron + Realtime` + `Edge Function dispatch-notification` + `Android Kotlin/Compose/OSMDroid` + `Web Admin Next.js/Refine`)
- **Kế hoạch thi công:** [2026-12-31-rideshare.md](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/docs/superpowers/plans/2026-12-31-rideshare.md)

> [!IMPORTANT]
> **Nguyên tắc an toàn & riêng tư cốt lõi:** Client **không bao giờ** nhận tọa độ nhà thật, địa chỉ chính xác, SĐT, liên kết Zalo hoặc biển số xe trước khi hai bên chốt **Connect** (`CONFIRMED`/`COMPLETED`). Mọi thao tác ghi dữ liệu đều đi qua RPC `SECURITY DEFINER` kiểm tra `profiles.student_id_verified = true` và khóa dòng nguyên tử chống vượt ghế.

---

## 1. Mục đích & Lý do (Intent & Why)

Sinh viên UTH thường di chuyển hằng ngày giữa nơi ở và 3 cơ sở học tập, hoặc di chuyển chéo giữa các cơ sở trong khung giờ học sát nhau:
- **`CS1_QUANG_TRUNG`** — Võ Oanh, Bình Thạnh (`10.8049, 106.7168`)
- **`CS2_THU_DUC`** — Đường số 12, An Khánh, Thủ Đức (`10.7921, 106.7317`)
- **`CS3_TO_KY`** — Tô Ký, Quận 12 (`10.8657, 106.6187`)

Nhu cầu đi nhờ / chia sẻ xăng cùng đường diễn ra rời rạc qua các nhóm chat ngoài trường, khó tìm bạn thực sự đi cùng hướng, dễ lộ SĐT/vị trí nhà công khai và không có cơ chế xác nhận danh tính sinh viên UTH. Tính năng **Ghép xe** giải quyết bài toán này ngay trong ứng dụng:
1. Cho phép sinh viên đã xác thực MSSV đăng chuyến linh hoạt ở cả hai vai trò (**Tài xế** hoặc **Hành khách**) theo 3 chiều đi (`TO_CAMPUS`, `FROM_CAMPUS`, `CAMPUS_TO_CAMPUS`).
2. Ghép cặp cùng tuyến dựa trên lọc hành lang phía server bằng tọa độ thật, kết hợp ước tính độ lệch đường (detour) qua OSRM trên Android.
3. Trao đổi an toàn bằng chat Realtime trong app trước khi chốt Connect hai phía và mở thông tin liên hệ/điểm đón chính xác; chuyến đã đủ ghế tự động ẩn khỏi bản đồ.

---

## 2. Mục tiêu, Phi mục tiêu & Điều cấm

### Goals
1. **Đăng chuyến & khám phá trên bản đồ chung:** Tái dùng `osmdroid-android` và màn chọn vị trí sẵn có của Ghép trọ; mọi tài khoản sinh viên đã đăng nhập đều xem được bản đồ (`browse_ride_posts`) với vị trí đã làm mờ `200–300 m`.
2. **Ghép tuyến Hybrid 2 tầng:** SQL lọc chính xác theo hành lang tuyến (cross-track ≤ `1 500 m`, tiến độ dọc tuyến `t ∈ [-0.15, 1.05]`, lệch giờ ≤ `±45 phút`, tối đa `12` ứng viên); Android gọi OSRM tính độ lệch `+x km · +y phút` cho tối đa `8` ứng viên đầu kèm dự phòng Haversine khi lỗi/quá hạn.
3. **Chat Realtime & Connect nguyên tử hai phía:** Hỗ trợ chat theo `match_id` qua Supabase Realtime với chip trả lời nhanh, giới hạn chống spam khi `PENDING`, và chốt ghế hai phía bằng `ORDER BY id FOR UPDATE` (chuyến tự chuyển `MATCHED` và ẩn khỏi bản đồ khi đủ ghế).
4. **An toàn v1 & Kiểm duyệt Admin:** Khớp giới tính hai chiều tự khai trên từng chuyến, tiết lộ thông tin xe/mũ dư (biển số chỉ hiện sau Connect), báo cáo vi phạm, chặn hai chiều, chia sẻ thông tin chuyến đi không kèm SĐT, và màn Web Admin xử lý báo cáo kèm thống kê.
5. **Thông báo đẩy & tự hết hạn:** Tích hợp FCM qua `dispatch-notification` (deep-link `RIDE_SHARE` vào đúng màn ghép, gộp thông báo tin nhắn trong cửa sổ `30 giây`) và job `pg_cron` mỗi `5 phút` đóng chuyến quá hạn.

### Non-Goals
- **Không thanh toán trong ứng dụng:** Chỉ hỗ trợ hai nhãn phi thương mại `FREE` (Miễn phí) và `SPLIT_FUEL` (Chia tiền xăng, hai bên tự thỏa thuận ngoài app).
- **Không hỗ trợ chuyến đường dài / về quê nghỉ lễ ở v1:** Chỉ phục vụ nhu cầu đi lại quanh 3 cơ sở UTH trong hôm nay hoặc ngày mai (`Asia/Ho_Chi_Minh`).
- **Không có cổng web cho sinh viên ở v1:** Web Portal chỉ xây dựng màn quản trị `/admin/rideshare` để xử lý báo cáo và theo dõi thống kê.
- **Không self-host OSRM ở v1:** Dùng OSRM public demo server kèm User-Agent riêng, LRU cache, timeout `8 s` và fallback Haversine (self-host chỉ cân nhắc khi lưu lượng thực tế tăng cao).
- **Không có hệ thống chấm sao/uy tín dài hạn ở v1:** Kiểm soát rủi ro dựa trên xác thực MSSV, báo cáo vi phạm và chặn hai chiều.

### Anti-Goals
- **Tuyệt đối không lộ tọa độ nhà thật, địa chỉ chi tiết, SĐT, liên kết Zalo hoặc biển số xe** trước khi chốt Connect — kể cả khi gọi trực tiếp PostgREST `select * from ride_posts` hoặc `ride_post_private_details`.
- **Tuyệt đối không vượt ghế (`seats_filled > seats_total`)** hoặc tạo deadlock khi nhiều người đồng thời bấm Connect vào ghế cuối cùng.
- **Tuyệt đối không cho tài khoản chưa xác thực MSSV (`student_id_verified = false`) ghi dữ liệu** (đăng chuyến, gửi lời mời, chat, chốt, báo cáo).
- **Tuyệt đối không để người dùng đã chặn nhau** thấy chuyến của nhau trên bản đồ, gửi được lời mời hoặc tiếp tục nhắn tin trên match `PENDING` cũ.

---

## 3. Ràng buộc kỹ thuật (Constraints)

- **Bản đồ:** Không thêm thư viện bản đồ mới; chỉ sử dụng `osmdroid-android` `6.1.20` (cùng `play-services-location` `21.4.0`) đã có trong [libs.versions.toml](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/gradle/libs.versions.toml).
- **Cơ sở dữ liệu:** Không sử dụng PostGIS; lọc hành lang tuyến dùng phép chiếu phẳng cục bộ quanh TP.HCM trong SQL thuần và Haversine trong Kotlin/test.
- **Kiến trúc Android ([architecture-check.mjs](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/scripts/architecture-check.mjs)):**
  - `domain/` không import `android.*`, `androidx.*`, `dagger.*`, `javax.hilt.*`.
  - ViewModel không import `Context` hoặc Compose.
  - `*Screen*.kt` không gọi `hiltViewModel()`.
- **Design System & Đa ngôn ngữ:**
  - Không dùng literal `.dp`, `.sp`, `Color(0x…)` ngoài `core/designsystem/theme/{Dimens,Color,Type}.kt`.
  - Mọi `<string>` mới bắt buộc có đầy đủ ở cả `app/src/main/res/values/strings.xml` và `app/src/main/res/values-en/strings.xml`.
  - Web Admin tuân thủ `docs/web/ANTI_AI_DESIGN_SYSTEM.md`.
- **Bảo mật Supabase:** Client không ghi thẳng bất kỳ bảng `ride_*` nào; toàn bộ thao tác ghi đi qua RPC `security definer set search_path = ''`, thu hồi quyền thực thi từ `public, anon` và kiểm soát RLS chỉ cho phép `SELECT` đúng phạm vi.

---

## 4. Các phương án đã cân nhắc & Quyết định

| Phương án | Mô tả | Đánh đổi & Quyết định |
| :--- | :--- | :--- |
| **PA1 — Bản đồ OSMDroid dùng chung + Hybrid SQL/OSRM + Chat Realtime + Tách bảng riêng tư** *(Đã chọn)* | Tái dùng `osmdroid-android` (gom `UthOsmConfig`, thêm `UthOsmMapCanvas`), điều hướng thẳng tới `HousingLocationPickerDestination`; SQL lọc hành lang trên tọa độ thật, Android gọi OSRM tính detour kèm fallback Haversine; chat Realtime trong app; tách bảng `ride_post_private_details` và chỉ lộ qua RPC sau Connect. | **Được chọn:** Đảm bảo riêng tư tuyệt đối trước khi chốt, không đụng vào logic chọn vị trí đang ổn định của Ghép trọ, tránh tập trung lưu lượng OSRM public về một IP backend và có lịch sử chat phục vụ xử lý báo cáo. |
| **PA2 — Liên hệ Zalo trực tiếp kiểu Ghép trọ (không có chat)** | Hiện danh sách/bản đồ và cho sinh viên bấm thẳng sang Zalo giống luồng thuê/ghép trọ, không có `ride_messages` hay Connect hai phía. | **Loại:** Buộc phải lộ SĐT/Zalo hoặc thông tin xe quá sớm, không thể khóa ghế nguyên tử chống overbook, và không có ngữ cảnh hội thoại để admin kiểm chứng khi xảy ra báo cáo. |
| **PA3 — Gộp vào `HousingScreen` + gọi OSRM phía server** | Nhét tính năng Ghép xe chung luồng màn hình với Ghép trọ và gọi OSRM tập trung từ backend/Edge Function. | **Loại:** Làm tăng rủi ro hồi quy luồng Ghép trọ, trộn hai miền nghiệp vụ khác nhau (lưu trú dài hạn vs di chuyển thời gian thực) và dễ bị OSRM public demo server chặn hàng loạt theo IP backend. |

---

## 5. Các quyết định sản phẩm đã chốt

Các quyết định dưới đây được chốt qua **3 vòng `/grill-me`** và **3 điểm xác nhận khi duyệt kế hoạch**:

### 5.1. Đăng chuyến linh hoạt hai chiều & Thời gian
- **Vai trò:** `DRIVER` (tài xế) và `PASSENGER` (hành khách); `DRIVER` bắt buộc chọn `vehicle` (`MOTORBIKE` hoặc `CAR`).
- **Chiều đi:** `TO_CAMPUS` (cần `destination_campus`), `FROM_CAMPUS` (cần `origin_campus`), `CAMPUS_TO_CAMPUS` (cần cả hai và phải khác nhau; bỏ bước ghim bản đồ).
- **Số ghế:** `1..4`, mặc định `1`. Khi `seats_filled >= seats_total`, chuyến tự chuyển sang `MATCHED` và **ẩn khỏi bản đồ công khai**.
- **Thời điểm & Hạn hiệu lực:**
  - `NOW`: `departure_at = now()`, tự hết hạn sau **45 phút** (`expires_at = departure_at + 45m`).
  - `SCHEDULED`: chỉ cho phép chọn **hôm nay hoặc ngày mai** theo múi giờ `Asia/Ho_Chi_Minh`, tự hết hạn sau **15 phút kể từ giờ đi** (`expires_at = departure_at + 15m`).
- **Chống spam đăng tin & gửi lời mời:**
  - Tối đa **3** chuyến `OPEN`/người/ngày.
  - Khoảng cách tối thiểu giữa hai chuyến `OPEN` của cùng người: **45 phút**.
  - Tối đa **3** lời mời `PENDING` do một người gửi cùng lúc.
  - Job `pg_cron` (`ride-share-expire`) chạy mỗi **5 phút** (`*/5 * * * *`) chuyển các chuyến `OPEN` đã quá `expires_at` sang `EXPIRED` và hủy các match `PENDING` liên quan (`cancel_reason = 'EXPIRED'`).

### 5.2. Nhãn chi phí phi thương mại
- Chỉ chấp nhận 2 giá trị: `FREE` (Miễn phí) và `SPLIT_FUEL` (Chia tiền xăng). Mọi thỏa thuận chi phí (nếu có) diễn ra ngoài ứng dụng.

### 5.3. Tái dùng bản đồ & Tránh hồi quy Ghép trọ
- **Không refactor màn chọn vị trí của Ghép trọ:** [`HousingLocationPickerDestination`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/presentation/housing/HousingNavigation.kt#L23) đang nằm chung `UthNavHost` và trả kết quả `lat/lng/address` qua `savedStateHandle`. Màn đăng chuyến Ghép xe điều hướng thẳng tới destination này.
- Gom khối cấu hình `Configuration.getInstance()` của OSMDroid vào `presentation/common/map/UthOsmConfig.kt` (giữ nguyên hành vi trên Ghép trọ) và xây `presentation/common/map/UthOsmMapCanvas.kt` dùng chung cho overlay marker/polyline/vòng tròn mờ 250 m.

### 5.4. Phân quyền, Xác thực MSSV & Quyền riêng tư
- **Xem bản đồ:** Mọi sinh viên UTH đã đăng nhập đều xem được qua `browse_ride_posts`, chỉ nhìn thấy tọa độ mờ lệch `200–300 m`, tên/badge MSSV, khu vực mờ, giờ đi, ghế còn, chi phí, loại xe/mũ dư và ghi chú. Không có SĐT, Zalo hay biển số.
- **Ghi dữ liệu:** Đăng chuyến, gửi lời mời, nhắn tin, chốt/hủy/hoàn thành và báo cáo đều yêu cầu `profiles.student_id_verified = true` (thiếu → lỗi `STUDENT_NOT_VERIFIED`, `errcode 42501`). UI hiển thị dialog dẫn tới màn xác thực MSSV sẵn có.
- **Tách bảng riêng tư:** `exact_lat`, `exact_lng`, `exact_address`, `contact_phone`, `contact_zalo_enabled`, `vehicle_plate` nằm riêng ở `public.ride_post_private_details` (không có policy `SELECT`). Chỉ đọc được của đối phương thông qua RPC `reveal_ride_match_details(p_match_id)` khi match đạt `CONFIRMED` hoặc `COMPLETED`. Khi `contact_zalo_enabled = false`, `zalo_url` luôn trả `null`.

### 5.5. An toàn v1
- **Giới tính tự khai trên từng chuyến *(Đã duyệt Q1)*:** Do bảng `profiles` hiện chưa có cột giới tính, mỗi chuyến bắt buộc có **`author_gender`** (`MALE`/`FEMALE`) tự khai kèm **`gender_preference`** (`ANY`/`MALE`/`FEMALE`, tái dùng enum [`GenderPreference`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/domain/model/HousingListing.kt#L51-L55)). Lọc tương thích **hai chiều**: chuyến của A chỉ khớp với B khi `A.gender_preference ∈ {ANY, B.author_gender}` **và** `B.gender_preference ∈ {ANY, A.author_gender}`. Trường hợp khai sai được xử lý qua cơ chế Báo cáo.
- **Thông tin phương tiện & mũ bảo hiểm:** Loại xe (`MOTORBIKE`/`CAR`) và cờ `has_spare_helmet` hiển thị trước khi chốt để sinh viên cân nhắc an toàn; **biển số xe (`vehicle_plate`) chỉ lộ sau khi Connect**.
- **Báo cáo & chặn hai chiều:** Hỗ trợ 6 lý do báo cáo (`HARASSMENT`, `NO_SHOW`, `UNSAFE_DRIVING`, `FAKE_INFO`, `COMMERCIAL`, `OTHER`), tối đa `5` báo cáo/người/ngày (`RIDE_REPORT_LIMIT`). Chặn người dùng (`block_ride_user`) có hiệu lực hai chiều, ẩn ngay chuyến của nhau và tự động hủy các match `PENDING` giữa hai bên (`cancel_reason = 'BLOCKED'`).
- **Chia sẻ chuyến đi (`RideTripShare`):** Tạo văn bản thuần cho `Intent.ACTION_SEND` gồm tên bạn ghép, vai trò, loại xe + biển số, tuyến/cơ sở, giờ đi `HH:mm` theo `Asia/Ho_Chi_Minh`, hậu tố `"Gửi từ UTH Connect"`, và **tuyệt đối không kèm số điện thoại**.

### 5.6. Chat Realtime, Connect nguyên tử & Thông báo đẩy
- **Chat khi `PENDING`:** Bên gửi tối đa **3 tin nhắn liên tiếp** trước khi đối phương trả lời (`RIDE_CHAT_RATE_LIMIT`); ngay khi đối phương trả lời, bộ đếm reset về `0`. Hỗ trợ 4 chip trả lời nhanh (`ON_MY_WAY`, `MEET_AT_GATE`, `I_PASS_HERE`, `HAVE_HELMET`).
- **Chốt Connect hai phía:** `respond_ride_match(p_match_id, true)` khóa các dòng `ride_posts` liên quan theo thứ tự `ORDER BY id FOR UPDATE` để tránh race condition và deadlock; kiểm tra lại trạng thái `OPEN`, chưa quá hạn, chưa bị chặn và đủ ghế; cộng `seats_filled`, chuyển `MATCHED` nếu đầy và tự chuyển các match `PENDING` cạnh tranh khác sang `REJECTED`.
- **Hủy sau Connect:** Hoàn trả số ghế đã giữ; chuyến **chỉ được mở lại `OPEN` khi `now() < expires_at`** (nếu đã quá hạn thì giữ nguyên đóng/`EXPIRED`, không đưa lại lên bản đồ).
- **Đóng chat:** `chat_closes_at = now() + interval '24 hours'` sau khi match `COMPLETED` hoặc bị hủy (`CANCELLED`). Quá mốc này gửi tin bị từ chối với `RIDE_CHAT_CLOSED` và UI ẩn ô nhập liệu.
- **Thông báo đẩy FCM:** Gửi qua Edge Function `dispatch-notification` với `target_type = 'RIDE_SHARE'`, `target_id = match_id`; Android deep-link tới `RideMatchDestination(matchId)`. Thông báo tin nhắn mới được **gộp theo cửa sổ 30 giây** trên cùng `(recipient_id, match_id)`.

### 5.7. Lộ trình PR & Cờ phát hành *(Đã duyệt Q2 & Q3)*
- **Chia 3 mốc PR logic** để dễ review:
  1. **PR 1 — Backend Supabase:** Tasks 1–4 (schema/RLS, RPC vòng đời & ghép tuyến, an toàn/`pg_cron`/admin RPC và bộ test PGlite).
  2. **PR 2 — Android App:** Tasks 5–12 (domain/data/OSRM/Realtime, bản đồ dùng chung OSMDroid, 4 màn + 1 sheet, nối navigation và song ngữ `vi`/`en`).
  3. **PR 3 — Push & Web Admin:** Tasks 13–14 (migration & Edge Function notification `RIDE_SHARE`, deep-link Android, màn Admin `/admin/rideshare` và thống kê).
- **Mở module trên lưới Tiện ích:** Cập nhật [`StaticUtilityModuleRepository.kt:30`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/data/repository/StaticUtilityModuleRepository.kt#L30) chuyển `UtilityModuleId.RIDE_SHARE` từ `DeliveryPhase.BACKLOG, enabled = false` sang **`DeliveryPhase.PHASE_2, enabled = true`**.

---

## 6. Kiến trúc & Dữ liệu cốt lõi

### 6.1. Luồng tổng quan & Vòng đời chuyến

```mermaid
sequenceDiagram
    participant A as Người A (Tài xế)
    participant App as Android
    participant DB as Supabase RPC
    participant O as OSRM
    participant B as Người B (Hành khách)
    B->>App: Đăng chuyến PASSENGER (TO_CAMPUS, CS3, pin)
    App->>DB: create_ride_post
    A->>App: Mở bản đồ Ghép xe
    App->>DB: find_ride_candidates(my_post)
    DB-->>App: ≤12 ứng viên (tọa độ mờ, cross-track)
    App->>O: Tính detour cho 8 ứng viên đầu
    App-->>A: Pin + "+0.9 km · +3 phút (ước tính)"
    A->>DB: request_ride_match(B.post)
    DB-->>B: Push "Lời mời ghép xe"
    A-->>B: Chat Realtime (ride_messages)
    B->>DB: confirm_ride_match
    DB->>DB: Khóa 2 post ORDER BY id FOR UPDATE, cộng ghế, MATCHED
    DB-->>A: Push "Đã chốt" + reveal điểm đón/SĐT/biển số
```

```mermaid
stateDiagram-v2
    [*] --> OPEN
    OPEN --> MATCHED: đủ ghế sau confirm
    MATCHED --> OPEN: hủy match khi now() < expires_at
    OPEN --> EXPIRED: pg_cron (5 phút), quá expires_at
    MATCHED --> COMPLETED: complete_ride_match
    OPEN --> CANCELLED: chủ chuyến hủy
    MATCHED --> CANCELLED: chủ chuyến hủy
```

### 6.2. Sáu bảng dữ liệu & Tách quyền riêng tư
1. `public.ride_posts` — thông tin công khai của chuyến (`public_lat`/`public_lng` đã làm mờ, `area_label`, `departure_at`, `expires_at`, `seats_total`, `seats_filled`, `cost`, `author_gender`, `gender_preference`, `vehicle`, `has_spare_helmet`, `status`).
2. `public.ride_post_private_details` — `exact_lat`, `exact_lng`, `exact_address`, `contact_phone`, `contact_zalo_enabled`, `vehicle_plate`; **khóa hoàn toàn SELECT RLS**.
3. `public.ride_matches` — liên kết `target_post_id`, `requester_id`, `requester_post_id` (tự ghép nếu người gửi có chuyến `OPEN` phù hợp), `seats_requested`, `status`, `cancelled_by`, `cancel_reason`, `confirmed_at`, `completed_at`, `chat_closes_at`.
4. `public.ride_messages` — tin nhắn chat theo `match_id` (`content <= 500`, `quick_reply_code`).
5. `public.ride_reports` — báo cáo vi phạm (`reason`, `details`, `status: OPEN | REVIEWED | DISMISSED`, `admin_note`, `resolved_by`, `resolved_at`).
6. `public.ride_user_blocks` — khóa chính `(blocker_id, blocked_id)` cho chặn hai chiều.

Realtime publication `supabase_realtime` bật cho `public.ride_matches` và `public.ride_messages`.

### 6.3. Làm mờ tọa độ, Lọc hành lang & Lưu ý về ước tính detour
- **Làm mờ phía server (`create_ride_post`):** Dịch ngẫu nhiên điểm thật theo bán kính `200–300 m` và góc `θ ∈ [0, 2π)` rồi lưu vào `public_lat`/`public_lng`. Vòng tròn bán kính `250 m` trên bản đồ gợi ý vùng đón gần đúng.
- **Tầng 1 — SQL (`find_ride_candidates`):** Luôn đọc tọa độ **thật** từ `ride_post_private_details` bên trong `SECURITY DEFINER`, chiếu phẳng cục bộ quanh TP.HCM (`kx = 111320·cos(lat)`, `ky = 110574`) để lọc sơ bộ bbox `±0.03°`, sau đó kiểm tra `cross_m <= 1500`, `t ∈ [-0.15, 1.05]`, `|time_gap| <= 45 phút`, vai trò ngược, cùng chiều/cơ sở, tương thích giới tính hai chiều và không bị chặn. Riêng `CAMPUS_TO_CAMPUS` chỉ so cặp cơ sở + giờ (`cross_track_m = 0`). Trả về tối đa `12` ứng viên.
- **Tầng 2 — Android (`OsrmRideRouteEstimator` + `RideCandidateRanker`):** Gọi song song tối đa `8` ứng viên đầu (cache LRU `128` tuyến gốc `{O};{D}`, timeout `8 s`). Điểm xếp hạng (nhỏ hơn = tốt hơn): `0.6·detour_min + 0.3·time_gap_min + 0.1·pickup_km`. Khi OSRM lỗi/403/quá hạn, rơi về công thức Haversine (`extra / 333` phút ≈ `20 km/h`, `isEstimateFallback = true`) để không bao giờ treo spinner.

> [!WARNING]
> **Số `+x km · +y phút` luôn là con số ước tính (sai số ~±0.5 km).** Vì tầng 1 (server) lọc hành lang trên **tọa độ thật** còn tầng 2 (Android/OSRM) chỉ được phép nhận **tọa độ đã làm mờ 200–300 m** để bảo vệ địa chỉ nhà trước khi Connect, UI bắt buộc hiển thị rõ nhãn `"ước tính"` cạnh chỉ số detour. Ngoài ra, OSRM public demo server không có SLA và có thể giới hạn theo IP nên luôn cần User-Agent riêng, LRU cache, timeout `8 s` và fallback Haversine.

---

## 7. Tiêu chí kiểm chứng trọng tâm

1. **Chống overbooking ghế cuối:** Hai yêu cầu xác nhận cùng lúc vào ghế cuối → chỉ 1 thành công, yêu cầu còn lại nhận `RIDE_POST_FULL` / `RIDE_MATCH_NOT_PENDING`; `seats_filled` không bao giờ vượt `seats_total` (`ORDER BY id FOR UPDATE` trong `respond_ride_match` và kiểm thử 2 phiên `psql` song song trên Supabase Preview).
2. **Hủy sau Connect khi đã quá hạn:** `now() >= expires_at` thì không mở lại `OPEN` (giữ trạng thái đóng/`EXPIRED`).
3. **Cô lập người bị chặn:** Ẩn chuyến hai chiều, từ chối match/chat kể cả khi có match `PENDING` cũ.
4. **Không rò dữ liệu nhạy cảm:** `select` trực tiếp trên `ride_posts` và `ride_post_private_details` dưới role `authenticated` không bao giờ lộ tọa độ thật, SĐT hoặc biển số; `contact_zalo_enabled = false` trả `zalo_url = null`.
5. **Chịu lỗi OSRM:** Khi HTTP 403/timeout/offline, danh sách ứng viên vẫn hiển thị đầy đủ với khoảng cách Haversine và nhãn `"ước tính"`, không treo quá `8 s`.
6. **Cổng chất lượng repo:** PGlite tests xanh, Android unit test + detekt + spotless xanh, Web `tsc` + `lint` + `node --test` xanh, `node scripts/architecture-check.mjs` không vi phạm.
