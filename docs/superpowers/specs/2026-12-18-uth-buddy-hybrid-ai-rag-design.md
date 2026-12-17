# Thiết kế: UTH Buddy Hybrid AI RAG, Tổng hợp Bám nguồn & Điều khiển Từ xa (Hướng B)

- **Ngày:** 2026-12-18
- **Quy mô:** 1 dự án liên tầng (`Supabase Postgres pgvector` + `Edge Function student-assistant` + `Android UI & Firebase Remote Config` + cập nhật đặc tả)

> [!IMPORTANT]
> Mọi câu trả lời tổng hợp của AI (`aiSummary`) chỉ được sinh **sau khi** dữ liệu đã vượt qua RLS, `Cohort Guard` (`TC211`) và `Facet Guard` (`TC212`). Nếu không đủ bằng chứng trong văn bản đã duyệt của trường, hệ thống từ chối trả lời ngay (`INSUFFICIENT_EVIDENCE`) và tuyệt đối không gọi LLM suy đoán.

---

## 1. Mục đích & Lý do (Intent & Why)

Sinh viên UTH thường đặt câu hỏi bằng văn phong đời thường, viết tắt hoặc nối tiếp nhiều lượt trên mạng 4G/Wi-Fi trường không ổn định. Bản hiện tại (`v1.0.530`) chưa phát huy được sức mạnh AI vì:
1. Hỏi đáp quy chế chưa có tìm kiếm ngữ nghĩa tiếng Việt và chưa có câu trả lời tổng hợp trực diện phía trên thẻ trích dẫn.
2. Ô tích bật/tắt Groq ở thanh nhập liệu gây rối giao diện, mặc định đang tắt, trong khi phía server lại bị chốt chặn 24 giờ tự tắt ngầm và thiếu `ASSISTANT_CONTEXT_SECRET` cho hội thoại nhiều lượt.

**Thiết kế mới giải quyết trọn vẹn theo đúng yêu cầu:**
- **Lõi tìm kiếm ngữ nghĩa luôn bật (Cách 1):** Mọi câu hỏi quy chế hợp lệ (đã tự động xóa SĐT/email/MSSV) được nhúng qua **Viettel AI (`VAI Embedding 1B`)** kết hợp từ khóa Postgres (`pgvector` Hybrid RRF) để bắt trúng điều khoản dù sinh viên hỏi vòng vo.
- **Bỏ ô tích Groq trên màn hình, mặc định luôn bật AI tổng hợp & điều khiển qua Firebase Remote Config:** Tích hợp cờ `student_assistant_ai_enabled` (mặc định `true`) vào [RemoteConfigGateCoordinator.kt](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/RemoteConfigGateCoordinator.kt) sẵn có để quản trị viên bật/tắt tức thì từ Firebase Console mà không cần phát hành lại app.
- **1 lượt gọi Groq duy nhất khi mạng ổn định:** Sinh đồng thời **đoạn tóm tắt 2–3 câu bám nguồn** + **2–3 chip câu hỏi mẫu tiếp theo** sát tình huống và giữ mạch hội thoại nhiều lượt.
- **Tự ngắt tức thì khi mạng kém (nhánh dự phòng không gọi Groq):** Nếu mạng chậm làm Groq quá `1.800 ms` (hoặc Remote Config tắt AI), hệ thống trả ngay thẻ dẫn chứng/tin đăng gốc kèm bộ chip câu hỏi mẫu dựng sẵn tại chỗ.

---

## 2. Mục tiêu, Phi mục tiêu & Điều cấm

### Goals
1. **Hybrid Vector + Lexical RAG trên Supabase:** Bật `pgvector 0.8.2`, lưu vector của `VAI Embedding 1B` trên `public.uth_document_passages` và kết hợp tìm kiếm cosine + FTS/`pg_trgm` qua RRF trong hàm `SECURITY INVOKER` `search_uth_regulation_passages`.
2. **Tổng hợp câu trả lời + gợi ý hỏi tiếp trong 1 lượt Groq (`openai/gpt-oss-20b`):** Hiển thị khung trả lời ngắn gọn ngay phía trên các thẻ trích dẫn/tin đăng và các chip gợi ý hỏi tiếp ở cuối lượt trả lời.
3. **Hội thoại nhiều lượt cho cả Quy chế và Tìm kiếm:** Mở rộng token ngữ cảnh ký HMAC trong [context.ts](file:///d:/APP/UTH-Connect/supabase/functions/student-assistant/context.ts) (hạn 5 phút, khóa theo `sub` + `session_id`) cho phép hỏi nối câu ngắn ở cả quy chế lẫn trọ/sách/sự kiện.
4. **Gỡ bỏ checkbox Groq trên UI & điều khiển qua Firebase Remote Config:** Thu gọn thanh nhập liệu trong [StudentAssistantScreen.kt](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantScreen.kt), công khai minh bạch quyền riêng tư ở thẻ giới thiệu đầu màn hình, và điều khiển bật/tắt AI từ xa qua cờ `student_assistant_ai_enabled` (kết hợp công tắc server `AI_ENABLED` / `VIETTEL_AI_ENABLED`).
5. **Tương thích ngược 100% với APK `v1.0.530`:** Chỉ trả thêm trường mới khi client gửi cờ `?aiAnswer=1` từ [SupabaseRestClient.kt](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/data/repository/SupabaseRestClient.kt#L414).

### Non-Goals
- Không nhúng vector cho các bảng tin đăng biến động (`rental_posts`, `books`, `events`) để giữ chính xác tuyệt đối các bộ lọc định lượng (giá tiền, cơ sở, tiện nghi, ngày giờ).
- Không chuyển sang streaming từng chữ (SSE) để đảm bảo bước hậu kiểm chống bịa đặt (`citedIds`, niên khóa, lọc PII/URL) hoàn tất 100% trước khi hiển thị.
- Không dùng LLM sinh văn bản của Viettel AI; Viettel chỉ đảm nhiệm `VAI Embedding 1B` để tối ưu chi phí credit.

### Anti-Goals
- Bịa ra con số học phí, điểm số, thời hạn hoặc áp nhầm quy chế `K2021–K2025` sang `K2026+`.
- Làm lỗi parse (`ignoreUnknownKeys = false` hoặc `require(context == null)`) trên các máy sinh viên đang dùng APK `v1.0.530`.
- Xoay vòng chờ quá hạn khi mạng di động yếu hoặc khi Viettel/Groq hết hạn mức.
- Gửi thông tin nhạy cảm (email, SĐT, MSSV, tài liệu `DRAFT`/`WITHDRAWN`/`STAFF`) ra ngoài Postgres.

---

## 3. Các phương án đã cân nhắc & Quyết định

| Phương án | Mô tả | Đánh đổi & Quyết định |
| :--- | :--- | :--- |
| **B1 + Dự phòng B3 không Groq + Remote Config** *(Đã chọn)* | Viettel `VAI Embedding 1B` + Postgres `pgvector` trả kết quả lõi; Groq tóm tắt + gợi ý hỏi tiếp trong 1 lượt khi mạng tốt; mạng kém hoặc Remote Config tắt AI thì trả thẻ gốc + chip gợi ý tĩnh. | **Được chọn:** Độ hiểu tiếng Việt cao, chi phí credit Viettel cực thấp, phản hồi nhanh ~0,5s, giao diện gọn không còn ô tích rườm rà, chủ động tắt/bật từ xa. |
| **B2 — Thuần Viettel AI 100%** | Dùng Viettel cho cả Embedding, Rerank và LLM tóm tắt. | **Loại:** Tốn thêm credit ở chiều sinh văn bản và chậm hơn Groq sẵn có. |
| **B3 thuần túy — Chỉ dùng Groq trên FTS** | Không dùng `pgvector`, dùng Groq dịch từ khóa cho FTS. | **Chỉ giữ phần dự phòng không gọi Groq khi mạng yếu:** Nhạy ngữ nghĩa kém hơn `VAI Embedding 1B` khi sinh viên kể tình huống không khớp từ vựng gốc. |

---

## 4. Kiến trúc & Luồng Xử lý Chi tiết

```mermaid
flowchart TD
    A["Sinh viên gửi câu hỏi (App đọc cờ Firebase student_assistant_ai_enabled)"] --> B["Edge handler.ts: Khử PII + Giải mã Context 5 phút"]
    B --> C{"Vi phạm BLOCKED / OUT_OF_SCOPE?"}
    C -- "Có" --> D["Từ chối ngay (0 gọi Viettel/Groq)"]
    C -- "Không" --> E{"Loại yêu cầu?"}
    E -- "Quy chế UTH" --> F["Viettel VAI Embedding 1B (timeout 1200ms, trần 2000 lượt/ngày)"]
    F -- "Thành công" --> G["RPC search_uth_regulation_passages (Hybrid Lexical + Vector RRF, RLS)"]
    F -- "Mạng yếu / Quá 1200ms / Tắt" --> G2["RPC search_uth_regulation_passages (Lexical FTS + pg_trgm nội bộ)"]
    G --> H["Cohort Guard (TC211) + Facet Guard (TC212) + Tách câu ghép"]
    G2 --> H
    E -- "Tìm Trọ / Sự kiện / Sách" --> I["Truy vấn SQL định lượng + RLS"]
    H --> J{"Có kết quả hợp lệ & Client hỗ trợ ?aiAnswer=1?"}
    I --> J
    J -- "Không đủ bằng chứng / Không khớp" --> K["Trả thông báo chuẩn / thẻ rỗng (0 gọi Groq tóm tắt)"]
    J -- "Có kết quả" --> L{"student_assistant_ai_enabled = true & Còn quota Groq?"}
    L -- "Có (Mạng ổn định)" --> M["Gọi Groq 1 lượt (timeout 1800ms): Tóm tắt 2-3 câu + 2-3 câu hỏi mẫu"]
    M -- "Hợp lệ sau kiểm tra citedIds" --> N["Trả aiSummary + Thẻ gốc + followUps động + Context v2"]
    M -- "Mạng kém >1800ms / Hậu kiểm loại" --> O["Trả Thẻ gốc + Chip câu hỏi mẫu dựng sẵn + Context v2"]
    L -- "Tắt từ Remote Config / Hết quota" --> O
```

### 4.1. Database Migration (`pgvector` + Hybrid RRF + Trần bảo vệ Credit Viettel)
- Migration mới `supabase/migrations/20261218020000_student_assistant_hybrid_vector_rag.sql`:
  1. Bật `create extension if not exists vector with schema extensions;`.
  2. Bổ sung vào `public.uth_document_passages` các cột `embedding extensions.vector`, `embedding_model text`, `embedded_at timestamptz`. (Kiểu `vector` không khóa cứng số chiều của `pgvector 0.8.2` giúp lưu chính xác kích thước vector thực tế của `VAI Embedding 1B` và kiểm tra khớp số chiều lúc truy vấn qua `extensions.vector_dims`).
  3. Thay thế hàm `SECURITY INVOKER` `public.search_uth_regulation_passages(p_query text, p_limit integer default 5, p_query_embedding extensions.vector default null, p_embedding_model text default null)`:
     - Giữ nguyên RLS `authenticated` và bộ điểm từ khóa `lex_score`.
     - Khi có `p_query_embedding` cùng `embedding_model` và khớp số chiều: tính độ tương đồng cosine `sem_sim = 1 - (p.embedding <=> p_query_embedding)`, lọc ngưỡng ngữ nghĩa `sem_sim >= 0.58` và hợp nhất thứ hạng bằng **Reciprocal Rank Fusion (RRF)** với chuẩn hóa điểm tương thích `RELATIVE_RANK_CUTOFF` trong [documents.ts](file:///d:/APP/UTH-Connect/supabase/functions/student-assistant/documents.ts#L17).
  4. Tạo hàm RPC nguyên tử `public.consume_student_assistant_embedding_quota(p_cap integer)` (chỉ cấp cho `service_role`) đếm số lượt gọi nhúng theo ngày UTC, mặc định khóa trần **2.000 lượt/ngày** (~25 credit Viettel/ngày) để bảo vệ tuyệt đối tài khoản Viettel AI khi có tải đột biến.

### 4.2. Adapter Viettel AI & Script Nhúng Kho Quy chế
- Module mới `supabase/functions/student-assistant/viettel.ts`:
  - Đọc từ Supabase Secrets: `VIETTEL_AI_API_KEY`, `VIETTEL_AI_EMBEDDING_URL` (mặc định `https://viettelai.vn/model-as-a-service/v1/embeddings`, khóa allowlist HTTPS thuộc `viettelai.vn` / `*.viettelai.vn`), `VIETTEL_AI_EMBEDDING_MODEL` (mặc định `VAI-Embedding-1B`), `VIETTEL_AI_ENABLED` (mặc định `true` khi có API key), `VIETTEL_AI_DAILY_CAP` (mặc định `2000`).
  - Chỉ gọi khi câu hỏi đã qua `sanitizeRawQuestion` và `!hasSensitiveData`; áp timeout cứng `1.200 ms`; nếu lỗi hoặc quá hạn thì trả `null` để rơi êm về tìm kiếm từ khóa Postgres.
- Script `scripts/backfill_uth_passage_embeddings.mjs`: đọc các dòng trong `public.uth_document_passages`, gọi Viettel Embedding API cho `section + search_keywords + excerpt` và cập nhật `embedding`, `embedding_model`, `embedded_at`.

### 4.3. Tổng hợp 1 lượt Groq, Hội thoại nhiều lượt & Entrypoint `server.ts`
- **Đưa `server.ts` vào Git & gỡ khóa tự tắt 24h/30 ngày *(Quyết định của Builder)*:**
  - Lưu chính thức `supabase/functions/student-assistant/server.ts` vào repo để đồng bộ hoàn toàn với Supabase Cloud (`bvxilfcctwmgmrwrncvd`).
  - Bỏ điều kiện tự tắt ngầm sau 24h/30 ngày trong cấu hình vận hành chính thức ở [index.ts](file:///d:/APP/UTH-Connect/supabase/functions/student-assistant/index.ts#L41-L52) và [provider.ts](file:///d:/APP/UTH-Connect/supabase/functions/student-assistant/provider.ts#L31); nâng trần mặc định toàn hệ thống lên **`1000` lượt Groq/ngày** (ngắt an toàn ở 80% = **800 lượt/ngày**, ghi đè được qua `AI_FREE_QUOTA_CAP`), giữ công tắc tắt tức thì `AI_ENABLED=false`.
- **Giữ bất biến tối đa 1 lượt gọi Groq / HTTP request *(Quyết định của Builder)*:**
  - Giữ nguyên khóa `UNIQUE (actor_hash, request_id)` trong bảng quota (`TC237`). Với câu hỏi quy chế và các câu tìm trọ/sách/sự kiện bắt được bằng bộ phân tích xác định (chiếm đa số), slot Groq duy nhất đó được dùng cho bước **Tổng hợp câu trả lời + Gợi ý hỏi tiếp** (`timeout 1.800 ms`). Nếu một câu tìm kiếm quá mơ hồ đã dùng 1 slot Groq trước truy vấn (`extractGroundedIntent`), hệ thống không gọi Groq lần 2 mà dùng tóm tắt số lượng sẵn có + chip gợi ý tĩnh.
- **Hậu kiểm chống ảo giác (`validateGroundedSynthesis`):**
  - Groq trả JSON `{ decision, answerSummary, citedIds, followUps }`.
  - Bắt buộc `decision === "ANSWER"`, `citedIds` không rỗng và khớp 100% với ID thẻ đã duyệt trong phản hồi; `answerSummary` (`<= 360` ký tự) không chứa HTML/URL/email/SĐT/prompt-injection và không mâu thuẫn nhãn niên khóa (`K2021–K2025` vs `K2026+`); `followUps` (tối đa 3 câu, `<= 90` ký tự) không chạm bộ lọc `BLOCKED` / `OUT_OF_SCOPE`. Sai bất kỳ điều kiện nào -> bỏ `aiSummary` và dùng `buildDeterministicFollowUps`.
- **Ngữ cảnh nhiều lượt `v2` chỉ bật khi có `?aiAnswer=1` *(Quyết định của Builder)*:**
  - Mở rộng [context.ts](file:///d:/APP/UTH-Connect/supabase/functions/student-assistant/context.ts) hỗ trợ cả `SEARCH` và `REGULATION` (lưu `procedure`, `cohortScope`, `anchorQuery` đã khử PII `<= 160` ký tự, hạn 5 phút).
  - Chỉ đính kèm `context` cho `UTH_REGULATION` khi client gửi `?aiAnswer=1`, vì APK `v1.0.530` cũ kiểm tra cứng `require(context == null)` đối với câu trả lời quy chế.

### 4.4. Giao diện Android & Điều khiển Firebase Remote Config
- **Firebase Remote Config ([RemoteConfigGateCoordinator.kt](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/RemoteConfigGateCoordinator.kt) & [MainActivity.kt](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/MainActivity.kt)):**
  - Thêm khóa `student_assistant_ai_enabled` (mặc định `true` trong `DEFAULT_VALUES` và lưu cache trong `SavedGate`), tự động kích hoạt thời gian thực qua `ConfigUpdateListener` sẵn có.
  - Truyền `aiEnabled` xuống `StudentAssistantRoute` -> `StudentAssistantViewModel` để quyết định cờ gửi lên server (`groqConsent = aiEnabled`). Khi quản trị viên gạt `student_assistant_ai_enabled = false` trên Firebase Console, toàn bộ máy sinh viên chuyển ngay về chế độ tra cứu thẻ nguyên văn + gợi ý tĩnh mà không gọi Groq.
- **Giao diện UTH Buddy ([StudentAssistantScreen.kt](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantScreen.kt) & [StudentAssistantSmartPrompts.kt](file:///d:/APP/UTH-Connect/app/src/main/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantSmartPrompts.kt)):**
  - **Xóa hàng checkbox Groq** ở thanh nhập liệu dưới cùng, giúp khung chat thoáng và gọn hơn.
  - Cập nhật thẻ thông báo quyền riêng tư đầu màn hình (`student_assistant_privacy` vi/en) nêu rõ câu hỏi được tự động ẩn thông tin định danh cá nhân trước khi xử lý tìm kiếm ngữ nghĩa và tổng hợp câu trả lời.
  - Hiển thị khối **`aiSummary`** (dùng `Surface` + `UthDimens` chuẩn của hệ thống) nằm ngay trên các thẻ trích dẫn `AssistantCitationContent` / `AssistantResultCard`.
  - Hiển thị các chip **`followUps`** (`AssistantRefinementSpec.SuggestedFollowUp`, vùng chạm `>= 48dp`) ở cuối phản hồi; bấm vào gửi câu hỏi tiếp theo và giữ nguyên thanh ngữ cảnh `AssistantActiveContextBar`.

### 4.5. Cập nhật Đặc tả ([AI_STUDENT_SEARCH_PLAN.md](file:///d:/APP/UTH-Connect/docs/AI_STUDENT_SEARCH_PLAN.md) & [DEPLOYMENT.md](file:///d:/APP/UTH-Connect/supabase/functions/student-assistant/DEPLOYMENT.md))
- Cập nhật điều khoản `TC287` và hướng dẫn vận hành để phản ánh kiến trúc Hybrid Vector RAG + Grounded Synthesis kèm cờ điều khiển từ xa (`student_assistant_ai_enabled` trên Firebase Remote Config và `AI_ENABLED` / `VIETTEL_AI_ENABLED` trên Supabase), trong khi giữ nguyên bất biến bảo mật RLS, `TC211`, `TC212` và `TC237`.

---

## 5. Phần để Builder chủ động khi lập kế hoạch thi công

- Công thức chuẩn hóa điểm RRF chi tiết giữa `lex_score` và `sem_sim` miễn là toàn bộ `302+` bài test hiện có và bộ test truy vấn đời thường mới đều xanh 100%.
- Nội dung prompt hệ thống cho Groq và bộ câu hỏi mẫu dự phòng `buildDeterministicFollowUps` bám sát 36 đoạn quy chế `APPROVED` hiện có trong kho dữ liệu.
- Cấu trúc tách file test cho `viettel.ts`, `provider.ts`, `context.ts`, PGlite `pgvector` và unit test ViewModel/Parser/RemoteConfig trên Android.
