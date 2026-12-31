# Ghép xe (Ride-Sharing) — Implementation Plan

> **Cho agent thực thi:** dùng `superpowers:subagent-driven-development` (khuyến nghị) hoặc `superpowers:executing-plans`, làm từng task theo checkbox `- [ ]`. Plan này đã được duyệt cùng bản thiết kế [2026-12-31-rideshare-design.md](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/docs/superpowers/specs/2026-12-31-rideshare-design.md) (chốt qua 3 vòng `/grill-me` và 3 làm rõ bổ sung).

**Mục tiêu:** Sinh viên UTH đăng chuyến (Tài xế hoặc Hành khách) tới/về/giữa các cơ sở, tìm bạn đi cùng đường gần nhất trên bản đồ, chat nhanh, chốt **Connect** hai phía; chuyến đã đủ ghế tự biến mất khỏi bản đồ.

**Kiến trúc:** Supabase giữ toàn bộ luật nghiệp vụ (RLS + RPC `SECURITY DEFINER` atomic + `pg_cron`); Android theo luồng `Route → ViewModel → UseCase → Repository`, tái dùng OSMDroid + màn chọn vị trí của Ghép trọ, thêm overlay marker/polyline; ghép 2 tầng: SQL lọc hành lang tuyến → Android gọi OSRM tính độ lệch đường (detour) cho top ứng viên. Web Portal chỉ có màn Admin xử lý báo cáo.

**Tech stack:** Postgres (Supabase, **không PostGIS**), `pg_cron`, Supabase Realtime (`realtime-kt` 3.8.0), Kotlin 2.4 / Compose / Hilt, `osmdroid-android` 6.1.20, `play-services-location` 21.4.0, OSRM public (`router.project-osrm.org`), Next.js 14 + Refine (admin), FCM qua Edge Function `dispatch-notification`.

**Spec:** [2026-12-31-rideshare-design.md](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/docs/superpowers/specs/2026-12-31-rideshare-design.md)

## Global Constraints

- Không thêm thư viện bản đồ mới; chỉ `osmdroid-android` có sẵn.
- `domain/` không import `android.*`/`androidx.*`/`dagger.*`; ViewModel không import `Context`/Compose; `*Screen*.kt` không gọi `hiltViewModel()` (theo [architecture-check.mjs](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/scripts/architecture-check.mjs)).
- Không literal `.dp`/`.sp`/`Color(0x…)` ngoài `core/designsystem/theme/{Dimens,Color,Type}.kt`.
- Mọi `<string>` mới có ở cả `values/strings.xml` và `values-en/strings.xml`.
- Client không ghi thẳng bảng `ride_*`; mọi ghi qua RPC `security definer set search_path = ''`, `revoke … from public, anon`.
- Ghi (đăng chuyến, gửi lời mời, chat, chốt) yêu cầu `profiles.student_id_verified = true` → lỗi `STUDENT_NOT_VERIFIED` (`errcode 42501`). **Xem bản đồ** chỉ cần đăng nhập.
- Hằng số nghiệp vụ (đặt trong SQL và lặp lại ở `RideShareRules.kt`):
  - Ghế: `1..4`, mặc định `1`.
  - `NOW` hết hạn sau **45 phút**; `SCHEDULED` hết hạn `departure_at + 15 phút`; chỉ cho hẹn giờ trong **hôm nay hoặc ngày mai** (giờ `Asia/Ho_Chi_Minh`).
  - Tối đa **3** chuyến `OPEN`/người/ngày, hai chuyến của cùng người cách nhau **≥ 45 phút**.
  - Tối đa **3** lời mời `PENDING` do một người gửi cùng lúc.
  - Làm mờ vị trí công khai **200–300 m**.
  - Chat đóng **24 giờ** sau `COMPLETED`/hủy; lúc `PENDING` bên gửi tối đa **3** tin liên tiếp trước khi bên kia trả lời.
  - Lọc ứng viên: lệch giờ **±45 phút**, cross-track ≤ **1 500 m**, tiến độ dọc tuyến `t ∈ [-0.15, 1.05]`, trả về ≤ **12**; OSRM chỉ cho **8** ứng viên đầu, timeout **8 s**.
  - Điểm xếp hạng: `0.6·detour_min + 0.3·time_gap_min + 0.1·pickup_km` (nhỏ hơn = tốt hơn).
- Push gộp tin nhắn: không tạo notification tin nhắn mới nếu đã có thông báo tin nhắn của cùng `match_id` trong **30 giây** gần nhất.

## Review Focus

1. **Hai người cùng bấm Connect vào ghế cuối cùng** → chỉ một người thành công, người kia nhận `RIDE_POST_FULL`; `seats_filled` không bao giờ vượt `seats_total` (test đồng thời trong Task 2).
2. **Hủy sau khi đã Connect nhưng chuyến đã quá `expires_at`** → không mở lại chuyến (giữ `EXPIRED`), chỉ báo cho bên kia (Task 2).
3. **Người bị chặn** không thấy chuyến của người chặn trên bản đồ, không gửi được lời mời/tin nhắn, kể cả khi có match `PENDING` cũ (Task 3).
4. **Tọa độ thật / SĐT / biển số rò qua PostgREST** — `select * from ride_posts` và `ride_post_private_details` từ role `authenticated` không trả về tọa độ thật (Task 1).
5. **OSRM chậm/403/offline** → bản đồ vẫn hiển thị ứng viên với khoảng cách Haversine, nhãn "ước tính", không treo spinner quá 8 s (Task 6).

---

## User Review Required

> [!IMPORTANT]
> **Giới tính chưa có trong `profiles`.** Bảng `profiles` không có cột `gender`, nên bộ lọc "Chỉ ghép với Nữ/Nam" không thể kiểm chứng. Plan đề xuất: mỗi chuyến có trường bắt buộc **`author_gender` tự khai** (`MALE`/`FEMALE`) khi đăng, cộng `gender_preference` (`ANY`/`MALE`/`FEMALE`, tái dùng enum [`GenderPreference`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/domain/model/HousingListing.kt#L51-L55)). Lọc hai chiều: chuyến của A chỉ hiện cho B nếu `A.pref ∈ {ANY, B.gender}` và `B.pref ∈ {ANY, A.gender}`. Khai sai thì xử lý qua Báo cáo.

> [!IMPORTANT]
> **Không refactor màn chọn vị trí của Ghép trọ.** Khảo sát cho thấy [`HousingLocationPickerDestination`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/presentation/housing/HousingNavigation.kt#L23) nằm chung `UthNavHost` và trả `lat/lng/address` qua `savedStateHandle`. Ghép xe sẽ **điều hướng thẳng tới màn này** thay vì tách ra component mới, nên Ghép trọ không có nguy cơ hồi quy. Chỉ phần `Configuration.getInstance()` của OSMDroid được gom vào `UthOsmConfig` (thay đổi nhỏ, giữ nguyên hành vi).

> [!WARNING]
> **Detour tính trên tọa độ đã làm mờ.** Để không lộ nhà, client chỉ nhận tọa độ công khai (lệch 200–300 m). SQL tầng 1 dùng tọa độ **thật** (đọc phía server) nên lọc hành lang chính xác; còn số `+x km / +y phút` từ OSRM ở tầng 2 là **ước tính** (sai số ~±0.5 km) và sẽ được ghi rõ "ước tính" trên UI.

> [!CAUTION]
> OSRM public demo server không có SLA và có thể chặn theo IP. Plan giữ User-Agent riêng, LRU cache, timeout 8 s và fallback Haversine. Nếu sau này lượng người dùng lớn, cần self-host OSRM — ngoài phạm vi plan này.

## Open Questions (Đã chốt)

1. ~~Đồng ý với cách xử lý giới tính tự khai ở trên?~~ → **Đã chốt: Có** — mỗi chuyến bắt buộc `author_gender` (`MALE`/`FEMALE`) tự khai, kết hợp `gender_preference` (`ANY`/`MALE`/`FEMALE`) lọc hai chiều.
2. ~~Chia thành **3 PR** để review dễ hơn: (a) Backend Task 1–4, (b) Android Task 5–12, (c) Push + Admin Task 13–14?~~ → **Đã chốt: Có** — gom theo 3 mốc PR: (a) Backend Task 1–4, (b) Android Task 5–12, (c) Push + Admin Task 13–14.
3. ~~Ghép xe giữ ở `DeliveryPhase.BACKLOG` nhưng `enabled = true`, hay chuyển sang phase khác?~~ → **Đã chốt: `DeliveryPhase.PHASE_2, enabled = true`** (cập nhật [`StaticUtilityModuleRepository.kt:30`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/data/repository/StaticUtilityModuleRepository.kt#L30) trong Task 12).

---

## Luồng tổng quan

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
    DB-->>App: ≤12 ứng viên (toạ độ mờ, cross-track)
    App->>O: detour cho 8 ứng viên đầu
    App-->>A: Pin + "+0.9 km · +3 phút"
    A->>DB: request_ride_match(B.post)
    DB-->>B: Push "Lời mời ghép xe"
    A-->>B: Chat Realtime (ride_messages)
    B->>DB: confirm_ride_match
    DB->>DB: khoá 2 post FOR UPDATE, cộng ghế, MATCHED
    DB-->>A: Push "Đã chốt" + reveal điểm đón/SĐT/biển số
```

```mermaid
stateDiagram-v2
    [*] --> OPEN
    OPEN --> MATCHED: đủ ghế sau confirm
    MATCHED --> OPEN: hủy match trước expires_at
    OPEN --> EXPIRED: pg_cron, expires_at qua
    MATCHED --> COMPLETED: complete_ride_match
    OPEN --> CANCELLED: chủ chuyến hủy
    MATCHED --> CANCELLED: chủ chuyến hủy
```

## Cấu trúc file

| Khu vực | File | Trách nhiệm |
|---|---|---|
| DB | `supabase/migrations/20261231100000_ride_share_core.sql` | Enum, 6 bảng, index, RLS, publication Realtime |
| DB | `supabase/migrations/20261231100100_ride_share_rpc.sql` | RPC đăng/tìm/mời/chốt/hủy/hoàn thành/reveal/chat |
| DB | `supabase/migrations/20261231100200_ride_share_safety_cron.sql` | Report, block, admin RPC (`admin_ride_report_context`, `admin_resolve_ride_report`, `admin_ride_share_stats`), `pg_cron` hết hạn |
| DB | `supabase/migrations/20261231100300_ride_share_notifications.sql` | `RIDE_SHARE` target type + trigger tạo notification |
| DB test | `supabase/tests/ride_share_core.test.mjs`, `ride_share_matching.test.mjs`, `ride_share_safety.test.mjs` | PGlite, theo mẫu `lost_found_moderation.test.mjs` |
| Domain | `domain/model/RideShare.kt`, `domain/model/RideShareRules.kt`, `domain/ridematch/RideCandidateRanker.kt`, `domain/repository/RideShareRepository.kt`, `domain/repository/RideRouteEstimator.kt`, `domain/usecase/rideshare/*.kt` | Model thuần, luật, xếp hạng |
| Data | `data/repository/SupabaseRideShareRepository.kt`, `data/repository/RideShareWireMapping.kt`, `data/repository/OsrmRideRouteEstimator.kt`, `data/repository/SupabaseRideRealtimeSource.kt`, `data/di/RideShareDataModule.kt` | Gọi RPC, map JSON, OSRM, Realtime |
| UI chung | `presentation/common/map/UthOsmConfig.kt`, `presentation/common/map/UthOsmMapCanvas.kt` | Cấu hình OSMDroid 1 lần; MapView có marker/polyline/circle |
| UI | `presentation/rideshare/{RideShareNavigation,map/*,create/*,detail/*,match/*,mine/*}` | 4 màn + 1 sheet |
| Push | `supabase/functions/dispatch-notification/index.ts`, `presentation/notification/NotificationNavigation.kt` | Map & deep-link `RIDE_SHARE` |
| Web | `web/src/app/admin/rideshare/page.tsx`, `web/src/utils/rideShareAdmin.ts`, `web/rideShareAdmin.test.cjs`, `web/src/components/layout/AdminLayout.tsx` | Màn Admin báo cáo |

(Mọi đường dẫn Android tương đối với `app/src/main/java/com/giathinh/uthconnect/`.)

---

## Giai đoạn 1 — Backend Supabase

### Task 1: Schema, RLS và quyền riêng tư

**Files:**
- Create: `supabase/migrations/20261231100000_ride_share_core.sql`
- Test: `supabase/tests/ride_share_core.test.mjs`

**Interfaces — Produces:**
- Enum: `ride_role (DRIVER, PASSENGER)`, `ride_direction (TO_CAMPUS, FROM_CAMPUS, CAMPUS_TO_CAMPUS)`, `ride_timing (NOW, SCHEDULED)`, `ride_cost (FREE, SPLIT_FUEL)`, `ride_vehicle (MOTORBIKE, CAR)`, `ride_post_status (OPEN, MATCHED, COMPLETED, CANCELLED, EXPIRED)`, `ride_match_status (PENDING, CONFIRMED, REJECTED, CANCELLED, COMPLETED)`.
- Campus lưu dạng `text check (… in ('CS1_QUANG_TRUNG','CS2_THU_DUC','CS3_TO_KY'))` — khớp [`UthCampus`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/domain/model/HousingListing.kt#L30-L34).

```sql
create table public.ride_posts (
  id uuid primary key default gen_random_uuid(),
  author_id uuid not null references public.profiles(id) on delete cascade,
  role public.ride_role not null,
  direction public.ride_direction not null,
  origin_campus text,          -- bắt buộc khi FROM_CAMPUS / CAMPUS_TO_CAMPUS
  destination_campus text,     -- bắt buộc khi TO_CAMPUS / CAMPUS_TO_CAMPUS
  public_lat double precision not null, public_lng double precision not null,
  area_label text not null default '' check (length(area_label) <= 120),
  timing public.ride_timing not null,
  departure_at timestamptz not null, expires_at timestamptz not null,
  seats_total smallint not null default 1 check (seats_total between 1 and 4),
  seats_filled smallint not null default 0 check (seats_filled between 0 and seats_total),
  cost public.ride_cost not null default 'FREE',
  author_gender text not null check (author_gender in ('MALE','FEMALE')),
  gender_preference text not null default 'ANY' check (gender_preference in ('ANY','MALE','FEMALE')),
  vehicle public.ride_vehicle, has_spare_helmet boolean not null default false,
  note text not null default '' check (length(note) <= 300),
  status public.ride_post_status not null default 'OPEN',
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  check (role = 'PASSENGER' or vehicle is not null)
);
-- ride_post_private_details(post_id pk fk, exact_lat, exact_lng, exact_address, contact_phone,
--   contact_zalo_enabled bool default true, vehicle_plate text)
-- ride_matches(id, target_post_id, requester_id, requester_post_id null, seats_requested 1..4,
--   status, cancelled_by, cancel_reason, confirmed_at, completed_at, chat_closes_at, created_at, updated_at)
--   unique (target_post_id, requester_id) where status in ('PENDING','CONFIRMED')
-- ride_messages(id, match_id, sender_id, content <=500, quick_reply_code null, created_at)
-- ride_reports(id, reporter_id, reported_user_id, post_id null, match_id null, reason, details <=1000,
--   status OPEN|REVIEWED|DISMISSED, admin_note, resolved_by, resolved_at, created_at)
-- ride_user_blocks(blocker_id, blocked_id, created_at, primary key (blocker_id, blocked_id))
```

RLS (chỉ `select`, không có policy ghi):
- `ride_posts`: `authenticated` đọc `status = 'OPEN'` **và không bị chặn hai chiều**, hoặc là chủ chuyến, hoặc là đối phương trong match của chuyến đó.
- `ride_post_private_details`: không policy select nào (chỉ RPC reveal).
- `ride_matches` / `ride_messages`: chỉ requester hoặc chủ `target_post`.
- `ride_reports`: reporter đọc của mình; `is_admin()` đọc tất cả. `ride_user_blocks`: chỉ `blocker_id`.
- `alter publication supabase_realtime add table public.ride_matches, public.ride_messages;`

- [ ] **Step 1: Viết test PGlite thất bại** `ride_share_core.test.mjs`: dựng stub `auth.uid()`, `profiles(id, role, student_id_verified)`, `is_admin()` như mẫu lost-found, rồi khẳng định:
  - `set role authenticated` + sub = người lạ: `select count(*) from ride_post_private_details` → `0`.
  - Chuyến `MATCHED` của người khác không hiện trong `select from ride_posts`.
  - `insert into ride_posts …` từ `authenticated` → lỗi `permission denied`.
  - Chèn `seats_filled = 5` → vi phạm check.
- [ ] **Step 2: Chạy** `PGLITE_ROOT=$PGLITE_ROOT node --test supabase/tests/ride_share_core.test.mjs` → FAIL (bảng chưa có).
- [ ] **Step 3: Viết migration** như trên (idempotent `if not exists`, bao trong `begin/commit`, comment đầu file theo phong cách migration Housing).
- [ ] **Step 4: Chạy lại** → PASS.
- [ ] **Step 5: Commit** `feat(rideshare): schema, RLS và tách dữ liệu riêng tư`.

### Task 2: RPC đăng chuyến, mời, chốt, hủy, hoàn thành, reveal

**Files:**
- Create: `supabase/migrations/20261231100100_ride_share_rpc.sql`
- Test: `supabase/tests/ride_share_core.test.mjs` (thêm case)

**Interfaces — Produces (tất cả `returns` JSON hoặc uuid, lỗi bằng `raise exception '<CODE>' using errcode = 'P0001'`):**
- `create_ride_post(p_payload jsonb) returns uuid` — payload khóa: `role, direction, origin_campus, destination_campus, exact_lat, exact_lng, exact_address, area_label, timing, departure_at, seats_total, cost, author_gender, gender_preference, vehicle, has_spare_helmet, vehicle_plate, contact_phone, contact_zalo_enabled, note`.
- `cancel_ride_post(p_post_id uuid) returns void`
- `request_ride_match(p_target_post_id uuid, p_seats smallint, p_message text) returns uuid`
- `respond_ride_match(p_match_id uuid, p_accept boolean) returns void` — chỉ chủ `target_post`.
- `cancel_ride_match(p_match_id uuid, p_reason text) returns void` — cả hai phía.
- `complete_ride_match(p_match_id uuid) returns void`
- `reveal_ride_match_details(p_match_id uuid) returns jsonb` — `{exact_lat, exact_lng, exact_address, contact_phone, zalo_url|null, vehicle_plate|null}` của **đối phương**.
- `list_my_ride_matches() returns table(...)` — đọc danh sách match của người dùng hiện tại kèm `counterpart_name`, trạng thái, ghế yêu cầu và `chat_closes_at`.
- Mã lỗi: `STUDENT_NOT_VERIFIED`, `RIDE_POST_LIMIT`, `RIDE_POST_TIME_CONFLICT`, `RIDE_INVALID_DEPARTURE`, `RIDE_POST_NOT_OPEN`, `RIDE_POST_FULL`, `RIDE_SELF_MATCH`, `RIDE_ROLE_MISMATCH`, `RIDE_GENDER_MISMATCH`, `RIDE_BLOCKED`, `RIDE_PENDING_LIMIT`, `RIDE_MATCH_NOT_FOUND`, `RIDE_MATCH_FORBIDDEN`, `RIDE_MATCH_NOT_PENDING`, `RIDE_MATCH_NOT_CONFIRMED`.

Thuật toán làm mờ trong `create_ride_post` (chỉ ở server):

```sql
v_r := 200 + random() * 100;               -- mét
v_theta := random() * 2 * pi();
v_public_lat := p_exact_lat + (v_r * cos(v_theta)) / 111320;
v_public_lng := p_exact_lng + (v_r * sin(v_theta)) / (111320 * cos(radians(p_exact_lat)));
```

Luồng chốt trong `respond_ride_match(..., true)` (chống race & deadlock):

```sql
perform 1 from public.ride_posts
  where id in (v_target_post_id, v_requester_post_id)   -- requester_post_id có thể null
  order by id for update;
-- kiểm tra lại: target OPEN, seats_filled + seats_requested <= seats_total, chưa bị chặn
update ride_posts set seats_filled = seats_filled + v_seats,
       status = case when seats_filled + v_seats >= seats_total then 'MATCHED' else status end
 where id = v_target_post_id;
-- requester_post (nếu có): seats_filled += 1 bên chiều ngược lại, MATCHED khi đủ
-- nếu target vừa MATCHED: các match PENDING khác của target -> REJECTED
update ride_matches set status='CONFIRMED', confirmed_at=now() where id = p_match_id;
```

`cancel_ride_match` khi `CONFIRMED`: hoàn ghế; nếu `now() < expires_at` thì `status = 'OPEN'`, ngược lại giữ nguyên (không mở lại); đặt `chat_closes_at = now() + interval '24 hours'`. `request_ride_match` tự gắn `requester_post_id` = chuyến `OPEN` của người gửi có vai trò ngược, cùng chiều/cơ sở, lệch giờ ≤ 45 phút (nếu có).

- [ ] **Step 1: Thêm test thất bại:**
  - `create_ride_post` bởi user chưa xác thực → `STUDENT_NOT_VERIFIED`.
  - Tạo chuyến thứ 4 trong ngày → `RIDE_POST_LIMIT`; hai chuyến cách 30 phút → `RIDE_POST_TIME_CONFLICT`.
  - Khoảng cách giữa `public_lat/lng` và tọa độ thật nằm trong `[190, 310]` m (Haversine trong test).
  - `NOW` → `expires_at - departure_at = 45 phút`; `SCHEDULED` → `expires_at = departure_at + 15 phút`; `departure_at` ngày kia → `RIDE_INVALID_DEPARTURE`.
  - **Ghế cuối:** chuyến 1 ghế, hai match `PENDING`; xác nhận match 1 → `MATCHED`, match 2 tự thành `REJECTED`; xác nhận match 2 → `RIDE_MATCH_NOT_PENDING`.
  - **Đồng thời:** hai kết nối PGlite? (PGlite đơn luồng) — thay bằng khẳng định câu lệnh `FOR UPDATE` có trong `pg_get_functiondef('respond_ride_match')` và test tuần tự ở trên; test thật đồng thời chạy ở Supabase Preview (xem Verification).
  - `reveal_ride_match_details` khi `PENDING` → `RIDE_MATCH_NOT_CONFIRMED`; khi `CONFIRMED` trả đúng SĐT của đối phương; `contact_zalo_enabled=false` → `zalo_url` null.
  - Hủy sau Connect khi còn hạn → chuyến về `OPEN`, `seats_filled` giảm; khi đã quá hạn → không về `OPEN`.
- [ ] **Step 2: Chạy** → FAIL.
- [ ] **Step 3: Viết migration RPC.**
- [ ] **Step 4: Chạy** → PASS.
- [ ] **Step 5: Commit** `feat(rideshare): RPC vòng đời chuyến và Connect atomic`.

### Task 3: Tìm ứng viên (lọc hành lang tuyến) + chat

**Files:**
- Modify: `supabase/migrations/20261231100100_ride_share_rpc.sql`
- Test: `supabase/tests/ride_share_matching.test.mjs`

**Interfaces — Produces:**
- `find_ride_candidates(p_post_id uuid) returns table(post_id uuid, author_id uuid, display_name text, avatar_url text, student_verified boolean, role ride_role, public_lat double precision, public_lng double precision, area_label text, departure_at timestamptz, seats_left smallint, cost ride_cost, vehicle ride_vehicle, has_spare_helmet boolean, gender_preference text, note text, cross_track_m integer, time_gap_min integer)` — chạy trên chuyến `OPEN` của chính mình.
- `browse_ride_posts(p_direction ride_direction, p_campus text, p_role ride_role default null) returns setof` (cùng cột, cross_track/time_gap null) — để người chưa đăng chuyến hoặc chưa xác thực vẫn xem bản đồ.
- `send_ride_message(p_match_id uuid, p_content text, p_quick_reply_code text default null) returns uuid` — lỗi thêm `RIDE_CHAT_CLOSED`, `RIDE_CHAT_RATE_LIMIT`.
- Helper `private.ride_cross_track(o_lat, o_lng, d_lat, d_lng, p_lat, p_lng) returns record(cross_m double precision, t double precision)`.

Xác định tuyến O→D của **tài xế** và điểm P của **hành khách** (luôn dùng tọa độ thật, đọc trong `security definer`):
- `TO_CAMPUS`: O = pin tài xế, D = cơ sở đích, P = pin hành khách.
- `FROM_CAMPUS`: O = cơ sở xuất phát, D = pin tài xế (điểm về), P = pin hành khách (điểm xuống).
- `CAMPUS_TO_CAMPUS`: chỉ so cặp cơ sở + giờ; `cross_track_m = 0`.

```sql
-- phép chiếu phẳng cục bộ quanh TP.HCM
kx := 111320 * cos(radians(o_lat)); ky := 110574;
dx := (d_lng - o_lng) * kx;  dy := (d_lat - o_lat) * ky;
px := (p_lng - o_lng) * kx;  py := (p_lat - o_lat) * ky;
len2 := greatest(dx*dx + dy*dy, 1);
t := (px*dx + py*dy) / len2;
tc := least(greatest(t, 0), 1);
cross_m := sqrt((px - tc*dx)^2 + (py - tc*dy)^2);
```

Điều kiện lọc: vai trò ngược nhau, cùng `direction` + cơ sở, `status='OPEN'`, `expires_at > now()`, không phải chính mình, không bị chặn hai chiều, giới tính tương thích hai chiều, `abs(departure gap) <= 45 phút`, `cross_m <= 1500`, `t between -0.15 and 1.05`, còn ghế. Sắp theo `cross_m + 30 * time_gap_min`, `limit 12`. Lọc thô trước bằng bounding box ±0.03° quanh đoạn O→D để dùng index.

- [ ] **Step 1: Test thất bại** với tọa độ thật quanh CS3 (`10.8657, 106.6187`): tài xế O = `10.8300, 106.6600` → CS3; hành khách P1 nằm giữa tuyến (`10.8480, 106.6390`) được trả về với `cross_track_m < 300`; P2 phía ngược (`10.8000, 106.7000`) không trả về; P3 lệch giờ 60 phút không trả về; P4 `gender_preference='FEMALE'` mà tài xế `MALE` không trả về; P5 đã chặn tài xế không trả về; `limit` 12 khi có 15 ứng viên.
- [ ] **Step 2: Test chat:** người gửi tin thứ 4 liên tiếp khi `PENDING` → `RIDE_CHAT_RATE_LIMIT`; sau khi bên kia trả lời thì gửi tiếp được; sau `chat_closes_at` → `RIDE_CHAT_CLOSED`; người thứ ba gửi → `RIDE_MATCH_FORBIDDEN`.
- [ ] **Step 3: Chạy** `node --test supabase/tests/ride_share_matching.test.mjs` → FAIL.
- [ ] **Step 4: Cài đặt** RPC + helper.
- [ ] **Step 5: Chạy** → PASS. **Commit** `feat(rideshare): tìm ứng viên theo hành lang tuyến và chat`.

### Task 4: Báo cáo, chặn, Admin RPC, pg_cron hết hạn

**Files:**
- Create: `supabase/migrations/20261231100200_ride_share_safety_cron.sql`
- Test: `supabase/tests/ride_share_safety.test.mjs`

**Interfaces — Produces:**
- `report_ride_user(p_reported_user_id uuid, p_post_id uuid, p_match_id uuid, p_reason text, p_details text) returns uuid` — `p_reason in ('HARASSMENT','NO_SHOW','UNSAFE_DRIVING','FAKE_INFO','COMMERCIAL','OTHER')`; tối đa 5 báo cáo/người/ngày (`RIDE_REPORT_LIMIT`).
- `block_ride_user(p_blocked_id uuid) returns void` — đồng thời hủy các match `PENDING` giữa hai người.
- `unblock_ride_user(p_blocked_id uuid) returns void`
- `admin_ride_report_context(p_report_id uuid) returns jsonb` — yêu cầu `is_admin()` (`42501`); trả thông tin báo cáo, tóm tắt chuyến liên quan (khu vực, chiều, cơ sở, trạng thái, tác giả) và 20 tin nhắn cuối của `match_id` (nếu có) phục vụ drawer Admin ở Task 14.
- `admin_resolve_ride_report(p_report_id uuid, p_status text, p_note text, p_close_post boolean) returns void` — yêu cầu `is_admin()`.
- `admin_ride_share_stats() returns jsonb` — yêu cầu `is_admin()`; trả `{ open_by_campus: { CS1_QUANG_TRUNG, CS2_THU_DUC, CS3_TO_KY }, matches_7d_total, matches_7d_confirmed, open_reports }` phục vụ thẻ thống kê ở Task 14.
- `private.expire_ride_posts() returns integer` — `OPEN` & `expires_at <= now()` → `EXPIRED`; match `PENDING` của các chuyến đó → `CANCELLED` với `cancel_reason = 'EXPIRED'`.
- `cron.schedule('ride-share-expire', '*/5 * * * *', 'select private.expire_ride_posts()')` (bọc `if exists extension pg_cron`, theo mẫu job dispatch có sẵn).

- [ ] **Step 1: Test thất bại:** block xong thì `find_ride_candidates` hai phía không thấy nhau, `request_ride_match` → `RIDE_BLOCKED`, match `PENDING` cũ thành `CANCELLED`; báo cáo thứ 6 trong ngày → `RIDE_REPORT_LIMIT`; student gọi `admin_resolve_ride_report` / `admin_ride_report_context` / `admin_ride_share_stats` → `42501`; `expire_ride_posts()` trả về đúng số chuyến hết hạn và chuyển trạng thái.
- [ ] **Step 2: Chạy** → FAIL. **Step 3: Cài đặt.** **Step 4: Chạy** → PASS.
- [ ] **Step 5: Commit** `feat(rideshare): báo cáo, chặn, admin và tự hết hạn`.

---

## Giai đoạn 2 — Lõi Android (domain + data)

### Task 5: Domain model, luật và xếp hạng ứng viên

**Files:**
- Create: `domain/model/RideShare.kt`, `domain/model/RideShareRules.kt`, `domain/ridematch/RideCandidateRanker.kt`, `domain/repository/RideShareRepository.kt`, `domain/repository/RideRouteEstimator.kt`
- Test: `app/src/test/java/com/giathinh/uthconnect/domain/ridematch/RideCandidateRankerTest.kt`, `…/domain/model/RideShareRulesTest.kt`

**Interfaces — Produces:**

```kotlin
enum class RideRole { DRIVER, PASSENGER }
enum class RideDirection { TO_CAMPUS, FROM_CAMPUS, CAMPUS_TO_CAMPUS }
enum class RideTiming { NOW, SCHEDULED }
enum class RideCost { FREE, SPLIT_FUEL }
enum class RideVehicle { MOTORBIKE, CAR }
enum class RideGender { MALE, FEMALE }
enum class RidePostStatus { OPEN, MATCHED, COMPLETED, CANCELLED, EXPIRED }
enum class RideMatchStatus { PENDING, CONFIRMED, REJECTED, CANCELLED, COMPLETED }
data class GeoPoint(val latitude: Double, val longitude: Double)   // domain, không phải osmdroid
data class RidePostDraft(/* khớp payload create_ride_post */)
data class RidePost(val id: String, val authorId: String, val role: RideRole, val direction: RideDirection,
    val originCampus: UthCampus?, val destinationCampus: UthCampus?, val publicLocation: GeoPoint,
    val areaLabel: String, val departureAt: Instant, val expiresAt: Instant, val seatsTotal: Int,
    val seatsFilled: Int, val cost: RideCost, val genderPreference: GenderPreference,
    val vehicle: RideVehicle?, val hasSpareHelmet: Boolean, val note: String, val status: RidePostStatus)
data class RideCandidate(val post: RidePost, val authorName: String, val avatarUrl: String?,
    val crossTrackM: Int?, val timeGapMin: Int?, val estimate: RouteDetour? = null)
data class RouteDetour(val extraMeters: Int, val extraMinutes: Int, val isEstimateFallback: Boolean)
data class RideMatch(val id: String, val targetPostId: String, val requesterId: String,
    val counterpartName: String, val status: RideMatchStatus, val seatsRequested: Int, val chatClosesAt: Instant?)
data class RideMessage(val id: String, val matchId: String, val senderId: String, val content: String,
    val quickReplyCode: String?, val createdAt: Instant)
data class RideRevealedDetails(val exactLocation: GeoPoint, val address: String, val phone: String,
    val zaloUrl: String?, val vehiclePlate: String?)
sealed interface RideShareFailure { /* NotVerified, PostLimit, TimeConflict, PostFull, Blocked,
    PendingLimit, ChatClosed, ChatRateLimited, NotFound, Network, Unknown */ }

interface RideShareRepository {
    suspend fun createPost(draft: RidePostDraft): Result<String>
    suspend fun cancelPost(postId: String): Result<Unit>
    suspend fun myPosts(): Result<List<RidePost>>
    suspend fun browse(direction: RideDirection, campus: UthCampus, role: RideRole?): Result<List<RideCandidate>>
    suspend fun candidatesFor(postId: String): Result<List<RideCandidate>>
    suspend fun requestMatch(targetPostId: String, seats: Int, message: String): Result<String>
    suspend fun respondMatch(matchId: String, accept: Boolean): Result<Unit>
    suspend fun cancelMatch(matchId: String, reason: String): Result<Unit>
    suspend fun completeMatch(matchId: String): Result<Unit>
    suspend fun myMatches(): Result<List<RideMatch>>
    suspend fun reveal(matchId: String): Result<RideRevealedDetails>
    suspend fun messages(matchId: String): Result<List<RideMessage>>
    suspend fun sendMessage(matchId: String, content: String, quickReplyCode: String?): Result<String>
    fun observeMatch(matchId: String): Flow<RideMatchChange>   // MessageInserted | StatusChanged
    suspend fun report(userId: String, postId: String?, matchId: String?, reason: String, details: String): Result<Unit>
    suspend fun block(userId: String): Result<Unit>
}
interface RideRouteEstimator {
    suspend fun detour(origin: GeoPoint, destination: GeoPoint, via: GeoPoint): RouteDetour?
    suspend fun routeGeometry(points: List<GeoPoint>): List<GeoPoint>?
}
object RideCandidateRanker {
    fun score(c: RideCandidate, pickupKm: Double): Double
    fun rank(candidates: List<RideCandidate>, me: GeoPoint): List<RideCandidate>
}
```

- [ ] **Step 1: Test thất bại** `RideCandidateRankerTest`:
  - `score` với `detour 3 phút, gap 10 phút, pickup 1 km` = `0.6*3 + 0.3*10 + 0.1*1 = 4.9`.
  - Ứng viên không có `estimate` dùng `crossTrackM/1000 * 3` phút làm detour thay thế (≈ 20 km/h) và vẫn xếp sau ứng viên có detour nhỏ hơn.
  - `rank` ổn định với điểm bằng nhau (giữ thứ tự gốc).
- [ ] **Step 2:** `RideShareRulesTest`: `expiresAt(NOW, t) == t + 45m`, `expiresAt(SCHEDULED, t) == t + 15m`, `isDepartureAllowed` từ chối ngày kia theo `Asia/Ho_Chi_Minh`, `SEATS = 1..4`.
- [ ] **Step 3: Chạy** `./gradlew :app:testDebugUnitTest --tests "*RideCandidateRankerTest" --tests "*RideShareRulesTest"` → FAIL.
- [ ] **Step 4: Cài đặt** model + ranker (Kotlin thuần, dùng `java.time.Instant`).
- [ ] **Step 5: Chạy** → PASS. **Commit** `feat(rideshare): domain model và xếp hạng ứng viên`.

### Task 6: OSRM detour estimator

**Files:**
- Create: `data/repository/OsrmRideRouteEstimator.kt`
- Modify: `data/repository/SupabaseHousingRepository.kt` — chỉ tách hằng `OSRM_BASE_URL`, `OSRM_USER_AGENT` và hàm đọc body có timeout sang `data/repository/OsrmHttp.kt` để dùng chung (không đổi hành vi).
- Test: `app/src/test/java/com/giathinh/uthconnect/data/repository/OsrmRideRouteEstimatorTest.kt`

**Interfaces:** Consumes `RideRouteEstimator`, `GeoPoint`, `CampusReference.distanceMeters`. Produces `class OsrmRideRouteEstimator @Inject constructor(private val http: OsrmHttp) : RideRouteEstimator`.

- `detour`: 2 request `route/v1/driving/{O};{D}?overview=false` (cache LRU 128 theo khóa làm tròn 4 chữ số) và `{O};{via};{D}`; `extraMeters = d2 - d1` (kẹp ≥ 0), `extraMinutes = round((t2 - t1)/60)`.
- Lỗi/timeout 8 s → trả `RouteDetour` Haversine: `extra = hav(O,via)+hav(via,D)-hav(O,D)`, phút = `extra / 333` (≈ 20 km/h), `isEstimateFallback = true`.
- `routeGeometry`: `overview=full&geometries=geojson`, parse `coordinates` `[lng,lat]`.

- [ ] **Step 1: Test thất bại** với `FakeOsrmHttp`: JSON mẫu `{"routes":[{"distance":5000,"duration":600}]}` và `{"routes":[{"distance":5900,"duration":780}]}` → `RouteDetour(900, 3, false)`; HTTP 403 → `isEstimateFallback = true` và `extraMeters > 0`; gọi `detour` hai lần cùng O/D chỉ tạo 3 request (cache tuyến gốc); geometry trả về đúng thứ tự lat/lng.
- [ ] **Step 2: Chạy** `./gradlew :app:testDebugUnitTest --tests "*OsrmRideRouteEstimatorTest"` → FAIL.
- [ ] **Step 3: Cài đặt**, chạy thêm `--tests "*SupabaseHousingDistanceRoutingTest"` để chắc Housing không đổi.
- [ ] **Step 4:** PASS. **Commit** `feat(rideshare): ước tính độ lệch tuyến bằng OSRM có fallback`.

### Task 7: Supabase repository, Realtime, DI

**Files:**
- Create: `data/repository/SupabaseRideShareRepository.kt`, `data/repository/RideShareWireMapping.kt`, `data/repository/SupabaseRideRealtimeSource.kt`, `data/di/RideShareDataModule.kt`
- Test: `app/src/test/java/com/giathinh/uthconnect/data/repository/RideShareWireMappingTest.kt`, `…/SupabaseRideShareRepositoryTest.kt`

**Interfaces:** Consumes `SupabaseRestClient.rpc(...)` ([SupabaseRestClient.kt:458](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/data/repository/SupabaseRestClient.kt#L458)), mẫu Realtime trong `SupabaseNotificationBadgeChanges.kt`. Produces binding `RideShareRepository` và `RideRouteEstimator` (`@Singleton`) trong `RideShareDataModule`.

- Map mã lỗi Postgres → `RideShareFailure` trong `RideShareWireMapping.toFailure(code: String)`.
- `SupabaseRideRealtimeSource.observe(matchId)`: `postgresChangeFlow<PostgresAction.Insert>` trên `ride_messages` filter `match_id=eq.$id` + `PostgresAction.Update` trên `ride_matches` filter `id=eq.$id`; `setAuth()` mỗi 60 s; retry 5 s; khi reconnect thì gọi lại `messages(matchId)` để không mất tin.

- [ ] **Step 1: Test thất bại:** JSON `find_ride_candidates` mẫu → `RideCandidate` đúng campus/enum/`Instant`; mã `RIDE_POST_FULL` → `RideShareFailure.PostFull`; `STUDENT_NOT_VERIFIED` → `NotVerified`; JSON thiếu `vehicle` với `PASSENGER` → `null` không crash.
- [ ] **Step 2: Chạy** → FAIL. **Step 3: Cài đặt.** **Step 4:** PASS.
- [ ] **Step 5: Commit** `feat(rideshare): repository Supabase, realtime và DI`.

### Task 8: Use case

**Files:**
- Create: `domain/usecase/rideshare/{CreateRidePostUseCase,FindRideCandidatesUseCase,BrowseRidePostsUseCase,RequestRideMatchUseCase,RespondRideMatchUseCase,CancelRideMatchUseCase,CompleteRideMatchUseCase,RevealRideMatchUseCase,SendRideMessageUseCase,ObserveRideMatchUseCase,ReportRideUserUseCase,BlockRideUserUseCase,GetMyRideActivityUseCase}.kt`
- Test: `app/src/test/java/com/giathinh/uthconnect/domain/usecase/rideshare/FindRideCandidatesUseCaseTest.kt`, `CreateRidePostUseCaseTest.kt`, `app/src/test/.../fake/FakeRideShareRepository.kt`, `FakeRideRouteEstimator.kt`

Use case đáng chú ý:
- `FindRideCandidatesUseCase(postId, me: GeoPoint, routeOrigin, routeDestination): Result<List<RideCandidate>>` — gọi `candidatesFor`, rồi **song song tối đa 8** `estimator.detour(...)` (`coroutineScope { async }`), gắn `estimate`, gọi `RideCandidateRanker.rank`.
- `CreateRidePostUseCase` kiểm tra local trước (`RideShareRules`): ghế `1..4`, xe bắt buộc với `DRIVER`, giờ hợp lệ → trả `Result.failure(RideShareFailure.InvalidInput(field))` trước khi gọi mạng.

- [ ] **Step 1: Test thất bại:** 12 ứng viên → estimator được gọi đúng 8 lần, 4 ứng viên còn lại vẫn có mặt với `estimate = null`; estimator ném lỗi cho 1 ứng viên → các ứng viên khác vẫn có detour; `CreateRidePostUseCase` với `DRIVER` thiếu xe → `InvalidInput(VEHICLE)` và repository không được gọi.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5: Commit** `feat(rideshare): use case ghép xe`.

---

## Giai đoạn 3 — Giao diện Android

### Task 9: Bản đồ OSMDroid dùng chung

**Files:**
- Create: `presentation/common/map/UthOsmConfig.kt`, `presentation/common/map/UthOsmMapCanvas.kt`, `presentation/common/map/MapPin.kt`
- Modify: `presentation/housing/location/HousingLocationPickerRoute.kt`, `presentation/housing/detail/HousingDetailRoute.kt` — thay khối `Configuration.getInstance()` bằng `UthOsmConfig.ensure(context)`.
- Modify: `core/designsystem/theme/Dimens.kt`, `Color.kt`, `docs/Design-system.md` — token `RideShare.PinSize`, `RideShare.RouteStroke`, `rideDriverPin`, `ridePassengerPin`, `rideRoute`, `ridePrivacyCircle`.
- Create: `res/drawable/ic_ride_pin_driver.xml`, `ic_ride_pin_passenger.xml`, `ic_ride_pin_campus.xml`

**Interfaces — Produces:**

```kotlin
object UthOsmConfig { fun ensure(context: Context) }
@Immutable data class MapPin(val id: String, val point: GeoPoint, val kind: MapPinKind, val selected: Boolean)
enum class MapPinKind { DRIVER, PASSENGER, CAMPUS, ME }
@Composable fun UthOsmMapCanvas(
    pins: ImmutableList<MapPin>, route: ImmutableList<GeoPoint>, privacyCircles: ImmutableList<GeoPoint>,
    center: GeoPoint, onPinClick: (String) -> Unit, modifier: Modifier = Modifier, zoom: Double = 14.0,
)
```

`UthOsmMapCanvas` cập nhật overlay trong `update = {}` theo diff `pins` (không tạo lại `MapView`), vòng tròn bán kính 250 m (`Polygon.pointsAsCircle`), `Polyline` cho route, `onPause/onResume` qua `LifecycleEventObserver`, bỏ qua `MapView` khi `LocalInspectionMode`.

- [ ] **Step 1:** Robolectric test `UthOsmConfigTest`: gọi `ensure` hai lần → `Configuration.getInstance().osmdroidTileCache` trỏ vào `cacheDir/osmdroid/tiles`, user agent = package name, chỉ khởi tạo một lần.
- [ ] **Step 2–3:** FAIL → cài đặt → PASS; chạy lại `--tests "*HousingLocationPickerViewModelTest" --tests "*HousingDetailViewModelTest"`.
- [ ] **Step 4: Commit** `refactor(map): gom cấu hình OSMDroid và thêm map canvas dùng chung`.

### Task 10: Màn bản đồ Ghép xe + sheet chi tiết

**Files:**
- Create: `presentation/rideshare/RideShareNavigation.kt`, `presentation/rideshare/map/{RideShareMapRoute,RideShareMapScreen,RideShareMapViewModel,RideShareMapUiState,RideShareMapAction,RidePostDetailSheet,RideShareMapPreviews}.kt`
- Test: `app/src/test/java/com/giathinh/uthconnect/presentation/rideshare/map/RideShareMapViewModelTest.kt`

**Interfaces — Produces:**

```kotlin
@Serializable data object RideShareDestination
@Serializable data class CreateRidePostDestination(val role: String? = null)
@Serializable data class RideMatchDestination(val matchId: String)
@Serializable data object MyRideActivityDestination
fun NavGraphBuilder.rideShareGraph(navController: NavHostController)
```

UiState: `filters (direction, campus, role)`, `myOpenPost: RidePost?`, `candidates: ImmutableList<RideCandidate>`, `selectedId`, `selectedRoute`, `loading`, `isVerified`, `failure`. Nếu có `myOpenPost` → `FindRideCandidatesUseCase`; nếu không → `BrowseRidePostsUseCase`. Chạm pin → sheet: tên + badge MSSV, khu vực mờ, giờ đi, ghế còn, chi phí, loại xe/mũ, ghi chú, `+x km · +y phút (ước tính)`, nút **Gửi lời mời ghép**. Người chưa xác thực bấm **Đăng chuyến**/**Gửi lời mời** → dialog dẫn tới màn xác thực MSSV có sẵn.

- [ ] **Step 1: Test thất bại:** chưa có chuyến → gọi browse, không gọi candidates; có chuyến `OPEN` → gọi candidates và danh sách đã xếp hạng; `loading` khác `empty`; lỗi mạng → `failure = Network`, `Retry` gọi lại; `isVerified=false` + `RequestMatch` → phát event `NavigateToVerification`, không gọi repository; Realtime báo chuyến của mình `MATCHED` → ẩn ứng viên và hiển thị trạng thái đã ghép.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS. `@Preview` cho loading/empty/có ứng viên × light/dark/chữ lớn.
- [ ] **Step 5: Commit** `feat(rideshare): bản đồ ghép xe và sheet chi tiết`.

### Task 11: Màn đăng chuyến

**Files:**
- Create: `presentation/rideshare/create/{CreateRidePostRoute,CreateRidePostScreen,CreateRidePostViewModel,CreateRidePostUiState,CreateRidePostAction}.kt`
- Test: `…/presentation/rideshare/create/CreateRidePostViewModelTest.kt`

Bố cục từng bước trên một màn cuộn: Vai trò → Chiều đi & Cơ sở → **Ghim vị trí** (điều hướng tới `HousingLocationPickerDestination`, nhận lại `PICKED_LATITUDE_KEY/PICKED_LONGITUDE_KEY/PICKED_ADDRESS_KEY` giống `CreateHousingPostRoute`) → Đi ngay / Hẹn giờ (hôm nay/ngày mai) → Ghế 1–4 → Chi phí → Giới tính của tôi + Ưu tiên ghép → (Tài xế) Loại xe, mũ dư, biển số (ghi chú "chỉ hiện sau khi Connect") → SĐT (điền sẵn `profiles.phone_number`) + bật/tắt Zalo → Ghi chú. Với `CAMPUS_TO_CAMPUS` bỏ bước ghim, dùng tọa độ cơ sở xuất phát.

- [ ] **Step 1: Test thất bại:** chưa ghim vị trí (trừ CAMPUS_TO_CAMPUS) → nút Đăng disabled; `DRIVER` thiếu xe → lỗi field `VEHICLE`; submit thành công → event `Posted(postId)`; server trả `RIDE_POST_TIME_CONFLICT` → `failure = TimeConflict`, giữ nguyên dữ liệu đã nhập.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS. **Commit** `feat(rideshare): màn đăng chuyến`.

### Task 12: Màn ghép (chat + Connect) và Chuyến của tôi, nối điều hướng

**Files:**
- Create: `presentation/rideshare/match/{RideMatchRoute,RideMatchScreen,RideMatchViewModel,RideMatchUiState,RideMatchAction,RideQuickReplies,RideTripShare}.kt`, `presentation/rideshare/mine/{MyRideActivityRoute,MyRideActivityScreen,MyRideActivityViewModel,MyRideActivityUiState}.kt`
- Modify: [`StaticUtilityModuleRepository.kt:30`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/data/repository/StaticUtilityModuleRepository.kt#L30) → `DeliveryPhase.PHASE_2, enabled = true`; [`UthApp.kt:518-522`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/presentation/navigation/UthApp.kt#L518-L522) thêm `UtilityModuleId.RIDE_SHARE -> navController.navigate(RideShareDestination)`; [`UthApp.kt:556`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/presentation/navigation/UthApp.kt#L556) thêm `rideShareGraph(navController)`; `drawsEdgeToEdgeHeader` thêm 4 destination mới; `AnalyticsScreenMapping.kt` thêm tên màn.
- Modify: `res/values/strings.xml`, `res/values-en/strings.xml` (toàn bộ chuỗi `rideshare_*`).
- Test: `…/presentation/rideshare/match/RideMatchViewModelTest.kt`, `RideTripShareTest.kt`

Hành vi màn ghép:
- `PENDING`: danh sách tin (Realtime) + ô nhập + chip trả lời nhanh mã `ON_MY_WAY`, `MEET_AT_GATE`, `I_PASS_HERE`, `HAVE_HELMET` (chuỗi hiển thị lấy từ resource theo mã, gửi kèm `quick_reply_code`); chủ chuyến thấy **Chốt ghép xe** / **Từ chối**, bên gửi thấy **Hủy lời mời**.
- `CONFIRMED`: gọi `reveal` → bản đồ nhỏ điểm đón chính xác + route OSRM, nút **Chỉ đường** (Google Maps intent như Housing), **Gọi**, **Zalo** (dùng [`ZaloLink`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/domain/model/ZaloLink.kt)), biển số, **Chia sẻ chuyến đi**, **Hoàn thành**, **Hủy ghép** (bắt nhập lý do), **Báo cáo** / **Chặn** (menu).
- `RideTripShare.buildText(...)`: văn bản thuần cho `Intent.ACTION_SEND`: tên bạn ghép, vai trò, loại xe + biển số, tuyến (Cơ sở), giờ đi, "Gửi từ UTH Connect".
- Chat bị đóng → ẩn ô nhập, hiện "Cuộc trò chuyện đã đóng".

- [ ] **Step 1: Test thất bại:** Realtime phát `MessageInserted` → tin xuất hiện đúng thứ tự, không trùng khi reload; `StatusChanged(CONFIRMED)` → gọi `reveal` đúng một lần; `respond(accept)` trả `PostFull` → hiện lỗi "Chuyến đã đủ chỗ" và trạng thái về `REJECTED` sau refresh; `RideTripShare.buildText` chứa biển số và giờ `HH:mm` theo `Asia/Ho_Chi_Minh`, không chứa SĐT.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5: Chạy** `node scripts/architecture-check.mjs` → không vi phạm (string parity, token, boundary).
- [ ] **Step 6: Commit** `feat(rideshare): chat, Connect, chuyến của tôi và mở module`.

---

## Giai đoạn 4 — Thông báo đẩy & Admin Web

### Task 13: FCM push và deep-link

**Files:**
- Create: `supabase/migrations/20261231100300_ride_share_notifications.sql`
- Modify: [`dispatch-notification/index.ts`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/supabase/functions/dispatch-notification/index.ts) (`toSourceNotification`: `type = 'RIDE_SHARE'` → `target_type 'RIDE_SHARE'`, `target_id = match_id`)
- Modify: [`NotificationNavigation.kt:39-46`](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/presentation/notification/NotificationNavigation.kt#L39-L46) thêm `"RIDE_SHARE" -> navigate(RideMatchDestination(id))`
- Test: `supabase/tests/ride_share_safety.test.mjs` (thêm case), `app/src/test/.../notification/NotificationNavigationTest.kt` (nếu chưa có thì tạo)

Migration:
- Mở rộng `notification_inbox_target_type_check` và `notifications_personal_type_check` thêm `'RIDE_SHARE'` (drop/add như [20261208080451](file:///home/antigravity/ThinhNguyen2005/UTH-Connect/supabase/migrations/20261208080451_notification_inbox_incident_target.sql)).
- Hàm `private.notify_ride_event(p_user uuid, p_match uuid, p_title text, p_body text)` chèn `public.notifications` (`recipient_id = user_id = p_user`, `type 'RIDE_SHARE'`, `target_id = p_match`).
- Gọi từ RPC/trigger: lời mời mới (→ chủ chuyến), chốt Connect (→ người gửi), từ chối, hủy match/hủy chuyến (→ bên kia), tin nhắn mới (→ bên kia, áp dụng gộp 30 s).

- [ ] **Step 1: Test thất bại:** `request_ride_match` tạo 1 dòng `notifications` cho chủ chuyến; 3 tin nhắn trong 10 s chỉ tạo 1 notification; sau 31 s tạo thêm 1.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS; chạy `deno check supabase/functions/dispatch-notification/index.ts`.
- [ ] **Step 5: Commit** `feat(rideshare): thông báo đẩy và deep-link`.

### Task 14: Màn Admin Web xử lý báo cáo

**Files:**
- Create: `web/src/app/admin/rideshare/page.tsx`, `web/src/utils/rideShareAdmin.ts`, `web/rideShareAdmin.test.cjs`
- Modify: `web/src/components/layout/AdminLayout.tsx` (mục menu "Ghép xe"), `web/src/types/rideShare.ts` (kiểu `RideReport`)

Nội dung: tab `OPEN / REVIEWED / DISMISSED / Tất cả`; bảng (thời gian, người báo cáo, người bị báo cáo, lý do, chuyến); drawer chi tiết gồm thông tin chuyến + 20 tin nhắn cuối của match (đọc bằng RPC admin `admin_ride_report_context(p_report_id uuid)` thuộc Task 4 — `20261231100200_ride_share_safety_cron.sql`); thao tác **Đánh dấu đã xử lý / Bỏ qua / Đóng chuyến** gọi `admin_resolve_ride_report`. Thẻ thống kê: số chuyến `OPEN` theo cơ sở, tỷ lệ `CONFIRMED/tổng match` 7 ngày (đọc qua `admin_ride_share_stats()` thuộc Task 4).

- [ ] **Step 1: Test thất bại** `rideShareAdmin.test.cjs`: `normalizeReportFilter('foo') === 'OPEN'`; `buildResolvePayload({status:'REVIEWED', closePost:true, note:' x '})` → `{p_status:'REVIEWED', p_close_post:true, p_note:'x'}`; `reasonLabel('NO_SHOW') === 'Không đến điểm hẹn'`.
- [ ] **Step 2: Chạy** `cd web && node --test rideShareAdmin.test.cjs` → FAIL. **Step 3:** cài đặt. **Step 4:** PASS.
- [ ] **Step 5: Commit** `feat(admin): màn xử lý báo cáo ghép xe`.

---

## Verification Plan

### Automated Tests
```bash
# DB (PGlite) — PGLITE_ROOT trỏ tới gói @electric-sql/pglite đã giải nén (npm pack @electric-sql/pglite && tar xzf …)
PGLITE_ROOT=$PGLITE_ROOT node --test supabase/tests/ride_share_core.test.mjs \
  supabase/tests/ride_share_matching.test.mjs supabase/tests/ride_share_safety.test.mjs

# Android: detekt, spotless, unit test, assemble
node scripts/agent-quality.mjs verify android
./gradlew :app:testDebugUnitTest --tests "*RideShare*" --tests "*Ride*" --tests "*Housing*"

# Web: tsc, lint, toàn bộ test
node scripts/agent-quality.mjs verify web

# Kiến trúc + tự review diff
node scripts/architecture-check.mjs
node scripts/agent-quality.mjs dslop
```

### Kiểm tra trên Supabase Preview branch
- Áp migration lên branch preview; dùng 2 phiên `psql` đồng thời gọi `respond_ride_match` cho 2 match vào cùng ghế cuối → đúng 1 thành công (xác nhận `FOR UPDATE`).
- Kiểm `cron.job` có `ride-share-expire`; tạo chuyến `NOW` lùi giờ → sau ≤ 5 phút thành `EXPIRED`.
- `curl` PostgREST với JWT sinh viên: `GET /rest/v1/ride_post_private_details` → `[]`.

### Manual Verification (2 máy/emulator, 2 tài khoản đã xác thực MSSV)
1. Tiện ích → **Ghép xe** hiện ra; tài khoản chưa xác thực vẫn xem bản đồ nhưng bấm Đăng chuyến thì được dẫn sang xác thực MSSV.
2. B (Hành khách) đăng "Đi ngay → CS3", ghim điểm gần nhà; A (Tài xế) đăng "Đi ngay → CS3" từ điểm xa hơn cùng hướng → A thấy pin B với `+x km · +y phút`, pin nằm trong vòng tròn mờ, không thấy SĐT.
3. A gửi lời mời → B nhận push, chạm push mở đúng màn ghép; chat 2 chiều realtime, chip trả lời nhanh hoạt động.
4. B bấm **Chốt** → cả hai biến mất khỏi bản đồ của người dùng thứ ba; hai bên thấy điểm đón chính xác, SĐT/Zalo, biển số; **Chia sẻ chuyến đi** mở share sheet với nội dung đúng.
5. A **Hủy ghép** → B nhận push, chuyến B xuất hiện lại trên bản đồ (khi còn hạn).
6. B **Chặn** A → hai bên không thấy nhau nữa; **Báo cáo** hiện trên `/admin/rideshare`, admin xử lý được.
7. Tắt mạng/đổi DNS chặn OSRM → bản đồ vẫn liệt kê ứng viên với nhãn "ước tính".
8. Ghép trọ: đăng tin, chọn vị trí, xem bản đồ mini vẫn hoạt động như cũ.
