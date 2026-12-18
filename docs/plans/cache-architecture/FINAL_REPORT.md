# Báo Cáo Nghiệm Thu Cuối Cùng — Kiến Trúc Cache Chuẩn Production (UTH Connect)

- **Ngày lập:** 2026-12-18 (UTC+7)
- **Mốc nền (`Baseline`):** `origin/main` @ `c456af7e` (sau PR `#223`)
- **Phạm vi:** Cách ly cache theo phiên & quyền (`P01` + `P01-R2` / PR `#224` @ `76f80d1d`) và Thí điểm Chợ sách giáo trình (`public.book_listings`) trên Android & Web (`P02`–`P06` + `P02-R2`..`P04-R2` / PR `#225`, nhánh `feat/book-marketplace-cache-pilot`)
- **Trạng thái cơ sở dữ liệu Production (`bvxilfcctwmgmrwrncvd`):** Chỉ đọc (read-only); **0 thay đổi dữ liệu hoặc migration được áp dụng lên production**.

---

## 1. Tóm tắt điều hành

Hệ thống cache của UTH Connect đã được chuẩn hóa theo nguyên tắc **lấy Backend làm nguồn chân lý duy nhất**, tách biệt rạch ròi theo **danh tính người dùng (`userId`), phạm vi quyền (`authScope`) và thế hệ phiên (`sessionGeneration`)**:

- **Khắc phục triệt để lỗ hổng rò rỉ chéo tài khoản/quyền từ PR `#223` (`P01` — PR `#224`):** Loại bỏ việc lưu tóm tắt điều hành Admin trong `localStorage`, cô lập toàn bộ cache trong RAM theo `SessionEpoch`, dọn sạch hàng đợi duyệt tin (`ModerationTriagePanel`, `/admin/moderation`) và toàn bộ `QueryClient` của TanStack Query v4 khi đăng xuất, đổi tài khoản, hết phiên (`401`), bị thu hồi quyền (`403` / hạ vai trò) hoặc thay đổi phiên ở tab khác qua `BroadcastChannel` / `storage`. Không phụ thuộc vào việc hủy request (`AbortController`) để chặn ghi đè dữ liệu cũ.
- **Thí điểm Chợ sách giáo trình trên Android & Web (`P02`–`P04`):** Loại bỏ hoàn toàn cơ chế tải lại toàn bảng sau mỗi thao tác sửa tiêu đề/trạng thái/xóa bằng cơ chế đối soát theo `id` từ bản ghi server trả về (`Prefer: return=representation` / `.select(...)`), kết hợp phân trang xác định 25 tin/trang (Keyset trên Android, Server `range` trên Web) và tự động làm mới đúng lát cắt bị ảnh hưởng khi mutation đổi thứ tự, giá hoặc bộ lọc.
- **Kiểm chứng hiệu năng 500 tin (`P05`) & Khảo sát đồng bộ delta (`P06`):** Giảm **`97.9%`** số dòng và dung lượng JSON truyền tải trên Web (`2,502 -> 52` dòng; `1.11 MB -> 23.1 KB`) và **`98.6%`** số dòng trên Android (`2,002 -> 28` dòng); lựa chọn **Phương án A** (cập nhật theo `id` + phân trang + làm mới chủ động) cho release pilot và chứng minh bằng thực nghiệm PGlite lý do không dùng `nextval` hoặc `updated_at` client cho delta sync tương lai.

---

## 2. Kiến trúc gốc & Baseline (`origin/main` @ `c456af7e`)

Trước khi tái cấu trúc, cả lớp bảo mật phiên lẫn Chợ sách đều tồn tại các nút thắt nghiêm trọng:

1. **Rò rỉ cache quản trị (`PR #223`):**
   - `clientBriefingCache` ghi dữ liệu mật của Admin vào `localStorage` (`uth_admin_briefing_cache_v1`) và `memoryStore` với key không gắn `userId` hay `authScope`.
   - `clientTriageCache` không có cơ chế dọn khi đăng xuất/chuyển tab/thu hồi quyền; chỉ dựa vào `signal.aborted`.
   - Chưa có `BroadcastChannel` hay đối soát cross-tab nhất quán giữa Refine Auth Provider, Browser Auth Cookie và TanStack `QueryClient`.
2. **Android Chợ sách (`SupabaseBookListingRepository`):**
   - Luôn gọi `book_listings?select=*&order=created_at.desc` tải toàn bảng sau **mọi** thao tác `saveListing`, `updateStatus`, `deleteListing`, `refresh()`, đồng thời bỏ qua JSON mà `Prefer: return=representation` đã trả về.
   - Không có `Single-Flight` chống tải trùng lặp, không có `Keyset Pagination`, không bảo vệ thứ tự mutation hoàn tất lệch pha.
3. **Web Chợ sách (`BookMarket.tsx`, `/books`, `/books/[id]`, `/admin/books`):**
   - SSR tải toàn bộ danh sách và lọc/sắp xếp hoàn toàn ở client; mọi thay đổi trạng thái/xóa đều gọi `router.refresh()` gây tải lại toàn bộ RSC payload và toàn bảng.
   - Chưa dùng `QueryClient` chia sẻ trong `RefineWrapper.tsx` cho Chợ sách.

*(Chi tiết đối chiếu đầy đủ tại [BASELINE.md](./BASELINE.md)).*

---

## 3. Kiến trúc đã triển khai (`Final Architecture`)

```text
[Tài khoản & Quyền: SessionCacheCoordinator + auth-provider fence]
   ├── sessionGeneration + userId + authScope (guest | user | admin | technical-admin)
   ├── authRevocationFence chặn check()/getPermissions()/getIdentity() cũ ghi đè sau đổi tài khoản/hạ quyền
   ├── BroadcastChannel("uth_connect_session_sync_v1") + eventId dedupe (không vòng lặp 2 tab Admin)
   └── Xóa QueryClient + memoryStore + triage + briefing đồng thời khi logout / 401 / 403 / hạ quyền
         │
         ├──► Web Book Pilot (Next.js 14 force-dynamic + @tanstack/react-query v4.36.1)
         │      ├── SSR trang đầu: 25 tin/trang, count: exact, order(created_at DESC, id ASC)
         │      ├── bookKeys scoped theo userId + filters (searchQuery debounce 300ms) + page
         │      ├── Mutation return=representation -> reconcileBookMutation + hủy bookKeys.lists khi sửa
         │      ├── bookMutationRevision (reconciledListings) chặn GET cũ đè sửa/xóa hoặc tái hiện tin lệch lọc
         │      └── PGRST103 / 416 -> tự lùi trang liền kề (getAdjustedBookPage ?? page - 1)
         │
         └──► Android Book Pilot (Kotlin Coroutines + StateFlow + Compose)
                ├── BookListingCacheStore: entitiesById + tối đa 8 LRU querySlices + singleFlightPage (try/finally + NonCancellable)
                ├── BookListingQueryBuilder: đẩy search, deal, condition, min/max price, onlyMine, price_asc/desc lên PostgreSQL
                ├── Staleness Policy 30s (chỉ nhận lastSyncedAtMillis từ server sync): ON_RESUME (gồm remount ấm) + NetworkMonitor
                ├── Deep link độc lập trang đầu: BooksRoute OpenDeepLink -> getListingById(id) khi tin nằm ở trang 2+
                ├── BookFetchFence + lastServerCursor bảo vệ đồng thời mutation/refresh/pagination
                └── Compose: items(key = { it.id }), rememberLazyGridState(), footer >= 48dp, banner lỗi không xóa list

*(Chi tiết kiến trúc & 8 quyết định kỹ thuật tại [ARCHITECTURE.md](./ARCHITECTURE.md) và [DECISIONS.md](./DECISIONS.md)).*

---

## 4. So sánh hiệu năng trước / sau (Tập dữ liệu 500 tin)

> **Lưu ý minh bạch số liệu:** Toàn bộ số liệu dưới đây tách bạch giữa **Số đo trực tiếp trên môi trường kiểm thử cục bộ (0 ms RTT)** và **Ước tính RTT cloud (`eu-central-1`)**. Các chỉ số phần cứng runtime như JS/Android Heap thực tế và Compose frame GPU profiler chưa chạy trên máy thật nên **không suy diễn**.

### 4.1. Web (`node scripts/benchmark_book_cache_500.mjs`)
*Kịch bản đo lặp lại: Tải trang đầu + 1 observer mở đồng thời + 2 lần sửa tiêu đề sách không đổi bộ lọc + mount lại trong vùng `staleTime` (`30s`) + 1 lần bấm làm mới.*

| Chỉ số (Mục 8) | Trước (`origin/main`) | Sau (`P03` + `P04`) | Thay đổi | Phân loại |
| :--- | :---: | :---: | :---: | :--- |
| **Số HTTP request / luồng** | `7` | `4` | **`-42.9%`** | Đo trực tiếp (Local) |
| **Số dòng DB truyền qua mạng** | `2,502` | `52` | **`-97.9%`** | Đo trực tiếp (Local) |
| **Dung lượng JSON payload** | `1,112,045 B` (`~1.06 MiB`) | `23,108 B` (`~22.6 KiB`) | **`-97.9%`** | Đo trực tiếp (Local) |
| **Tỷ lệ trúng cache (`Cache Hit`)** | `0%` (`0.00`) | `67%` (`0.67`) | **`+67 đ%`** | Đo trực tiếp (Local) |
| **Thời gian tới nội dung hiển thị (CPU cục bộ)** | `1.117 ms` | `3.290 ms` | Chi phí khởi tạo `QueryObserver` & key slice | Đo trực tiếp (Local, `0 ms` RTT) |
| **Độ trễ Mutation -> UI (trung bình/lần sửa)** | `0.550 ms` | `0.565 ms` | `+0.015 ms` quét nhóm bộ lọc + ghi revision fence | Đo trực tiếp (Local) |
| **Độ trễ làm mới (`Refresh`)** | `0.387 ms` | `0.537 ms` | `0.537 ms` (`25` dòng trong QueryCache) | Đo trực tiếp (Local) |
| **Dữ liệu cache giữ trong RAM** | `222,397 B` (`~217 KiB`) | `11,089 B` (`~10.8 KiB`) | **`-95.0%`** | Đo trực tiếp (JSON bytes) |
| **Request trùng lặp (mount đồng thời)** | `1` | `0` | **`-100%`** | Đo trực tiếp (Local) |
| **Số lần phát state UI / Realtime** | `5` / `0` | `5` / `0` | Render có khóa `item.id`, DOM giới hạn `25` thẻ; `0` kênh Realtime | Đo trực tiếp; DOM repaint *Chưa đo* |

- **Ước tính trên mạng thật (`Supabase eu-central-1` ~80–160 ms RTT):** Việc loại bỏ `3` round-trip dư thừa và `1.09 MiB` payload ước tính tiết kiệm **`~240–480 ms`** thời gian chờ mạng cho mỗi chu kỳ 2 lần sửa + mở lại trang *(ước tính toán học từ RTT tham chiếu, cần đo lại ở Staging)*.

### 4.2. Android (`BookListingCacheBenchmarkTest.kt` trên JVM)
*Kịch bản đo lặp lại: Tải lần đầu + 1 coroutine gọi đồng thời (`singleFlightPage`) + 1 lần `saveListing` sửa tiêu đề + 1 lần `updateStatus(SOLD)`.*

| Chỉ số | Trước (Mô hình tải lại toàn bảng) | Sau (`P02` + `P04`) | Thay đổi | Phân loại |
| :--- | :---: | :---: | :---: | :--- |
| **Số HTTP request / luồng** | `6` | `3` | **`-50.0%`** | Đo trực tiếp (JVM) vs Baseline |
| **Số dòng DB truyền qua mạng** | `2,002` | `28` (`26` probe + `2` PATCH) | **`-98.6%`** | Đo trực tiếp (JVM) vs Baseline |
| **Dung lượng payload (Sau)** | `~800+ KiB` *(Ước tính từ 2,000 dòng)* | `20,116 B` (`~19.6 KiB`) | **`~97.5%` thấp hơn** | Sau **Đo trực tiếp**; Trước **Ước tính** |
| **Thời gian tới nội dung (JVM cục bộ)** | Chưa tách đo ở baseline | `5.9498 ms` | Đã gồm parse JSON & Coroutine | Đo trực tiếp (JVM, `0 ms` RTT) |
| **Độ trễ Mutation -> UI (TB)** | Chưa tách đo ở baseline | `0.78405 ms` | Cập nhật thẳng `Mutex + StateFlow` | Đo trực tiếp (JVM, `0 ms` RTT) |
| **Số thực thể giữ trong cache ban đầu** | `500` | `25` | **`-95.0%`** số item trong RAM | Đo trực tiếp (JVM) |
| **Request trùng lặp khi tải đồng thời** | `1` | `0` | **`-100%`** | Đo trực tiếp (JVM) |

---

## 5. Kết quả kiểm định bảo mật

- **Cách ly tuyệt đối theo tài khoản & vai trò:**
  - `sessionCacheIsolation.test.cjs` xác minh: Account B **không thể đọc** briefing hay cache từ Account A; hạ quyền Admin xuống Student hoặc dính `401`/`403` lập tức vô hiệu hóa cache; `SessionEpoch` từ chối mọi response hoàn thành trễ sau khi phiên chuyển đổi; dọn khóa legacy khỏi `localStorage`.
  - Vá bổ sung trên PR `#224` (`7a69d72e` -> `76f80d1d`): bảo vệ `ModerationTriagePanel` bằng `SessionEpoch`, xóa state `/admin/moderation` khi mất phiên, bắt buộc `isSessionEpochCurrent()` kiểm tra cả `authScope`, bổ sung `authRevocationFence` chặn `check()`/`getPermissions()`/`getIdentity()` của phiên cũ ghi đè sau đổi tài khoản/hạ quyền trong `auth-provider.ts`, và thêm `broadcastSeq`/`eventId` deduplication + `broadcast: false` trên xác minh cục bộ để triệt tiêu vòng lặp đồng bộ giữa hai tab Admin đồng thời (`auth-provider.test.mjs`, `sessionCacheIsolation.test.cjs`).
- **Bảo mật dữ liệu Chợ sách trên Web & Android:**
  - `booksQueryCache.test.cjs`: xác nhận response của Account A về trễ sau khi Account B đăng nhập bị vứt bỏ; lỗi `401`/`403` ở `fetchBookMarketPage`, `myCountQuery`, `/books/[id]` và `/admin/books` (`loadData` & `loadStats`) đều gọi `invalidateSessionCaches`; `bookMutationRevision` (`reconciledListings`) chặn `GET` đang chạy ghi đè edit/delete mới hơn.
  - `SupabaseBookListingCacheTest.kt`: xác nhận chuyển session từ User A sang User B nâng `sessionGeneration`, hủy tác động của response cũ từ A và xóa trắng cache ngay khi gặp `403` (kể cả qua `getListingById`).
  - Vệ sinh tìm kiếm (`sanitizeBookSearchTerm`): tách dấu phẩy/ngoặc khỏi chuỗi lọc PostgREST `.or(...)` đồng bộ cả phía server query lẫn phía client matching `listMatchesSearch`.

---

## 6. Đánh giá độ tương đồng Android & Web

| Khía cạnh | Android (`P02`) | Web (`P03`) | Mức độ tương đồng |
| :--- | :--- | :--- | :--- |
| **Cô lập theo phiên** | `sessionGeneration` + `ownerUserId` trong `BookListingCacheStore` | `SessionEpoch` (`generation`, `userId`, `authScope`) + `bookKeys` theo `userId` | **Tương đồng cao** |
| **Cập nhật theo `id` sau Mutation** | `Prefer: return=representation` -> `reconcileMutation` (`0` GET tải lại) | `.select(BOOK_MUTATION_RETURN_COLUMNS)` -> `reconcileBookMutation` (`0` GET khi không đổi cấu trúc) | **Tương đồng cao** |
| **Chống response lệch pha** | `mutationSeq` đơn điệu + `BookFetchFence` (`baselineCommitSeq`, `snapshotEpoch`) | `allocateBookMutationToken(id)` + hủy `bookKeys.lists` + `bookMutationRevision` chặn stale `GET` | **Tương đồng cao** |
| **Kích thước trang & khóa sắp xếp mặc định** | Keyset `25` tin (`limit=26`), `(created_at DESC, id ASC)` | Offset/Range `25` tin, `(created_at DESC, id ASC)` | **Tương đồng 100%** |
| **Tìm kiếm, lọc & sắp xếp giá toàn cục (`Scenario #5`, `#6`)** | `BookListingQueryBuilder` đẩy `search`, `deal`, `condition`, `min/max price`, `onlyMine`, `includeSold`, `price_asc`/`price_desc` (offset `id ASC`) trực tiếp lên PostgreSQL (`debounce 300ms`) + LRU-8 slices | Lọc, tìm kiếm (`searchQuery` debounce `300ms`) và sắp xếp giá chạy hoàn toàn trên PostgreSQL + `refetchType: "active"` | **Tương đồng 100% (`Scenario #5` & `#6`: `PASS` cả hai nền tảng)** |
| **Deep link ngoài trang đầu (`initialListingId`)** | `BooksRoute` + `BooksViewModel.OpenDeepLink` gọi `getListingById(id)` độc lập trang 1 | Trang `/books/[id]` truy vấn trực tiếp theo `id` (warm cache hit nếu đã nạp) | **Tương đồng 100%** |
| **Chống dữ liệu cũ từ thiết bị khác** | TTL `30s` (cập nhật `lastSyncedAtMillis` **chỉ** từ server sync, đánh giá ngay cả lần `ON_RESUME` đầu khi ViewModel mới gắn warm cache quá TTL) + `NetworkMonitor` | `staleTime: 30_000 ms`: tự refetch khi mount lại quá `30s`, nút Làm mới bỏ qua `staleTime`, đồng bộ cross-tab khi đổi phiên | **Tương đồng chính sách `30s` (`ADR-008`)** |
| **Phân trang lùi trang khi co đuôi** | `lastServerCursor` giữ nguyên cursor dù toàn bộ trang 1 bị xóa cục bộ | `PGRST103` / `416` lùi về trang kề trước (`getAdjustedBookPage ?? Math.max(0, page - 1)`) | **Tương đồng hành vi an toàn** |

---

## 7. Ma trận truy vết tiêu chí nghiệm thu & 18 kịch bản bắt buộc

Tóm tắt từ [VERIFICATION_MATRIX.md](./VERIFICATION_MATRIX.md) (trạng thái phản ánh đúng bằng chứng chạy máy, không tô hồng):

- **`PASS` (13 kịch bản):**
  - `#1` Đăng xuất A / đăng nhập B (`sessionCacheIsolation`, `SupabaseBookListingCacheTest`, `BooksViewModelTest`, `booksQueryCache`)
  - `#2` Request cũ của A về sau khi B đăng nhập (`SessionEpoch`, `authRevocationFence`, `sessionGeneration`)
  - `#3` Thu hồi / thay đổi quyền quản trị trong phiên (`authScope` check, `authRevocationFence`, chống vòng lặp 2 tab Admin + `eventId` dedupe, `"permission-changed"` & `"permission-revoked"`, `adminBriefing`, `moderationTriage`, `auth-provider`)
  - `#4` Sửa tin không đổi bộ lọc/thứ tự -> `0` lần tải lại toàn bảng (`SupabaseBookListingCacheTest`, `booksQueryCache` + `bookMutationRevision` stale-GET fence)
  - `#5` Đổi giá làm tin dịch chuyển trang (**Cả Web và Android `PASS`:** truy vấn sắp xếp giá toàn cục trực tiếp trên PostgreSQL + vô hiệu hóa lát cắt phân trang tự làm mới ngầm)
  - `#6` Sửa tiêu đề/mô tả/tên người bán hoặc bộ lọc khiến tin bắt đầu/ngừng khớp (**Cả Web và Android `PASS`:** Web `reconcileSearchFiltersAfterEdit` + stale-GET search eviction; Android `BookListingQueryBuilder` + slice isolation)
  - `#7` Xóa hoặc ẩn tin (`SupabaseBookListingCacheTest`, `booksQueryCache`, PGlite `book_delta_sync_feasibility`)
  - `#8` Nhiều mutation hoàn tất lệch thứ tự (`mutationSeq`, `allocateBookMutationToken`)
  - `#9` Làm mới lỗi khi đã có cache hợp lệ -> giữ dữ liệu cũ + báo lỗi không phá hủy (`BooksViewModelTest`, `booksQueryCache`)
  - `#10` Bấm Lưu / Làm mới liên tiếp, hủy coroutine, warm-cache `ON_RESUME` đầu tiên & server-only `lastSyncedAtMillis` (`BooksViewModelTest`, `SupabaseBookListingCacheTest`, `booksQueryCache`)
  - `#11` Phân trang chạy song song với mutation & deep link trang 2+ (`BookFetchFence`, `lastServerCursor`, `getListingById`, `bookMutationRevision`, `booksPaginationConsistency` 500 tin)
  - `#15` Giao dịch DB commit lệch thứ tự cấp sequence (`PGlite`: chứng minh `nextval` sót dòng, `xid8` / `snapshot_xmin` bảo toàn)
  - `#16` Áp dụng response đồng bộ bị gián đoạn giữa chừng (`PGlite`: cursor chỉ tiến sau commit nguyên tử -> replay an toàn)
- **`PARTIAL` (5 kịch bản — kiểm thử thiết bị thật / Staging & `ADR-006`):**
  - `#12` Mất mạng & có lại (đã kiểm thử giả lập `IOException`/`503`, `NetworkMonitor` `false -> true` auto-refresh và `ON_RESUME` 30s TTL; chưa test bật/tắt Airplane Mode vật lý)
  - `#13` Nhiều thiết bị cùng sửa 1 bản ghi (đã kiểm chứng SQL ở PGlite; chưa bật optimistic `version` `409` trên prod vì theo `ADR-006`)
  - `#14` Bản ghi mất quyền đọc do RLS thay đổi (client `401`/`403` và PGlite `is_hidden` đã pass; đẩy realtime cho tab đang mở thuộc Option B)
  - `#17` Đổi vòng đời app / xoay màn hình / kill process khi đang có request (đã unit-test remount & `Job`/`NonCancellable`; chưa E2E trên thiết bị thật)
  - `#18` Khả năng truy cập TalkBack & bàn phím (đã có `LiveRegionMode.Polite`, `48dp`/`44px`, `aria-live`, W3C APG focus trap test; chưa QA thủ công bằng TalkBack/NVDA).

---

## 8. Các phát hiện P0–P3 còn lại

Sau khi hoàn tất khắc phục toàn bộ các điểm Review Zero-Trust:
- **Đã đóng (`CLOSED`):**
  - **P0 (Từ baseline `#223`):** Rò rỉ `localStorage` & `clientTriageCache` chéo tài khoản -> Đã đóng hoàn toàn ở `PR #224`.
  - **P1 #1 (`ModerationTriagePanel` & `/admin/moderation`):** Chưa hủy state khi mất phiên & thiếu epoch guard -> Đã đóng ở `PR #224` (`fd0c8290`).
  - **P1 #2 (`sessionCacheCoordinator` & `RefineWrapper`):** Hạ nhầm quyền Admin khi cold-load & lock `sessionMismatch` sai ở tab phụ -> Đã đóng ở `PR #224` (`fd0c8290`).
  - **P1 #3 (`/books/[id]`):** Fetch kép mất `relatedBooks` khi `user?.id` hydrate, form sửa không đồng bộ theo cache mới nhất, thiếu listener mất phiên -> Đã đóng.
  - **P1 #4 (`BookListingCacheStore`):** `refresh()` hoàn tất muộn ghi đè edit/create mới hơn hoặc làm sống lại item vừa xóa -> Đã đóng bằng `BookFetchFence`.
  - **P2 #5 (`BookListingCacheStore` & `BooksScreen`):** Mất cursor khi xóa hết 25 tin trang đầu & nút "Xem thêm" bị ẩn -> Đã đóng bằng `lastServerCursor` và hiển thị footer phân trang khi `showPaginationFooter == true`.
  - **P2 #6 (`BookMarket` & `queries.ts`):** Thiếu debounce tìm kiếm, lệch sanitize giữa client/server và rớt còn 24 item khi loại khỏi trang > 25 tin -> Đã đóng (`300ms` debounce, `sanitizeBookSearchTerm`, invalidate backfill).
  - **P3 (`admin/books` & `fetchBookMarketPage`):** Lùi trang quá gắt về `0` khi gặp `416`, thiếu invalidation auth ở `loadStats`, đồng bộ `disabled={busyId !== null}` -> Đã đóng.
  - **P1 (`BookListingCacheStore.singleFlightPage` cancellation):** Hủy coroutine owner gây treo `CompletableDeferred` & rò `inFlight` -> Đã đóng bằng `try/finally` + `withContext(NonCancellable)` + cơ chế waiter nhận quyền chạy tiếp khi `await()` nhận `null`.
  - **P1 (`queries.ts` search-filter reconciliation):** `isNonStructuralBookEdit` không so sánh `title`/`description`/`seller_name` dẫn tới query đang active/inactive/trang 2-3 lệch khi bắt đầu hoặc ngừng khớp -> Đã đóng trong `reconcileSearchFiltersAfterEdit` + test đủ 5 tình huống.
  - **P2 (Staleness policy đa thiết bị trên Android):** Android chưa có cơ chế tự làm mới khi rời/quay lại màn hình hoặc có mạng lại -> Đã đóng (`BOOK_CACHE_STALE_TTL_MS = 30_000L`, `BooksRoute` `ON_RESUME`, `NetworkMonitor` reconnect).
  - **P2 (`sessionCacheCoordinator` & `auth-provider` — Round 1 & Round 2 `P01-R2`):** Kiểm tra `authScope`, nâng scope tăng `generation`, thêm `authRevocationFence` khóa race `check()`/`getPermissions()`/`getIdentity()`, và `broadcastSeq`/`eventId` chống vòng lặp 2 tab Admin -> Đã đóng hoàn toàn trên PR `#224` (`76f80d1d`).
  - **P1/P2 (`P02-R2` Android server-side query, deep link & `lastSyncedAtMillis`/warm resume):** Chuyển tìm kiếm/lọc/sắp xếp giá lên PostgreSQL qua `BookListingQueryBuilder` + LRU-8 slices, tải chi tiết deep link độc lập qua `getListingById`, chỉ cập nhật `lastSyncedAtMillis` khi server sync thật sự thành công, và bỏ `hasResumedOnce` để warm stale cache làm mới ngay lần resume đầu -> Đã đóng hoàn toàn.
  - **P1 (`P03-R2` Web stale `GET` đè mutation):** Hủy `bookKeys.lists` khi sửa và thêm `bookMutationRevision` (`reconciledListings`) đối soát trước khi trả kết quả `fetchBookMarketPage` -> Đã đóng hoàn toàn.
- **Tồn đọng còn lại (`OPEN` — Không chặn Dev/Staging):**
  - **P2 (Ngoài phạm vi pilot):** Các module `Housing`, `Events`, `Notifications` chưa chuyển sang mô hình ID-keyed/TanStack pilot (`DECISIONS.md` chỉ áp dụng phạm vi Book Pilot).
  - **P3 (Tồn đọng thiết bị & DB tương lai):** Schema production `public.book_listings` chưa triển khai cột `is_hidden` (được xử lý fallback an toàn ở web); kiểm thử TalkBack/GPU Profiler thực tế và 2-device concurrent conflict chưa thực hiện.

---

## 9. Nợ kỹ thuật & Đánh đổi (`shortcut:` Ledger)

| Hạng mục / Đánh đổi | Lý do & Giới hạn hiện tại | Điều kiện nâng cấp |
| :--- | :--- | :--- |
| **`// shortcut: server trigger for updated_at deferred to P06 after DB approval; never used for ordering.`** (`SupabaseBookListingRepository.kt`, `BookMarket.tsx`, `books/[id]/page.tsx`) | Giữ nguyên trường `updated_at` tương thích contract test `SupabaseBookListingRepositoryTest` và schema prod chưa có trigger DB `before update`. Tuyệt đối không dùng client timestamp để xếp hạng hay tạo cursor. | Khi phê duyệt SQL migration giai đoạn mở rộng (`P06` Option B), chuyển sang server trigger `NOW()` và khóa cột `updated_at` khỏi payload client. |
| **Android client-window sorting (`price_asc` / `price_desc`)** | **Đã giải quyết ở `P02-R2`:** chuyển sang truy vấn PostgREST theo `price_vnd.asc.nullslast,id.asc` / `price_vnd.desc.nullslast,id.asc` (offset pagination với probe `limit=26`), giữ keyset cursor cho `newest`. | Có thể cân nhắc composite keyset `(price_vnd, id)` nếu phân trang giá sâu nhiều chục trang. |
| **Không cài `androidx.room` (`ADR-004`)** | Cache giữ trong `Mutex` RAM gắn `sessionGeneration`, ưu tiên độ sạch bảo mật phiên và không giữ dữ liệu cá nhân/SĐT sinh viên trên đĩa khi chưa có yêu cầu offline-first. | Chỉ kích hoạt Room + mã hóa SQLCipher/wipe-on-logout nếu Product chốt yêu cầu đọc offline sau khi kill app. |
| **Column `is_hidden` trên prod DB** | DB `bvxilfcctwmgmrwrncvd` chưa có cột `is_hidden` (`16` cột, `0` trigger); Web student query bỏ qua `is_hidden` ở `.select(...)` còn Admin/Related fallback sang query base columns khi gặp PostgreSQL `42703`. | Deploy migration `add_is_hidden_book_listings` đồng bộ trước khi dùng tính năng Ẩn/Hiện trên prod. |

---

## 10. Mức độ sẵn sàng Rollback

- **PR `#224` (`fix/cache-session-isolation`):** `READY` — Thay đổi thuần túy ở client/API route Next.js, không có SQL migration hay thay đổi hợp đồng API công khai; rollback bằng 1 lệnh `git revert` không mất dữ liệu.
- **Pilot PR (`feat/book-marketplace-cache-pilot`):** `READY` — Tách biệt hoàn toàn trên 1 nhánh nối tiếp; Android & Web đều giao tiếp với nguyên schema `public.book_listings` hiện hữu qua PostgREST. Nếu cần tắt nhanh Web cache hoặc rollback nhánh, không có bất kỳ thay đổi trạng thái DB nào phải hạ cấp (`0` DDL, `0` Storage migration).

---

## 11. Dẫn chứng kiểm chứng (`Evidence References`)

Toàn bộ lệnh dưới đây đã chạy trực tiếp sau chỉnh sửa mã nguồn cuối cùng và đạt `exit code = 0`:

1. **GitHub PR `#224` (`fix/cache-session-isolation` @ `76f80d1d`):**
   - `gh pr checks 224` -> **ALL PASS**: `Build & Unit Test`, `Detekt & Spotless Check`, `PR validation`, `Typecheck, Lint, Test & Build`, `Unit Test Results`, `Vercel`, `Vercel Preview Comments` (`294/294` test Web cục bộ).
2. **Android (`wt-cache-book-pilot`):**
   - `.\gradlew.bat spotlessApply detekt spotlessCheck :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` -> **`BUILD SUCCESSFUL`**, **`913/913` tests passed**, `0` failures, `0` errors, `0` skipped across `111` XML suites (`SupabaseBookListingCacheTest`: `13/13 PASS`; `BooksViewModelTest`: `22/22 PASS`; `BookListingCacheBenchmarkTest`: `1/1 PASS`).
3. **Web (`wt-cache-book-pilot/web`):**
   - `npm run typecheck` -> **`0` errors**
   - `npm run lint` -> **`No ESLint warnings or errors`**
   - `npm test` -> **`305/305 PASS`** (`0` fail, `0` skipped)
   - `npm run build` -> **`36/36` routes built**, `Middleware 88.3 kB`
4. **Kiến trúc & Chất lượng Repo:**
   - `node scripts/architecture-check.mjs` -> **PASS**
   - `node --test scripts/architecture-check.test.mjs scripts/agent-quality.test.mjs` -> **`11/11 PASS`**
   - `node scripts/agent-quality.mjs dslop` -> exit `0`
5. **Benchmark & PostgreSQL Feasibility:**
   - `node scripts/benchmark_book_cache_500.mjs` -> **PASS** (`-42.9%` HTTP, `-97.9%` rows/payload, `-95.0%` retained bytes)
   - `PGLITE_ROOT=... node --test supabase/tests/book_delta_sync_feasibility.test.mjs` -> **`2/2 PASS`**

---

## 12. Khuyến nghị nhân rộng sang các tính năng khác

1. **Áp dụng trước cho `Housing` (`/housing`, `HousingViewModel`, `/admin/moderation`):** Dùng chung `SessionCacheCoordinator` và `BookListingCacheStore` pattern (`Keyset Pagination + Id-keyed Map + FetchFence`) vì bảng trọ có lọc theo cơ sở/giá và tần suất chỉnh sửa tương đồng Chợ sách.
2. **Áp dụng cho `Events` & `Notifications`:**
   - Tin thông báo (`LocalNotificationCache`) đã có bước nền cục bộ — cần chuẩn hóa gắn `SessionEpoch` / `generation` tương tự `BookListingCacheStore` để không rò thông báo cá nhân giữa 2 tài khoản dùng chung máy.
   - Bảng số liệu tổng hợp & AI Briefings tiếp tục giữ nguyên rule: **không vá từng dòng**, chỉ đánh dấu `stale` bằng hash/digest đầu vào (`P01`).
3. **Điều kiện kích hoạt `P06` Option B (Delta Sync `xid8` + Tombstone):** Chỉ cân nhắc khi lượng tin hoạt động vượt `>= 1,000` tin/danh mục hoặc telemetry cho thấy lưu lượng kéo làm mới vượt ngưỡng chi phí egress.

---

## 13. Quyết định GO / NO-GO

| Môi trường | Quyết định | Điều kiện / Ràng buộc đi kèm |
| :--- | :---: | :--- |
| **Development** | **`GO`** | Đã pass `100%` bộ kiểm thử tự động (`913/913` Android, `305/305` Web, `36/36` Next build, Detekt/Spotless, PGlite `2/2`). Sẵn sàng review & merge PR `#224` -> retarget/merge PR `#225`. |
| **Staging** | **`GO` (Có điều kiện kiểm thử thủ công)** | Cần hoàn tất: (1) Merge PR `#224` vào `main` trước, sau đó retarget/rebase PR `#225`; (2) Thực hiện QA trên máy thật cho 5 kịch bản `PARTIAL` (`#12` mất mạng vật lý, `#13` xung đột 2 thiết bị, `#14` RLS đổi live, `#17` xoay màn hình/kill process, `#18` TalkBack/VoiceOver & đo GPU/Heap profiler); (3) Áp dụng migration `is_hidden` nếu test ẩn tin Admin trên Staging DB. |
| **Production** | **`NO-GO` (Tạm dừng chờ 3 cổng bắt buộc)** | Chưa cho phép triển khai thẳng lên Production cho tới khi: **(1)** Hợp nhất PR `#224` & Pilot PR có phê duyệt code review của con người; **(2)** Hoàn tất checklist Staging phía trên với bằng chứng telemetry mạng `eu-central-1` thực tế; **(3)** Product/Infra chốt lịch triển khai cột `is_hidden` (hoặc giữ nguyên luồng không ẩn) trên `bvxilfcctwmgmrwrncvd`. |
