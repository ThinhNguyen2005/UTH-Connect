# Benchmark và gate nghiệm thu UTH Buddy — NO-GO

Theo dõi #247–#251. Tách đánh giá nguồn, định tuyến, câu trả lời và runtime. Không xem CI xanh hoặc một câu hỏi đúng là chứng nhận RAG.

## Dataset đã khóa độc lập

- 208 lượt tiếng Việt: 52 development (file `benchmark-development.jsonl`, SHA-256 `6c51e3d42d336ddc0510fac429a0b39ae8c3686b27e9afd7e443ff0e0ba38155`), 156 held-out (`83933d23aaa8d318d531e3b948ebed1de869d2f2ef9955074330fa37c5c1e864`). 177 câu standalone, 31 lượt trong 10 hội thoại; một câu gốc lặp chủ đích ở hai kịch bản.
- Bộ fresh holdout 30 lượt/15 nhóm nghiệp vụ mới, SHA-256 `f673080b3aab5d65c42cca8fce85b079849af7cf32bf922e63e657204ffe393a`, khóa 31/12/2026 12:44:01 UTC. Không công khai câu giữ lại cho người triển khai trong giai đoạn tuning; người nghiệm thu độc lập giữ bản và đối chiếu SHA. Bản cuối sẽ bàn giao toàn bộ câu và cách tái tạo.
- Snapshot chính thức: 103 APPROVED passages (4 WITHDRAWN không dùng), 4 reviewed document revisions, 10 mức học phí có cấu trúc; manifest gồm ID/hash excerpt và URL/revision, SHA `88c995a5d500c03eae0007c1c73320c65f5776946c69d0f9a81e93fdbd6f27b3`. Không có dữ liệu cá nhân. Mỗi câu có loại intent, hành vi ANSWER/CLARIFY/ABSTAIN và nhóm ID nguồn cần thiết, không cài đáp án benchmark vào runtime.
- Các miền: học phí, đăng ký học phần, học lại, thi, tốt nghiệp, học vụ khác, nhà trọ, sách, sự kiện; hội thoại, lỗi dấu/chính tả/viết tắt, trường hợp bất định và không đủ nguồn. Dữ liệu catalog phải lấy từ fixture có thực trong DB test cô lập để kiểm tra SQL/Edge thật, không mock retrieval.

## Before/after đã đo — chỉ lane PGlite cục bộ

Các kết quả sau chạy bằng handler thật và PostgreSQL PGlite SQL RPC thật, corpus được duyệt đúng ID; Auth claims/transport được thiết lập trong harness, không chạy provider thật và không phải Android/hosted Supabase. Số liệu được đo lại sau sửa DATE serialization theo PostgREST. Root tái lập baseline/a6 trên checkout khớp SHA và hash held-out.

| Chỉ số | Baseline `93f3734` | Bản đầu `a6c251e` | Bản rộng `ec0a3cd` | Truy xuất phạm vi `68e02ba` |
|---|---:|---:|---:|---:|
| 101 câu cần ANSWER có EXACT_MATCH và đủ nhóm citation | 30/101 | 33/101 | 33/101 | 34/101 |
| 122 lượt học vụ/không rõ miền, route UTH | 51/122 | 55/122 | 69/122 | xem aggregate riêng |
| Recall@5 lexical, 80 câu quy chế answerable (missed route/direct-only = 0) | 21.04% | — | — | 34.48% |
| MRR@5 lexical cùng mẫu | .197 | — | — | .340 |
| All-gold coverage kết hợp lexical/direct, cùng 80 | 28/80 | — | — | 39/80 |
| Câu có citation sai trên 17 câu cần hỏi lại/abstain | 1 | 1 | 1 | 0 |
| Fresh holdout, đủ nguồn | 5/30 | — | 5/30 | 4/30 |

Scoped candidate Recall@12 35.52%, MRR@12 .342; không so K12 với K5 để tuyên bố cải thiện sai. Fresh Recall@5 15.0%→31.67%, MRR .167→.261, nhưng đáp đủ nguồn giảm 5→4, phát hiện hồi quy nhóm tạm nghỉ học. Lỗi người dùng đã chuyển từ CLARIFY_MISSING_TOPIC không retrieval/citation sang câu trả lời có nguồn hai khóa và signed context, nhưng strict gold chi tiết vẫn chưa đủ. Đây là diagnostic, **NO-GO**.

Chưa đo full catalog 34 holdout turns, actual provider/embedding, Auth/Edge/Android E2E. Latency PGlite cục bộ p95 repeated ~55→54ms, fresh ~52→76ms, không phải production p95. Không suy đoán chi phí hoặc token khi không có provider telemetry.

## Acceptance và cách đo

1. Freeze exact main/candidate/corpus SHA, model/revision/provider consent, same data and budget; đo per-domain intent accuracy (đủ route; không định nghĩa lại sau kết quả), Recall@K và MRR trên gold retrieved passage groups, ghi cả direct lookup và lexical; report missing routes as misses; compare identical K.
2. Groundedness và relevance review độc lập từng claim vs approved source, thời gian/khóa đúng, không chỉ kiểm source ID. Gold group AND/OR; unknown hoặc conflicting scope phải hỏi thêm/abstain; no unsupported propositions. Lưu denominator từng metric và judgment criteria.
3. Fallback rate = generic/irrelevant fallback trên câu answerable; không tính clarification đúng hay abstain đúng thành fail. Track wrong cited answer separately. Actual provider planned/attempted/sent/usable/failure/quota và token counts nếu provider trả; latency p50/p95 per stage, cost theo verified provider free quota and actual sends, không báo tiền suy ra nếu thiếu dữ liệu.
4. Real Supabase Auth → Edge → PostgreSQL isolated GitHub Actions, real approved source snapshots, real provider/embedding only in protected QA environment with dedicated key and owner confirmed free/no-overage budget, không prod key or user data; deterministic cases no provider should show 0 sends. Use actual catalog DB query and no mock retrieval. QA-only Android build opts into emulator-local HTTPS with synthetic test users and signed context, verifies ordinary debug excludes QA, source click and account isolation. Focused test route not claim full MainActivity/Firebase/dashboard/physical device acceptance.
5. Merge gate: independent revised repeated AND fresh holdout, strong improvement across domains with no new fresh regressions, no unsupported high-stakes academic claim, source coverage and actual response relevance meet agreed targets; budget/latency recorded. Run actual Android + backend and provider when supported. All applicable CI exact current main and candidate must be green, but green unit tests alone are not acceptance. Release/deploy remains separate.

Protected real-provider workflow default off. No provider key is committed. No production mutation or deployment from this draft.
