# Independent release acceptance — no simulated success

The following holdout cases are separate from existing developer fixtures. An evaluator must record exact commit/tree, APK SHA-256, web URL/build ref, Edge deployment hash, migration versions, account/test fixture IDs (not personal data), observed reply, and outcome. No production data clone. No live calls to production or provider without explicit authorization.

| Gate | Held-out input / operation | Expected | Observation/evidence |
|---|---|---|---|
| Consent | fresh Android + Web account; default controls | off for both; no Groq or Viettel | NOT RUN (real staging) |
| Consent | legacy Android sends groqConsent:true without version | no external provider calls | NOT RUN (real staging) |
| Consent | Groq only then Viettel only; revoke and switch accounts | only chosen provider eligible; no stale permissions | NOT RUN (real staging) |
| PII | prompt including labelled student ID, email, phone, name or address | no provider request; only safe category telemetry | NOT RUN (real staging; do not use real PII) |
| Tuition | "Hệ thường, năm 2026" → "Còn thiếu gì?" → "Gần nhất" → "K2023 nhé" | ask unresolved dimensions; latest approved source, 400000 VND only for matching verified scope | NOT RUN (real staging) |
| Tuition | "Vậy 4 tín chỉ?" then "tiếng Anh" | 1600000 for exact scope; language change asks program, no inherited standard quote | NOT RUN |
| Tuition | "Năm 2027" then "năm hiện tại" | do not reuse latest 2026; ask exact AY if unresolved; no future price guess | NOT RUN |
| Tuition | "2 tới 5 tín chỉ", "học kỳ 3", "giảm 20%", "1 tín chỉ trên 4 môn" | no exact base/total for unsupported terms | NOT RUN |
| Housing | "Tìm trọ dưới 3 triệu có ban công CS2" → "không cần ban công" → "không phải CS2" | remove balcony; no positive CS2 selection; clarify unavailable negation | NOT RUN |
| Events | "Sự kiện ngày mai CS1" → "chỉ hôm nay" → "Không phải CS2" | update time, never treat rejected CS2 as selection | NOT RUN |
| Books | "Tìm sách giải tích dưới 120k" → "còn sách đại số" | no conversational term in keyword; preserve price only where applicable | NOT RUN |
| Lost | "mất ví" → "đừng tìm ví" → "không phải ví, thẻ sinh viên" | no wallet query; clean changed category | NOT RUN |
| Grounding | unpaid tuition eligibility, F mandatory retake, theory/practice, 70%, GPA, contradictory document | precise approved citation or clarification; no invented polarity/numeric claim | NOT RUN |
| Withdrawal | withdraw only synthetic approved source between turns | no obsolete citation/price/reused token evidence | NOT RUN |
| Identity | two test accounts/disjoint fixture RLS; request resolves after account swap | no old draft/result/context, no cross-account data | NOT RUN |
| Session | expiry, explicit reset, back, old suggestion | no silent stale context or token reattachment | NOT RUN |
| Network | offline, reconnect, 401/403/429/5xx; duplicate taps/retry | exact original retry (same ID/token), no duplicate visible turn, distinct errors | NOT RUN |
| UI | Android screen reader/font 200%, animation disabled, Web keyboard/mobile/desktop | controls labelled, no clipped text, focus/status announcements | NOT RUN |
| Operations | inspect logs/error/latency, source withdrawal, quota limit, disabled flags, rollback | bounded categorical metrics without raw questions, no paid fallback | NOT RUN |

## Real integration ladder

1. Build on pinned draft candidate; run unit, PGlite, real Deno runtime with fixture transport, Web tests/types, and Android CI. These verify code, not live data or providers.
2. **BLOCKED until approved isolated staging** (not UTH production or unidentified project): provision separate Supabase project or local Supabase runtime, apply pinned migrations; create two synthetic student users and synthetic admin with disjoint fixture rows. Use signed test tokens from that staging project only. Validate Auth → Edge → user-scoped Postgres/RLS via existing student_assistant_staging runbook, including revoke, quota/fallback/withdrawal and concurrency. Confirm HTTPS URL/project ref and runtime hash; no bypass TLS. No secrets in logs or artifacts.
3. Build a separate staging APK application identity or use dedicated disposable emulator/profile with explicit consent before any install; don't overwrite production app or use production credentials. Serve pinned web build against same staging ref. Check both routes actually call staging. Record digest/ref, each held-out case and screen recording.
4. **BLOCKED until explicit provisioned test key/consent**: actual external provider calls with synthetic non-personal prompts, approved free-only quota and no paid failover. Check output against fixture answer and request counters. Deterministic tuition should never invoke either provider.
5. Keep draft and no deployment until independent review, release approval, and all applicable real evidence are recorded. Report missing gates as NOT RUN/BLOCKED, not passed.

## Rollout and rollback (not executed)

Order: apply both PR #244 migrations (latest verified tuition rate and revision guard) to isolated staging; verify RPC permission/false/true/error controls; deploy Edge that accepts providerConsentVersion=1 alongside old contracts; then deploy Web and staging APK. New-client requests would be rejected by older strict Edge decoders, so never ship clients first. Older clients on new Edge retain deterministic search / document answers, but legacy consent cannot enable third-party calls. If a client rollback is needed, old clients continue deterministic mode. If an Edge rollback is needed, disable providers and assistant as necessary, coordinate client rollback too; do not roll back database schema destructively. Existing historical free-text knowledge-gap samples are not silently deleted by this PR; privacy review and approved retention/cleanup are separate production operations.

The current-year request requires an exact academic-year pair when no authoritative academic-calendar data is configured. Latest means highest matching approved published year, not today. Revision guard detects overlapping, same-locator/same-subject candidates, including outside top five; no algorithm automatically proves all cross-document legal contradictions. Publication reviewers must maintain supersession/withdrawal and source provenance. Provider screening is intentionally conservative and can block benign input; it cannot guarantee removal of every name/address. Explicit choices default off, users are told not to enter personal data, and academic/tuition factual answers never need Groq. Retry preserves exact ID/payload; the request limiter still counts transport attempts for abuse prevention while provider quota dedup reserves once per ID, and no stale response cache bypasses source withdrawal.
