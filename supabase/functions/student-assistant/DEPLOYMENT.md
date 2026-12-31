# Student Assistant Edge deployment

The function verifies user JWTs at the gateway (`verify_jwt = true`) and checks the active Auth user before applying the per-user request limit or querying business tables. Business queries continue to use the caller JWT and RLS.

To enable deterministic search for all active authenticated accounts, set both `ASSISTANT_ENABLED=true` and `ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH=true` in the Edge Function secrets. The public mode is off when either value is missing or false. Without it, access remains private to a valid `ASSISTANT_ALLOWED_USER_ID` and an optional distinct, valid `ASSISTANT_SECOND_USER_ID`; malformed IDs deny private access.

Groq remains off unless its existing server checks pass. Configure `AI_ENABLED=true`, `AI_PROVIDER=groq`, `AI_MODEL=openai/gpt-oss-20b`, and `GROQ_API_KEY`; set `AI_FREE_ONLY=true`, `AI_MAX_PAID_COST=0`, `AI_AUTO_FAILOVER=false`, `AI_FREE_ONLY_ATTESTED=true`, `AI_NO_OVERAGE_ATTESTED=true`, and `AI_PRIVACY_APPROVED=true`; and provide current `AI_ATTESTATION_EXPIRES_AT`, `AI_FREE_QUOTA_CAP`, and `AI_FREE_QUOTA_VERIFIED_AT` values. Quota reservation remains required. Active users must send both `providerConsentVersion: 1` and personal `groqConsent: true` with each request. Legacy clients that omit the version are deterministic-only even if they previously sent consent=true. Absent or false consent never authorizes external provider use, including legacy allowlisted accounts. The Android Remote Config flag controls availability, not personal consent. Viettel embeddings require their own explicit `viettelConsent: true` and the same version; neither provider choice authorizes the other.

Keep `GROQ_API_KEY` and Supabase key material in Edge secrets. Roll back Groq usage with `AI_ENABLED=false` and Viettel with `VIETTEL_AI_ENABLED=false`; disable the endpoint with `ASSISTANT_ENABLED=false`. No client-side flag can override these server checks.

## Document Q&A & PostgreSQL Restricted RAG (Phase 2)

This backend slice serves human-reviewed UTH student procedures and academic
regulations (`STUDENT_CERTIFICATE_REGISTRATION`, `ACADEMIC_REGULATION_PHASE2`,
`TUITION_AND_SCHOLARSHIP`, `STUDENT_POLICY`) through PostgreSQL Restricted RAG
(`public.uth_approved_documents`, `public.uth_document_passages`, and the
`SECURITY INVOKER` RPC `public.search_uth_regulation_candidates`). It returns up to three approved excerpts and canonical citations in the top-level `citations` array. An optional explicitly consented semantic planning request may classify user intent, but cannot generate academic facts. Reviewed policy groups and typed tuition answers remain deterministic.

**Migration ordering:** Apply the additive readiness, scoped-candidate and evidence-unit lookup migrations (20261231120500, 20261231153000, 20261231170000) before deploying this Edge version. The old `search_uth_regulation_passages` RPC is kept unchanged for older deployed Edge; new 2026 candidate hits must be processed by the new scope/fingerprint/claim gate. Roll back Edge first, leave additive migrations in place. Do not apply to production before real Auth/Edge, held-out quality, provider/privacy and rollout acceptance. Full-corpus embedding readiness includes both revisions; only complete uniform same-model nonzero vectors enable hybrid search.

It uses the normal Student Assistant authentication and rate limit. Set
`ASSISTANT_DOCUMENT_QA_ENABLED=true` to enable retrieval for the configured
allowlist; additionally set `ASSISTANT_PUBLIC_DOCUMENT_QA=true` (alongside
`ASSISTANT_PUBLIC_AUTHENTICATED_SEARCH=true`, or pass `publicDocumentQa: true`
with `publicAuthenticatedSearch: true` in `PilotRuntimeConfig`, which keeps
`ASSISTANT_DOCUMENT_QA_ENABLED=false` and `ASSISTANT_PUBLIC_DOCUMENT_QA=false`
as emergency kill switches) when rolling out approved regulation Q&A to all
active authenticated students. Clients must opt in via `?documentCitations=1`
(used by Android alongside `&smartClarify=1`) or `documentCitations: true` in
the request body (`documentCitations: false` explicitly opts out).

PostgreSQL RLS and the Edge validator both enforce `review_status = 'APPROVED'`,
`audience = 'PUBLIC_STUDENTS'`, `superseded_by IS NULL`, `verified_at` within 90
days, active `effective_from..effective_until`, canonical HTTPS URLs on
`daotao.ut.edu.vn`, and 64-hex `source_sha256`. Flipping a row to `WITHDRAWN`
revokes it immediately (`TC315`) without redeploying the Edge Function.

### Seeded Production Corpus (`20261217213000_student_assistant_rag_corpus_seed.sql`)

- **`src-001-qd750` (`APPROVED`, `K2021_K2025`):** 28 verbatim passages from Quyết
  định 750/QĐ-ĐHGTVT (2021), SHA-256 verified against the 31-page PDF, plus 4
  superseded historical rows stored as `WITHDRAWN` (`uth-aca-005-old`,
  `uth-aca-005-old-b`, `uth-aca-009-old`, `uth-aca-009-old-b`).
- **`src-002-qd382` (`APPROVED`, `K2021_K2025`, `effective_from = 2023-04-14`):**
  8 verbatim passages from Quyết định 382/QĐ-ĐHGTVT (2023), SHA-256 verified
  against the 7-page signed PDF, plus 2 `DRAFT` English-progression rows
  (`uth-aca-005-d`, `uth-aca-005-e`) awaiting `SRC-011` (29/08/2024) PDF capture.
- **`src-019-cert-5464` (`DRAFT`, `ALL_ACTIVE`):** 3 pre-validated passages
  (`uth-doc-001..003`) for article 5464 (*Hướng dẫn đăng ký nhận các giấy tờ sinh
  viên*). Once the full-page HTML is archived and its 64-hex SHA-256 is computed,
  promote it without redeploying the Edge Function:

```sql
begin;
update public.uth_approved_documents
   set source_sha256 = '<64-hex-sha256-of-UTH_5464_original.html>',
       verified_at = now(),
       review_status = 'APPROVED',
       updated_at = now()
 where id = 'src-019-cert-5464';

update public.uth_document_passages
   set review_status = 'APPROVED',
       updated_at = now()
 where document_id = 'src-019-cert-5464';
commit;
```

Re-verify active documents within every 90-day window (`TC213`) by re-checking the
official `daotao.ut.edu.vn` source hash and updating `verified_at = now()`.

Before publishing citations, the Edge handler enforces:
- **Facet & Sub-Topic Anchor Guards (`TC212`):** fee, processing-time/deadline,
  dossier/copy-count, or certificate-purpose (loan/military status) questions
  return `REGULATION_INSUFFICIENT_EVIDENCE` unless matching passages explicitly
  declare `FEE`, `DEADLINE_DURATION`, `REQUIRED_DOCS`, or `ELIGIBILITY` in
  `covered_facets`; queries targeting distinct regulation domains (scholarships,
  training scores, physical education, enterprise semester, academic leave,
  tuition waivers, loans, English proficiency, graduation recognition) also
  require matching domain anchors in candidate text.
- **Cohort Guard (`TC211`, Điều 27 Thông tư 56/2026/TT-BGDĐT):** `K2026+`
  questions never receive `K2021_K2025`-only passages; cohort-unspecified
  queries prefer `ALL_ACTIVE` sources first, reject conflicting `K2021_K2025` vs
  `K2026_PLUS` excerpts with `REGULATION_INSUFFICIENT_EVIDENCE`, and explicitly
  stamp cohort applicability (`K2021–K2025` or `K2026+`) onto `section` and
  `version` whenever returning cohort-restricted citations.

For staging intake, fetch the official public page from the allowlisted
`daotao.ut.edu.vn` host in a review session. Record its canonical HTTPS URL,
title, relevant heading, exact short excerpt, audience, SHA-256 of the captured
source, verification timestamp, published version, and effective dates
when known. Compare the excerpt to the original and review the manifest change
before marking it approved. The handler filters drafts, withdrawn versions,
non-public audiences, expired effective periods, and approvals 90 days old or
older. When eligible extracts conflict, it returns insufficient evidence.
Queries about unsupported details also return insufficient evidence. Missing,
unavailable, or unverified sources yield `REGULATION_SOURCE_UNAVAILABLE`.

The optional selector is exercised only with test doubles. Its closed JSON
schema contains exactly `citationId` and `excerpt`. The handler accepts an exact
match to the retrieved excerpt and constructs the response from its own
reviewed record. Altered text, unknown IDs, malformed results, and selector
failure or timeout fall back to the verified excerpt when one is available.
Only the excerpt and its ID enter the selector. The live Edge entry (`server.ts` -> `index.ts`) supports Phase 2.5 Hybrid Vector + Lexical RRF retrieval and 1-pass Grounded Answer Synthesis:
- **Viettel AI Semantic Retrieval:** only versioned, individually opted-in and screened questions may use the configured VAI-Embedding-1B provider; HTTPS allowlist, child timeout and atomic daily cap apply. Opt-out, legacy clients, unsafe text, missing keys and failed embedding automatically use lexical retrieval. No screening guarantees every identifier is removed: disclose this and discourage personal information.
- **Grounded document answers:** upgraded clients receive deterministic typed facts or verbatim reviewed excerpts with scope and citations; academic/financial paraphrases do not call Groq or rely on unverifiable semantic entailment. Other eligible search assistance may use Groq only within the verified configuration, permission and quota gates. Marketplace listing bodies are never supplied to Groq synthesis. Legacy response capabilities remain valid.
- **Revision guard:** apply the new bounded SECURITY INVOKER has_uth_regulation_revision_conflict RPC before Edge deployment; missing/withdrawn/conflicting candidates and RPC transport failure are fail-closed. Publication review and supersession remain mandatory. Only categorical gap labels and bounded request status/timing metrics are recorded by the new handler; existing historical entries are not silently deleted.

To backfill `pgvector` embeddings for `public.uth_document_passages` after setting `VIETTEL_AI_API_KEY`:

```sh
SUPABASE_URL=https://<project>.supabase.co SUPABASE_SERVICE_ROLE_KEY=<key> VIETTEL_AI_API_KEY=<key> node --experimental-strip-types scripts/backfill_uth_passage_embeddings.mjs
```

Run the synthetic HTTP and PGlite corpus checks locally:

```sh
node --test supabase/tests/student_assistant_documents.test.mjs
PGLITE_ROOT=<path-to-pglite> node --test supabase/tests/student_assistant_rag_sql.test.mjs supabase/tests/student_assistant_rag_corpus.test.mjs supabase/tests/student_assistant_knowledge_hitl_sql.test.mjs
```

## Human-in-the-Loop AI Knowledge Pipeline (Phase 3 — `20261218040000_uth_buddy_hitl_knowledge_pipeline.sql`)

- **Anonymized Knowledge Gap Logging (`gaps.ts` + `public.student_assistant_knowledge_gaps`):** When `UTH_REGULATION` returns `INSUFFICIENT_EVIDENCE` or `SOURCE_UNAVAILABLE`, `student-assistant` strips conversational framing, blocks PII (phone numbers, emails, 8–12 digit student IDs, URLs, HTML, tokens, and prompt-injection strings), and invokes the `service_role`-only `record_student_assistant_knowledge_gap` RPC without storing `actor_id`. Student chat messages never write into `uth_approved_documents` or `uth_document_passages`.
- **Admin AI Drafter & Vectorizer (`supabase/functions/student-assistant-drafter/`):** Uses `@supabase/server@1` (`auth: "user"`, `verify_jwt = true`) and verifies `public.is_admin()` before contacting Groq or Viettel AI. On `action: "draft"`, Groq `openai/gpt-oss-20b` extracts up to 5 clauses that must match contiguous normalized spans of the Admin's pasted official document text (falling back to deterministic `Điều / Khoản` slicing when offline), computes SHA-256, optionally pre-embeds via Viettel `VAI-Embedding-1B`, and persists strictly with `review_status = 'DRAFT'` via `admin_save_uth_knowledge_draft`.
- **1-Tap Web Admin Review (`/admin/knowledge`):** Admins inspect `OPEN` knowledge gaps, review/edit `DRAFT` passages against official `https://daotao.ut.edu.vn/...` URLs, and approve (`APPROVED`) or revoke (`WITHDRAWN`) in one click via `admin_review_uth_knowledge_passage` (auto-embedding via Viettel AI when configured and resolving linked gaps atomically). Student RLS remains strictly `review_status = 'APPROVED'`.

## Verified per-credit tuition (separate typed data)

The regular undergraduate fee table is not embedded in generic regulation RAG.
Its deterministic lookup uses the caller JWT and the document Q&A opt-in/kill
switches, before embeddings or Groq. It requires an explicit academic year
(e.g. 2026–2027), entrance cohort, program (standard/advanced/English-medium),
and teaching language for an English-medium module. Incomplete questions get
an editable query template, not an assumed current year or guessed program.
Other levels, discounts, special retake/summer fees, mixed queries and personal
balances are not inferred from this fee table. Only a single exact published
rate may be rendered. Explicit integral credit counts can multiply that rate;
the result excludes other charges. The existing v1 citation response is
preserved, with the reviewed source revision, official URL, section and page.

Deployment sequence (separate from this code review):

1. Apply the new `uth_verified_tuition_rates` migration after its prerequisite
   regulation/security migrations. Verify it in staging first; it installs empty
   tables and RPCs and does not seed or alter generic corpus rows.
2. Deploy the web admin and Edge code. Keep the existing production wrapper,
   authorization, provider and document Q&A configuration unchanged. An empty
   lookup must return insufficient evidence (never substituted generic rows).
3. From authenticated admin **Knowledge → Học phí theo tín chỉ**, load
   `supabase/seeds/uth_tuition_2026_2027_draft.json`. Verify the ten displayed
   rates against official decision 260526-01/QĐ-UTH-KHTV, dated 2026-05-26,
   appendix page 3; compare the original PDF SHA-256:
   `adca09089a937cf3e07d41ff1d85873089161c713c5362ad5f3bfcc557e08997`.
   Import as draft. Validate the source remains invisible to student lookup.
4. Explicitly approve that source after checking every row, source scope and
   revision. Duplicate exact import is idempotent; changed data needs a new
   source and new stable row IDs. Overlapping approved rates cannot be published.
   Use explicit withdrawal for a corrected/superseded source; no update-in-place.
5. Smoke test student Android/web with exact fee questions for each program,
   missing year, English-medium language ambiguity, future year, revoked
   source, unrelated credit limits and contact hours. Verify citation points to
   the original official document, not a synthetic passage. No paid/model call
   is needed for this path.

For source additions, keep academic years separate, preserve null cohort bounds
only where the official table specifies an open-ended range, and never expand
fee coverage from admissions snippets alone. The current ten-row JSON excludes
postgraduate/vừa làm vừa học fee rows. Withdrawal immediately hides a source
from the caller RPC; it is not deleted. The previous Edge revision can still
operate with the original generic corpus if deployment rollback is needed.

### Conversational tuition and cross-domain refinement

Apply `20261229124019_uth_latest_verified_tuition_rate.sql` before deploying the
new Edge entry. The latest RPC uses exact cohort/program/module dimensions and
only the newest matching approved source's academic-year row; the returned year
is shown in the answer. It does not extrapolate from the calendar, tuition of
another program, or prior conversation. Explicit academic-year requests still
use the original exact lookup.

The existing five-minute v2 signed context now has a TUITION discriminator with
only typed confirmed slots (no raw conversation, amounts, source excerpts, or
user data). Subject/auth session binding and reset/expiry rules are unchanged;
both existing Android and web clients accept v2. Short replies may fill slots,
change credits or request latest; each answer re-queries active approved data.
Missing slots use the existing editable follow-up contract. Unsupported
quantities/discounts/special fees remain ungrounded. Generic search refinements
must supply recognizable domain constraints; arbitrary relative/small-talk
fragments never trigger model recovery or infer housing. Unknown refinements
retain the current signed token without extending expiration.

Smoke test under a test account after migration+Edge deployment: start with
"Học phí 1 tín chỉ hệ thường, năm 2026", ask "Còn thiếu gì à", supply cohort and
"Gần nhất là được", then "4 tín chỉ". Check displayed academic year, provenance,
and no model invocation. Also test domain switches, document opt-out, expired
token, and a withdrawn source on staging. No production data changes are
required by this migration.

New clients additionally opt into `tuitionClarification=1`. The response may
include a separate deterministic `clarificationText` for no-evidence tuition
or a valid context-bound ambiguous follow-up. It is not an AI answer, does not
carry price/citations, and must never weaken the grounded `aiSummary` contract.
Existing clients receive the original response shape and editable suggestions;
a release of the updated Android/web client is needed to render the direct text.


## PR #244 rollout gate

Do not merge a draft that auto-releases Web/APK until the backend rollout has been explicitly authorized and coordinated. On approved isolated staging apply migrations 20261229124019_uth_latest_verified_tuition_rate.sql, 20261229174000_uth_regulation_revision_guard.sql and 20261230133418_uth_regulation_2026_verified.sql first; verify RLS and RPCs; deploy the pinned Edge revision, validate both legacy and versioned clients; only then deploy matching Web/APK. Production rollout is a separate approval with migration/Edge before automatic client release. Older strict Edge versions reject newly added request fields, so client-first rollout is not compatible.

Rollback: older clients remain deterministic-only with new Edge. If Edge must roll back, disable both providers and the assistant as needed, and coordinate client rollback instead of forcing old request decoders to accept new payloads. Do not destructively reverse migrations. Preserve Auth and RLS; validate exact deployed hash, staging acceptance, and source withdrawals. See docs/plans/buddy-release/ACCEPTANCE.md.

### Quy chế đào tạo UTH 2026 (QĐ 260918-06/QĐ-UTH-ĐT)

- [Thông báo chính thức đăng 29/12/2026](https://daotao.ut.edu.vn/quyet-dinh-ban-hanh-quy-che-dao-tao-trinh-do-dai-hoc-cua-truong-dai-hoc-giao-thong-van-tai-thanh-pho-ho-chi-minh/), [PDF nguồn 40 trang](https://daotao.ut.edu.vn/wp-content/uploads/2026/12/2026.09.18-Quy-che-dao-tao-trinh-do-dai-hoc-UTH.pdf), ký và có hiệu lực 18/09/2026; SHA-256 `102f99bc1018e849a337aeb136987aceb55f21b9c98c0a0d3249e46272aa79e2`.
- Migration `20261230133418_uth_regulation_2026_verified.sql` bổ sung 43 đoạn nguyên văn đã đối chiếu PDF (trang PDF, không phải số trang in của phần Quy chế). Điều 27 giữ quy định cũ với đối tượng chuyển tiếp; từ HK2 2026–2027 quy định có lợi có thể **được xem xét**, không tự động. Không thay thế QĐ 750/382 trong dữ liệu K2021–K2025; không phê duyệt hai đoạn tiếng Anh cũ đang DRAFT.
- Đường tra cứu có nhóm điều khoản bắt buộc, tránh lựa chọn rời rạc từ top 5 khi quy tắc có ngoại lệ. Nếu thiếu khóa hoặc thiếu đoạn đã duyệt thì không kết luận; câu hỏi ngoài nhóm vẫn dùng đường RAG hiện có. Dữ liệu mới không được trộn vào RAG cũ khi Edge chưa nâng cấp. Không cần embedding hoặc model bên ngoài cho các câu trả lời chính sách này. Fingerprint từng đoạn khóa bản tóm tắt vào đúng phiên bản đã xác minh; thay đổi nội dung phải cập nhật nguồn và fingerprint sau khi đối chiếu, không tiếp tục dùng tóm tắt cũ. Đây không phải toàn bộ 27 điều.
- Trước khi phát hành tới production, kiểm tra source hash, trạng thái review, lịch sử migration và kiểm thử Supabase local; áp dụng migration rồi mới triển khai Edge tương ứng. Không triển khai production bằng workflow local. Không phát hành trực tiếp nếu chưa nghiệm thu chính sách / UI. Các đoạn sẽ hết hạn theo cơ chế tái xác minh 90 ngày hiện hữu.
- Xác minh nguồn: `python supabase/tests/verify_uth_regulation_2026_source.py <pdf-goc>` (cần Poppler). Test PGlite: `PGLITE_ROOT=<path-to-pglite> node --test supabase/tests/student_assistant_regulation_2026.test.mjs`. Workflow Buddy regulation local acceptance kiểm thử Auth ES256, REST/RLS, Edge và PostgreSQL trên Docker runner riêng; không gọi production/model. Hai lỗi bootstrap migration lịch sử chỉ được xử lý trong bản sao QA, không sửa lịch sử đã phát hành.
