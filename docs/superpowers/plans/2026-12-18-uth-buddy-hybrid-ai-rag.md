# UTH Buddy Hybrid AI RAG & Remote-Controlled Grounded Synthesis Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task inside an isolated git worktree (`superpowers:using-git-worktrees`). Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Upgrade UTH Buddy with always-on Viettel `VAI Embedding 1B` + PostgreSQL `pgvector` Hybrid RRF retrieval, multi-turn conversation context (`v2`), 1-pass Groq grounded answer synthesis + follow-up question chips with instant poor-network local fallback, and Firebase Remote Config (`student_assistant_ai_enabled`) control without the bottom Groq checkbox.

**Architecture:** PostgreSQL `search_uth_regulation_passages` (`SECURITY INVOKER` + RLS) combines existing lexical FTS/`pg_trgm` scoring with `pgvector` cosine similarity via RRF whenever `viettel.ts` returns a query embedding within `1200ms` (capped at `2000` embeddings/day in Postgres). After deterministic `Cohort Guard` (`TC211`) and `Facet Guard` (`TC212`) approve evidence, `handler.ts` issues an HMAC-signed multi-turn context (`SEARCH` or `REGULATION`) and—when `?aiAnswer=1` and `groqConsent = true`—runs one `1800ms`-bounded Groq `openai/gpt-oss-20b` call to produce validated `{ aiSummary, followUps }`, degrading cleanly to deterministic cards + local follow-up chips on slow networks or when `student_assistant_ai_enabled = false`.

**Tech Stack:** PostgreSQL 17 (`pgvector 0.8.2`, `pg_trgm`), Supabase Edge Functions (Deno / TypeScript, `@supabase/server@1`), Node `node:test` + `@electric-sql/pglite`, Android Kotlin + Jetpack Compose + Material 3 (`UthDimens`) + Hilt + Kotlinx Serialization + Firebase Remote Config.

**Spec:** [uth_buddy_hybrid_ai_rag_design.md](file:///C:/Users/Abc/.gemini/antigravity/brain/3ff85b6b-a716-40df-9db8-9bdeace10745/uth_buddy_hybrid_ai_rag_design.md) (committed to `docs/superpowers/specs/2026-12-18-uth-buddy-hybrid-ai-rag-design.md` in the execution worktree alongside `docs/superpowers/plans/2026-12-18-uth-buddy-hybrid-ai-rag.md`).

## Global Constraints

- **Backward Compatibility (`v1.0.530` APKs):** `StudentAssistantResponseParser.kt` uses `Json { ignoreUnknownKeys = false }` and legacy `StudentAssistantCitationMapping.kt` requires `context == null` on `UTH_REGULATION`. Edge MUST omit `aiSummary`, `followUps`, and regulation `context` unless the request specifies `?aiAnswer=1` (or `body.aiAnswer === true`).
- **Deterministic Guards Before Synthesis:** Never call Groq synthesis when retrieval returns `INSUFFICIENT_EVIDENCE`, `SOURCE_UNAVAILABLE`, `NO_MATCH`, `NEEDS_CLARIFICATION`, `BLOCKED`, or `OUT_OF_SCOPE`. `Cohort Guard` (`TC211`) and `Facet Guard` (`TC212`) remain authoritative.
- **Single-Groq-Call Invariant (`TC237`):** Respect `UNIQUE (actor_hash, request_id)` in `public.student_assistant_ai_reservations`. At most 1 Groq call per HTTP request; if an ambiguous search already spent its 1 Groq call on `extractGroundedIntent`, skip synthesis and return `deterministicFollowUps`.
- **Privacy & Cost Caps:** Strip PII via `sanitizeRawQuestion` and block `hasSensitiveData` before calling Viettel or Groq. Enforce `https://` allowlist on `viettelai.vn` / `*.viettelai.vn`, daily DB cap `2000` for Viettel embeddings (`VIETTEL_AI_DAILY_CAP`), and daily DB cap `1000` (80% cutoff = `800`) for Groq (`AI_FREE_QUOTA_CAP`).
- **Timeouts:** Viettel Embedding hard timeout = `1200ms`; Groq synthesis hard timeout = `1800ms`; overall handler timeout = `8000ms`. Sub-timeouts MUST use child `AbortController`s so they never abort the parent request.
- **Design System & Project Gates:** Reuse `UthDimens`, `MaterialTheme.colorScheme`, `UthStatusBadge`, and `AssistantRefinementChips` (`>= 48dp` min touch target via `UthDimens.Size.MinTouchTarget`); zero new dependencies or raw `dp`/hex colors. Must pass `node --test`, `./gradlew detekt spotlessCheck`, `./gradlew :app:testDebugUnitTest`, and `./gradlew :app:compileDebugAndroidTestKotlin`.

## Review Focus

1. **Legacy `v1.0.530` client requests without `?aiAnswer=1`:** Response JSON must contain zero unknown keys (`aiSummary`, `followUps` absent) and `context` omitted for `UTH_REGULATION` (tested in Task 4).
2. **Groq cites a non-existent passage ID, flips `K2021–K2025` to `K2026+`, or outputs a URL/phone/blocked prompt in `aiSummary` or `followUps`:** Server drops `aiSummary`, filters unsafe `followUps`, and substitutes `buildDeterministicFollowUps` (tested in Task 3).
3. **Slow mobile network where Viettel exceeds `1200ms` or Groq exceeds `1800ms`:** Child controller aborts cleanly without triggering HTTP `504 REQUEST_TIMEOUT`; turn returns verified cards + deterministic follow-up chips (tested in Tasks 2 & 4).
4. **Multi-turn regulation follow-up switches cohort (*"Thế còn khóa K2026 thì sao?"* after a `K2021–K2025` turn):** Explicit `K2026+` in the new question overrides `RegulationContext.cohortScope` and triggers `TC211` `REGULATION_INSUFFICIENT_EVIDENCE` when only `K2021_K2025` passages exist (tested in Task 4).
5. **Firebase Remote Config flips `student_assistant_ai_enabled = false` live or user taps `+` (`Clear`) in chat:** `StudentAssistantViewModel` retains the active `aiEnabled` Remote Config state across `Clear` and sends `groqConsent = false` when Remote Config disables AI (tested in Tasks 5 & 6).

---

### Task 1: PostgreSQL Hybrid Vector + Lexical RRF Migration & Daily Embedding Quota Guard

**Files:**
- Create: `supabase/migrations/20261218020000_student_assistant_hybrid_vector_rag.sql`
- Modify: `supabase/tests/student_assistant_rag_sql.test.mjs`
- Modify: `supabase/tests/student_assistant_rag_corpus.test.mjs`

**Interfaces:**
- Consumes: `public.uth_approved_documents`, `public.uth_document_passages`, `public.uth_vi_norm` from `20261217193000_student_assistant_restricted_rag.sql`.
- Produces:
  - Columns on `public.uth_document_passages`: `embedding extensions.vector`, `embedding_model text`, `embedded_at timestamptz`.
  - `SECURITY INVOKER` RPC `public.search_uth_regulation_passages(p_query text, p_limit integer default 5, p_query_embedding extensions.vector default null, p_embedding_model text default null)` (drops old 2-arg overload first so 2-arg callers resolve unambiguously via defaults).
  - `SECURITY DEFINER` (`service_role`-only) RPC `public.consume_student_assistant_embedding_quota(p_cap integer) returns boolean` backed by `public.student_assistant_embedding_daily_usage(usage_date date primary key, used_count integer not null)`.

- [ ] **Step 1: Write failing PGlite SQL tests in `supabase/tests/student_assistant_rag_sql.test.mjs`**
  - Load `vector` extension alongside `pg_trgm` from `PGLITE_ROOT` (`dist/vector/index.js`).
  - Add tests:
    - `hybrid_vector_retrieves_colloquial_query_with_zero_keyword_overlap`: insert an `APPROVED` passage with a 4-dim unit vector `[1,0,0,0]` (`embedding_model = 'VAI-Embedding-1B'`); query `"em ket tien chua kip dong ky nay"` (`hit_ratio = 0`) with `p_query_embedding = '[0.98,0.19,0,0]'` (`sem_sim > 0.58`) -> returns the passage; with `p_query_embedding = '[0,1,0,0]'` (`sem_sim = 0`) -> returns 0 rows.
    - `hybrid_vector_respects_rls_and_dimension_guard`: `DRAFT` / `WITHDRAWN` / `STAFF` passages with `[1,0,0,0]` remain invisible to `authenticated`; querying with mismatched 3-dim vector `[1,0,0]` does not throw SQL error and falls back cleanly to lexical FTS.
    - `embedding_daily_quota_enforces_cap_and_denies_authenticated`: `authenticated` cannot execute `consume_student_assistant_embedding_quota`; `service_role` gets `true` up to `p_cap = 2` and `false` on call 3.

- [ ] **Step 2: Run PGlite test to verify it fails**
  - Run: `node --test supabase/tests/student_assistant_rag_sql.test.mjs` (with `PGLITE_ROOT` pointed to extracted `@electric-sql/pglite`).
  - Expected: FAIL (`20261218020000_student_assistant_hybrid_vector_rag.sql` missing / RPC signature mismatch).

- [ ] **Step 3: Implement `supabase/migrations/20261218020000_student_assistant_hybrid_vector_rag.sql`**
  - Enable `vector` in `extensions`; `alter table public.uth_document_passages` adding `embedding`, `embedding_model`, `embedded_at`.
  - `drop function if exists public.search_uth_regulation_passages(text, integer);` and create the 4-arg `SECURITY INVOKER` function (`set search_path = ''`):
    - Compute `lex_score = hit_ratio * 2.0 + fts_rank + trgm_rank * 0.5` and `lex_pass = (hit_ratio >= 0.45 or (hit_ratio >= 0.30 and trgm_rank >= 0.35) or trgm_rank >= 0.50)`.
    - Compute `sem_sim` only when `p_query_embedding is not null and p.embedding is not null and (p_embedding_model is null or p.embedding_model = p_embedding_model) and extensions.vector_dims(p.embedding) = extensions.vector_dims(p_query_embedding)`: `(1.0 - (p.embedding operator(extensions.<=>) p_query_embedding))::real`, with `sem_pass = (sem_sim >= 0.58)`.
    - Filter `where lex_pass or sem_pass`; compute RRF-boosted `rank_score = ((case when lex_pass then lex_score else 0::real end) + (case when sem_pass then sem_sim * 1.6 else 0::real end) + (case when lex_pass then 30.0 / (60.0 + lex_ord) else 0::real end) + (case when sem_pass then 30.0 / (60.0 + sem_ord) else 0::real end))::real` so dual lexical+semantic hits outrank single-signal hits while staying compatible with `RELATIVE_RANK_CUTOFF = 0.72`.
  - Create RLS-locked table `public.student_assistant_embedding_daily_usage` and atomic `public.consume_student_assistant_embedding_quota(p_cap integer)` granted only to `service_role`.

- [ ] **Step 4: Update `supabase/tests/student_assistant_rag_corpus.test.mjs` to apply the new migration and verify all existing corpus regressions pass**
  - Run: `node --test supabase/tests/student_assistant_rag_sql.test.mjs supabase/tests/student_assistant_rag_corpus.test.mjs`
  - Expected: PASS (all existing + new hybrid vector/quota tests green).

- [ ] **Step 5: Commit Task 1**
  - Commit spec + plan + migration + SQL tests: `feat(rag): add pgvector hybrid RRF retrieval and daily embedding quota`

---

### Task 2: Viettel AI `VAI Embedding 1B` Client & Corpus Backfill Script

**Files:**
- Create: `supabase/functions/student-assistant/viettel.ts`
- Create: `scripts/backfill_uth_passage_embeddings.mjs`
- Create: `supabase/tests/student_assistant_viettel.test.mjs`

**Interfaces:**
- Produces in `viettel.ts`:
  - `export interface ViettelEmbeddingConfig { enabled: boolean; apiKey: string; endpointUrl: string; model: string; dailyCap: number; }`
  - `export interface EmbeddedQuery { vectorLiteral: string; model: string; dimensions: number; }`
  - `export type ViettelQueryEmbedder = (question: string, signal: AbortSignal) => Promise<EmbeddedQuery | null>;`
  - `export function readViettelEmbeddingConfig(getEnv: (key: string) => string | undefined): ViettelEmbeddingConfig` (defaults: `endpointUrl = "https://viettelai.vn/model-as-a-service/v1/embeddings"`, `model = "VAI-Embedding-1B"`, `dailyCap = 2000`, `enabled = getEnv("VIETTEL_AI_ENABLED") !== "false" && Boolean(apiKey)`).
  - `export function isAllowedViettelUrl(rawUrl: string): boolean` (`https:` only, host `viettelai.vn` or `*.viettelai.vn`, no credentials/custom port).
  - `export function formatPgVectorLiteral(values: readonly number[]): string | null` (`128 <= values.length <= 4096`, all finite numbers -> `"[0.123,-0.456,...]"`).
  - `export function createViettelQueryEmbedder(deps: { config: ViettelEmbeddingConfig; consumeQuota: (cap: number) => Promise<boolean>; fetcher?: typeof fetch; timeoutMs?: number }): ViettelQueryEmbedder` (default `timeoutMs = 1200`).

- [ ] **Step 1: Write failing unit tests in `supabase/tests/student_assistant_viettel.test.mjs`**
  - Test cases:
    - Rejects non-Viettel or HTTP URLs (SSRF prevention -> returns `null`, `0` fetch calls).
    - Skips fetch and returns `null` when question contains email, phone number, 8–12 digit MSSV, or bearer/API token (`hasSensitiveData`).
    - Skips fetch and returns `null` when `consumeQuota(2000)` returns `false` or throws.
    - Aborts cleanly at `1200ms` via child `AbortController` when upstream hangs, returning `null` while leaving parent `signal.aborted === false`.
    - Parses OpenAI-compatible `{ data: [{ embedding: [...] }] }` (`128..4096` floats) into `EmbeddedQuery` and rejects NaN/Infinity/oversized (`> 64 KB`) payloads.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `node --test supabase/tests/student_assistant_viettel.test.mjs`
  - Expected: FAIL (`ERR_MODULE_NOT_FOUND` for `viettel.ts`).

- [ ] **Step 3: Implement `viettel.ts` and `scripts/backfill_uth_passage_embeddings.mjs`**
  - Implement `viettel.ts` matching exact interfaces above (`Authorization: Bearer <apiKey>`, `Content-Type: application/json`, body `{ model, input: sanitizedQuestion }`).
  - Implement `scripts/backfill_uth_passage_embeddings.mjs` (reads `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, `VIETTEL_AI_API_KEY`, optional `VIETTEL_AI_EMBEDDING_URL` / `VIETTEL_AI_EMBEDDING_MODEL`; fetches rows from `uth_document_passages` where `embedding is null or embedding_model is distinct from model`; embeds `section + "\n" + search_keywords + "\n" + excerpt`; updates `embedding`, `embedding_model`, `embedded_at`; supports `--dry-run`).

- [ ] **Step 4: Run test to verify it passes**
  - Run: `node --test supabase/tests/student_assistant_viettel.test.mjs`
  - Expected: PASS.

- [ ] **Step 5: Commit Task 2**
  - Commit `viettel.ts`, `backfill_uth_passage_embeddings.mjs`, and `student_assistant_viettel.test.mjs`: `feat(assistant): add Viettel VAI Embedding 1B adapter and backfill script`

---

### Task 3: 1-Pass Groq Grounded Synthesis + Follow-Ups & Multi-Turn Context v2

**Files:**
- Modify: `supabase/functions/student-assistant/context.ts`
- Modify: `supabase/functions/student-assistant/provider.ts`
- Modify: `supabase/tests/student_assistant_context.test.mjs`
- Create: `supabase/tests/student_assistant_synthesis.test.mjs`

**Interfaces:**
- Produces in `context.ts`:
  - `export interface RegulationContextState { procedure: DocumentProcedureOrTopic; cohortScope: CohortScope; anchorQuery: string; citationIds: string[]; }`
  - `export type AssistantContext = { kind: "SEARCH"; intent: Intent } | { kind: "REGULATION"; regulation: RegulationContextState };`
  - `export async function issueRegulationContext(regulation: RegulationContextState, subject: string, sessionId: string | null, secret: string | undefined, now: number): Promise<string | undefined>` (returns `v2.<expiresAt>.<payload>.<sig>`, rejects PII in `anchorQuery`, `anchorQuery.length <= 160`, `citationIds.length in 1..3`).
  - `export async function verifyAssistantContext(token: unknown, subject: string, sessionId: string | null, secret: string | undefined, now: number): Promise<AssistantContext | null>` (accepts both `v1.` search tokens and `v2.` search/regulation tokens; keep existing `issueContext` / `verifyContext` working for search callers).
- Produces in `provider.ts`:
  - `export interface SynthesisEvidenceItem { id: string; label: string; detail: string; cohortScope?: "ALL_ACTIVE" | "K2021_K2025" | "K2026_PLUS"; }`
  - `export interface GroundedSynthesisRequest { locale: "vi" | "en"; question: string; priorAnchor?: string; topic: string; evidence: readonly SynthesisEvidenceItem[]; }`
  - `export interface ValidatedSynthesis { aiSummary: string | null; followUps: string[]; usedGroq: boolean; degraded: boolean; }`
  - `export type GroundedAnswerSynthesizer = (input: GroundedSynthesisRequest, signal: AbortSignal, requestContext: ProviderRequestContext) => Promise<unknown>;`
  - `export function createGroundedAnswerSynthesizer(deps: ProviderDependencies): GroundedAnswerSynthesizer` (`1800ms` child timeout, `max_completion_tokens: 384`, strict JSON schema `{ decision, answerSummary, citedIds, followUps }`).
  - `export function validateGroundedSynthesis(raw: unknown, evidence: readonly SynthesisEvidenceItem[], isBlockedOrOutOfScope: (q: string) => boolean): { aiSummary: string | null; followUps: string[] }`
  - `export function buildDeterministicFollowUps(params: { locale: "vi" | "en"; topic: string; procedure?: string; citationIds?: readonly string[]; hasPriceFilter?: boolean; hasCampusFilter?: boolean }): string[]` (returns 2–3 safe localized follow-up prompts `<= 90` chars).
  - Add `standingAttestation?: boolean` to `ProviderConfig` so standing production configs are not killed by `MAX_VERIFICATION_AGE_MS` (`24h`), while legacy non-standing configs preserve existing 24h attestation tests.

- [ ] **Step 1: Write failing tests in `student_assistant_context.test.mjs` and `student_assistant_synthesis.test.mjs`**
  - In `student_assistant_context.test.mjs`: verify `issueRegulationContext` + `verifyAssistantContext` round-trip, PII rejection in `anchorQuery`, `sub`/`session_id` tampering rejection, 5-minute TTL expiry, and backward compatibility with `v1.` tokens.
  - In `student_assistant_synthesis.test.mjs`:
    - Valid Groq JSON `{ decision: "ANSWER", answerSummary: "...", citedIds: ["uth-aca-001"], followUps: ["..."] }` passes `validateGroundedSynthesis`.
    - Hallucinated `citedIds` (`["unknown-id"]`), empty `citedIds`, `decision: "INSUFFICIENT_EVIDENCE"`, HTML/URL/email/phone in `answerSummary`, or `K2026` claim on `K2021_K2025`-only evidence drops `aiSummary` (`null`).
    - Any follow-up matching `isBlockedOrOutOfScope` or exceeding `90` chars is stripped; `buildDeterministicFollowUps` supplies 2–3 valid prompts per topic/procedure (`vi` and `en`).
    - `createGroundedAnswerSynthesizer` enforces `1800ms` child timeout without aborting parent signal and reserves atomic quota once (`finish(..., "failure")` on timeout).

- [ ] **Step 2: Run tests to verify they fail**
  - Run: `node --test supabase/tests/student_assistant_context.test.mjs supabase/tests/student_assistant_synthesis.test.mjs`
  - Expected: FAIL (missing exports / functions).

- [ ] **Step 3: Implement `context.ts` v2 and `provider.ts` synthesis + deterministic follow-ups**
  - Implement `issueRegulationContext` & `verifyAssistantContext` in `context.ts`.
  - Implement `createGroundedAnswerSynthesizer`, `validateGroundedSynthesis`, `buildDeterministicFollowUps`, and `standingAttestation` support in `provider.ts`.

- [ ] **Step 4: Run tests to verify they pass**
  - Run: `node --test supabase/tests/student_assistant_context.test.mjs supabase/tests/student_assistant_synthesis.test.mjs`
  - Expected: PASS.

- [ ] **Step 5: Commit Task 3**
  - Commit `context.ts`, `provider.ts`, and tests: `feat(assistant): add 1-pass Groq grounded synthesis and v2 regulation context`

---

### Task 4: Edge Handler, Entrypoint `server.ts`, Backward-Compat Gate (`?aiAnswer=1`) & Spec Update

**Files:**
- Modify: `supabase/functions/student-assistant/documents.ts`
- Modify: `supabase/functions/student-assistant/handler.ts`
- Modify: `supabase/functions/student-assistant/index.ts`
- Create: `supabase/functions/student-assistant/server.ts`
- Modify: `docs/AI_STUDENT_SEARCH_PLAN.md`
- Modify: `supabase/functions/student-assistant/DEPLOYMENT.md`
- Modify: `supabase/tests/student_assistant_handler.test.mjs`
- Modify: `supabase/tests/student_assistant_documents.test.mjs`
- Modify: `supabase/tests/student_assistant_edge_test.ts`

**Interfaces:**
- Consumes Tasks 1–3 (`createViettelQueryEmbedder`, `issueRegulationContext`, `verifyAssistantContext`, `createGroundedAnswerSynthesizer`, `validateGroundedSynthesis`, `buildDeterministicFollowUps`).
- Produces:
  - `HandlerOptions.synthesizeAnswer?: GroundedAnswerSynthesizer` in `handler.ts`.
  - `DocumentAnswer` in `documents.ts` includes optional metadata `{ primaryProcedure?: DocumentProcedureOrTopic; effectiveCohortScope?: CohortScope }` (internal only, stripped before JSON serialization) to seed `RegulationContextState`.
  - `answerRegulationQuestion(rawQuestion, documents, now, signal, regulationContext?)` resolves follow-up queries using `regulationContext` (explicit cohort in `rawQuestion` always overrides `regulationContext.cohortScope` before `Cohort Guard` `TC211`).
  - Wire response fields `aiSummary?: string` and `followUps?: string[]` + regulation `context?: string` emitted **only** when `acceptsAiAnswer` (`url.searchParams.get("aiAnswer") === "1"` or `body.aiAnswer === true`).
  - Standing `PilotRuntimeConfig.standingGroq` (or widened `quotaCap: number` default `1000` + `standingAttestation?: true`) in `index.ts` and committed `supabase/functions/student-assistant/server.ts`.

- [ ] **Step 1: Write failing handler, document & edge entrypoint tests**
  - In `student_assistant_handler.test.mjs`:
    - Legacy client (no `aiAnswer=1`) asking regulation or housing query: `aiSummary` is `undefined`, `followUps` is `undefined`, and regulation `context` is `undefined` even when synthesizer is configured.
    - Upgraded client (`?documentCitations=1&smartClarify=1&aiAnswer=1`, `groqConsent: true`) on `UTH_REGULATION` `EXACT_MATCH`: returns `aiSummary`, `followUps`, `usedGroq: true`, and `v2.` `context`.
    - Follow-up turn with `v2.` `RegulationContext`: *"Hồ sơ cần giấy tờ gì?"* or *"Thế còn học phần tự chọn?"* stays in `UTH_REGULATION`; follow-up *"Thế còn khóa K2026 thì sao?"* against `K2021_K2025`-only corpus fails closed with `REGULATION_INSUFFICIENT_EVIDENCE` and `0` synthesizer calls.
    - Poor-network fallback (synthesizer times out / rejects) or `groqConsent: false`: returns verified citations/items + `buildDeterministicFollowUps`, `aiSummary` absent, `usedGroq: false`, HTTP `200`.
    - Single-Groq-call invariant: when `extractGroundedIntent` already ran (`usedGroq === true`), `synthesizeAnswer` is NOT called and `followUps` uses `buildDeterministicFollowUps`.

- [ ] **Step 2: Run tests to verify they fail**
  - Run: `node --test supabase/tests/student_assistant_handler.test.mjs supabase/tests/student_assistant_documents.test.mjs`
  - Expected: FAIL.

- [ ] **Step 3: Implement `documents.ts`, `handler.ts`, `index.ts`, `server.ts`, and update docs**
  - Update `documents.ts` for `regulationContext`-aware retrieval & cohort override while preserving all `TC211`/`TC212` guards.
  - Update `handler.ts` to accept optional `aiAnswer?: boolean` / `?aiAnswer=1`, verify `v1`/`v2` context via `verifyAssistantContext`, invoke `synthesizeAnswer` (at most 1 Groq call per request), validate via `validateGroundedSynthesis`, fall back to `buildDeterministicFollowUps`, and strip new fields when `!acceptsAiAnswer`.
  - Update `index.ts` to wire `createViettelQueryEmbedder` (calling `consume_student_assistant_embedding_quota` via `context.supabaseAdmin.rpc` and passing `p_query_embedding`, `p_embedding_model` to `search_uth_regulation_passages`, falling back to 2-arg/null embedding if embedding is `null`) + `createGroundedAnswerSynthesizer`, and support standing production Groq config (`quotaCap: 1000`, `AI_FREE_QUOTA_CAP` env override).
  - Create `supabase/functions/student-assistant/server.ts` matching production `bvxilfcctwmgmrwrncvd` with standing config.
  - Update `docs/AI_STUDENT_SEARCH_PLAN.md` and `supabase/functions/student-assistant/DEPLOYMENT.md`.

- [ ] **Step 4: Run full Supabase Node + PGlite test suite**
  - Run: `node --test supabase/tests/student_assistant_*.test.mjs`
  - Expected: PASS (100% of existing + new tests pass).

- [ ] **Step 5: Commit Task 4**
  - Commit Edge handler, entrypoint, docs, and tests: `feat(edge): wire hybrid Viettel RAG, 1-pass Groq synthesis, and aiAnswer contract`

---

### Task 5: Android Wire Contract (`&aiAnswer=1`), Domain Models & Firebase Remote Config (`student_assistant_ai_enabled`)

**Files:**
- Modify: `app/src/main/java/com/giathinh/uthconnect/AppAvailability.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/RemoteConfigGateCoordinator.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/MainActivity.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/presentation/navigation/UthApp.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/domain/model/StudentAssistant.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/data/repository/SupabaseRestClient.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/data/repository/StudentAssistantWireModels.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/data/repository/StudentAssistantWireMapping.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/data/repository/StudentAssistantCitationMapping.kt`
- Modify: `app/src/test/java/com/giathinh/uthconnect/RemoteConfigGateCoordinatorTest.kt`
- Modify: `app/src/test/java/com/giathinh/uthconnect/data/repository/StudentAssistantResponseParserTest.kt`

**Interfaces:**
- Produces:
  - `SavedGate.studentAssistantAiEnabled: Boolean = true` persisted under key `"student_assistant_ai_enabled"` in `AppAvailability.kt` (`resolveGate` preserves remote value on fetch success and saved value on offline fallback).
  - `RemoteGateValues.studentAssistantAiEnabled: Boolean = true` (reads `"student_assistant_ai_enabled"`, default `true`) and `RemoteGateUiState.studentAssistantAiEnabled: Boolean = true` in `RemoteConfigGateCoordinator.kt`.
  - `UthApp(..., studentAssistantEnabled: Boolean = false, studentAssistantAiEnabled: Boolean = true, ...)` in `UthApp.kt` forwarding to `studentAssistantScreen(navController, studentAssistantEnabled, studentAssistantAiEnabled)`.
  - `SupabaseRestClient.studentAssistant` calls `"/functions/v1/student-assistant?documentCitations=1&smartClarify=1&aiAnswer=1"`.
  - `WireResponse` & `StudentAssistantResponse` add `val aiSummary: String? = null` (`<= 360` chars, validated against HTML/URL/email/phone) and `val followUps: List<String> = emptyList()` (`<= 3` distinct non-blank items, each `<= 90` chars, validated against HTML/URL/email/phone).
  - `StudentAssistantCitationMapping.isSingleTopicRegulationMatch` allows `context != null` (still requiring `context == null` on multi-part `SEARCH_MIXED_RESULTS`).

- [ ] **Step 1: Write failing unit tests in `RemoteConfigGateCoordinatorTest.kt` and `StudentAssistantResponseParserTest.kt`**
  - `RemoteConfigGateCoordinatorTest`: defaults `studentAssistantAiEnabled` to `true`; realtime activation flipping `student_assistant_ai_enabled = false` updates `state.value.studentAssistantAiEnabled` to `false` and persists in `SavedGate`; failed fetch retains persisted `false`.
  - `StudentAssistantResponseParserTest`: parses `aiSummary`, `followUps`, and `v2.` `context` on `UTH_REGULATION` `EXACT_MATCH`; rejects `aiSummary > 360` chars, `aiSummary` containing `https://` or phone number, `followUps.size > 3`, or duplicate `followUps`; rejects non-null `aiSummary` when `status` is `BLOCKED` / `INSUFFICIENT_EVIDENCE` / `NO_MATCH`.

- [ ] **Step 2: Run unit tests to verify they fail**
  - Run: `./gradlew :app:testDebugUnitTest --tests "com.giathinh.uthconnect.RemoteConfigGateCoordinatorTest" --tests "com.giathinh.uthconnect.data.repository.StudentAssistantResponseParserTest"`
  - Expected: FAIL (compilation / missing properties).

- [ ] **Step 3: Implement Remote Config flag, `&aiAnswer=1` endpoint URL, and wire/domain mapping**
  - Update `AppAvailability.kt`, `RemoteConfigGateCoordinator.kt`, `MainActivity.kt`, `UthApp.kt`, `StudentAssistant.kt`, `SupabaseRestClient.kt`, `StudentAssistantWireModels.kt`, `StudentAssistantWireMapping.kt`, and `StudentAssistantCitationMapping.kt` (temporarily give `studentAssistantScreen` default `aiEnabled: Boolean = true` so navigation compiles cleanly before Task 6).

- [ ] **Step 4: Run unit tests to verify they pass**
  - Run: `./gradlew :app:testDebugUnitTest --tests "com.giathinh.uthconnect.RemoteConfigGateCoordinatorTest" --tests "com.giathinh.uthconnect.data.repository.StudentAssistantResponseParserTest"`
  - Expected: PASS.

- [ ] **Step 5: Commit Task 5**
  - Commit Android data/domain/RemoteConfig changes and tests: `feat(android): add student_assistant_ai_enabled Remote Config and aiAnswer wire parser`

---

### Task 6: Android UTH Buddy UI Upgrade (Remove Groq Checkbox, Render `aiSummary` & `followUps`) & Full Gate Verification

**Files:**
- Modify: `app/src/main/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantDestination.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantRoute.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantContract.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantViewModel.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantSmartPrompts.kt`
- Modify: `app/src/main/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/res/values-en/strings.xml`
- Modify: `app/src/test/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantViewModelTest.kt`
- Modify: `app/src/test/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantResultSummaryTest.kt`
- Modify: `app/src/androidTest/java/com/giathinh/uthconnect/presentation/studentassistant/StudentAssistantScreenUiTest.kt`

**Interfaces:**
- Consumes Task 5 (`studentAssistantAiEnabled`, `StudentAssistantResponse.aiSummary`, `StudentAssistantResponse.followUps`).
- Produces:
  - `StudentAssistantUiState(groqConsent: Boolean = true, ...)` and `StudentAssistantAction.RemoteAiEnabledChanged(val isEnabled: Boolean)` (replaces user-toggled checkbox; `StudentAssistantViewModel.clear()` preserves current `remoteAiEnabled`; `isValidContext` accepts both `v1.` and `v2.` prefixes).
  - `StudentAssistantRoute(..., aiEnabled: Boolean = true)` syncs `aiEnabled` into `viewModel.onAction(StudentAssistantAction.RemoteAiEnabledChanged(aiEnabled))` via `LaunchedEffect(aiEnabled)`.
  - `AssistantRefinementSpec.SuggestedFollowUp(val question: String)` in `StudentAssistantSmartPrompts.kt` (`clearContext = false`); `StudentAssistantResponse.refinementSpecs()` prioritizes `followUps.map(AssistantRefinementSpec::SuggestedFollowUp)` when non-empty, falling back to existing clarification / no-match specs.
  - `StudentAssistantScreen.kt`: removes the `Checkbox` row from `AssistantComposerBar`, renders `AssistantAiSummaryCard(summary = aiSummary)` (`testTag("student_assistant_ai_summary")`) inside `AssistantResponseSection` directly above `topCitations` / result cards, and updates `student_assistant_privacy` copy in `values/strings.xml` and `values-en/strings.xml`.

- [ ] **Step 1: Write failing ViewModel, Prompt & UI tests**
  - `StudentAssistantViewModelTest`: default `groqConsent` is `true`; `RemoteAiEnabledChanged(false)` sends `groqConsent = false` and survives `StudentAssistantAction.Clear` and session refresh; `v2.` context token from `UTH_REGULATION` response activates `hasActiveContext = true` and is forwarded on the next `SelectFollowUp` turn.
  - `StudentAssistantResultSummaryTest`: `response.copy(followUps = listOf("Hồ sơ xin gia hạn?"))` produces `SuggestedFollowUp("Hồ sơ xin gia hạn?")` with `clearContext = false`.
  - `StudentAssistantScreenUiTest`: replace `groqConsentIsAnExplicitToggle` with tests asserting `student_assistant_groq_consent` node is absent, `student_assistant_ai_summary` renders `aiSummary` text above citations, and tapping a `followUps` chip dispatches `SelectFollowUp(prompt, clearContext = false)`.

- [ ] **Step 2: Run unit tests to verify they fail**
  - Run: `./gradlew :app:testDebugUnitTest --tests "com.giathinh.uthconnect.presentation.studentassistant.*"`
  - Expected: FAIL.

- [ ] **Step 3: Implement Presentation, Compose UI, and localized strings (`vi` / `en`)**
  - Update `StudentAssistantDestination.kt`, `StudentAssistantRoute.kt`, `StudentAssistantContract.kt`, `StudentAssistantViewModel.kt`, `StudentAssistantSmartPrompts.kt`, `StudentAssistantScreen.kt`, `values/strings.xml`, and `values-en/strings.xml` using only existing `UthDimens` and `MaterialTheme.colorScheme` tokens.

- [ ] **Step 4: Run all required project verification gates**
  - Run: `./gradlew detekt spotlessCheck`
  - Run: `./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`
  - Run: `node --test supabase/tests/student_assistant_*.test.mjs`
  - Expected: ALL PASS (`BUILD SUCCESSFUL`, 0 Detekt/Spotless issues, 100% unit & Edge tests green).

- [ ] **Step 5: Commit Task 6**
  - Commit Android UI, strings, and tests: `feat(assistant-ui): render grounded AI summary, follow-up chips, and Remote Config toggle`
