# Student Assistant isolated staging checks

This harness has two modes. Offline tests and the default probe perform no network or database I/O. `--execute` is a separate, guarded operation for a disposable Supabase staging project; it has not been run here.

## Quickstart staging Groq MVP (tiếng Việt)

Chỉ chuẩn bị trên Supabase project staging riêng, có chủ sở hữu phê duyệt; giữ `ASSISTANT_ENABLED=false` và `AI_ENABLED=false` cho đến khi migration, RLS, tài khoản thử, quota và privacy review đều đạt. Tìm kiếm xác định vẫn hoạt động khi `AI_ENABLED=false`; `ASSISTANT_ENABLED=false` tắt toàn bộ endpoint.

Prerequisite: áp dụng migration quota cho staging và triển khai Edge Function từ nguồn đã review trước đợt nghiệm thu riêng. Edge runtime phải có `SUPABASE_PUBLIC_URL` hoặc `SUPABASE_URL`, cùng cấu hình xác thực server-side `SUPABASE_JWKS`, `SUPABASE_PUBLISHABLE_KEYS`, `SUPABASE_SECRET_KEYS`; `ASSISTANT_CONTEXT_SECRET` phải là secret ngẫu nhiên chỉ ở server. Không đưa secret vào Android, web client, log, ticket hoặc file này. Database phải giữ RLS và các bảng quota chỉ cho service role/RPC theo migration.

Chỉ bật AI cho MVP Groq khi toàn bộ attestation đã được người phụ trách xác minh. Tên biến server chính xác theo `readProviderConfig`: `AI_ENABLED`, `AI_PROVIDER`, `AI_MODEL`, `GROQ_API_KEY`, `AI_FREE_ONLY`, `AI_MAX_PAID_COST`, `AI_AUTO_FAILOVER`, `AI_FREE_ONLY_ATTESTED`, `AI_NO_OVERAGE_ATTESTED`, `AI_PRIVACY_APPROVED`, `AI_ATTESTATION_EXPIRES_AT`, `AI_FREE_QUOTA_CAP`, `AI_FREE_QUOTA_VERIFIED_AT`. Cấu hình được chấp nhận phải là `AI_PROVIDER=groq`, `AI_MODEL=openai/gpt-oss-20b`, free-only/attestations/privacy đều bật, `AI_MAX_PAID_COST=0`, `AI_AUTO_FAILOVER=false`; `AI_ATTESTATION_EXPIRES_AT` còn hạn, `AI_FREE_QUOTA_CAP` là số nguyên dương và `AI_FREE_QUOTA_VERIFIED_AT` ở quá khứ nhưng không quá 24 giờ. `GROQ_API_KEY` chỉ nhập ở secret store của Edge Function; không ghi giá trị ở runbook hoặc đầu ra kiểm thử.

OpenAI GPT chỉ được cấu hình làm phương án dự phòng thủ công sau khi có phê duyệt riêng về miễn phí, quyền riêng tư và môi trường; không bật chuyển đổi nhà cung cấp tự động.

Sau khi staging đã được duyệt riêng, xác minh trước quota/RLS/Auth và telemetry; bật `AI_ENABLED=true` khi attestation còn hiệu lực, rồi bật `ASSISTANT_ENABLED=true` để nghiệm thu end-to-end. Rollback AI bằng `AI_ENABLED=false` để quay về tìm kiếm xác định; đặt `ASSISTANT_ENABLED=false` để đóng toàn endpoint. Không dùng flag Android để vượt qua cờ server.

## Offline proof

Set `PGLITE_ROOT` to the cached `@electric-sql/pglite` package, then run from the repository root:

```powershell
$env:PGLITE_ROOT = '<cached @electric-sql/pglite package directory>'
node --test supabase/tests/student_assistant_staging/offline_harness.test.mjs
node supabase/tests/student_assistant_staging/staging_probe.mjs
```

The offline suite invokes the real handler with synthetic identities, public rows, a mock keyword provider, and a read-only Supabase client. It compares before/after fixture snapshots, filters stale states, checks request timing, and runs concurrent quota reservations against PGlite loaded with the existing migration. It rejects remote targets and generic Supabase/database/provider credentials.

PGlite can report an `EXPLAIN` plan and confirm the quota indexes exist, but its local plan selected a sequential scan for the cleanup predicate even with sequential scans disabled. Use the staging database's `EXPLAIN (ANALYZE, BUFFERS)` with representative row counts for index and latency evidence.

## Guarded staging execution

Run only after the project owner has approved a separate, disposable staging project and seeded it with public test fixtures. Never provide production project refs or credentials. The runner requires all of these environment variables:

- `STUDENT_ASSISTANT_STAGING_CONFIRM=I_AUTHORIZE_ISOLATED_STAGING_ONLY`
- `STUDENT_ASSISTANT_STAGING_PROJECT_REF` and `STUDENT_ASSISTANT_PRODUCTION_PROJECT_REF` (different refs)
- `STUDENT_ASSISTANT_STAGING_DATABASE_URL` with host exactly `db.<staging-ref>.supabase.co`
- `STUDENT_ASSISTANT_STAGING_FUNCTION_URL` with host `<staging-ref>.supabase.co` and path `/functions/v1/student-assistant`
- `STUDENT_ASSISTANT_STAGING_ANON_KEY`
- `STUDENT_ASSISTANT_TEST_USER_A_TOKEN`, `STUDENT_ASSISTANT_TEST_USER_B_TOKEN`, and `STUDENT_ASSISTANT_TEST_REVOKED_TOKEN`
- UUIDs for `STUDENT_ASSISTANT_TEST_USER_A_ID`, `STUDENT_ASSISTANT_TEST_USER_B_ID`, `STUDENT_ASSISTANT_TEST_REVOKED_USER_ID`, `STUDENT_ASSISTANT_TEST_PUBLIC_ROOM_ID`, `STUDENT_ASSISTANT_TEST_SOLD_BOOK_ID`, `STUDENT_ASSISTANT_TEST_AVAILABLE_BOOK_ID`, `STUDENT_ASSISTANT_TEST_FULL_ROOM_ID`, `STUDENT_ASSISTANT_TEST_PUBLIC_EVENT_ID`, and `STUDENT_ASSISTANT_TEST_CANCELLED_EVENT_ID`

The runner decodes each JWT payload locally and checks that the A/B/revoked tokens name their matching, distinct synthetic users with authenticated audience; the revoked token must still be unexpired and must have been valid before it was revoked in the isolated project. This local decode does not validate signatures; Supabase Edge Auth performs that check. The staged listing IDs must identify one public room, one available book, one public event, and fixtures already set to `SOLD`, zero available room slots, and `CANCELLED`. Positive fixtures are required so an empty or denied response cannot pass the stale-listing checks. The runner does not create, update, or delete business rows. It checks two user sessions, direct profile RLS isolation, a cross-account private-info request, the revoked token, positive and stale listing IDs, hashed before/after business-table snapshots, per-request timeout bounds, and a two-process `psql` quota race. Search prompts are deterministic and must not invoke a model.

Run with `node supabase/tests/student_assistant_staging/staging_probe.mjs --execute`. The quota race intentionally consumes one shared daily quota reservation; it marks it `exhausted` to release the pending actor slot, but does not refund the count. The database day is UTC, matching the quota function's `clock_timestamp() AT TIME ZONE 'UTC'` calculation. Use a disposable project and account for this one-count increase before each run. The script uses two independent `psql` processes and a fresh allow-listed process environment, so inherited `PGHOSTADDR` or other `PG*` variables cannot redirect the connection. It never prints tokens, passwords, URLs, request bodies, or row data. It fails closed if staging and production refs match, endpoint hosts do not match the staging ref, or generic production-style credential variables are set.

The probe reports p95/max for its short request sample and enforces the handler's 8-second timeout bound. This sample is not a sustained latency SLO. To establish p95 evidence, start with isolated accounts whose per-user limiter has reset, run a 5-minute window with no more than 8 deterministic requests per minute per account, and record all response times. Compute p95 over the full window and compare it with the product's approved SLO; do not treat the handler timeout as the SLO target.

## Operational evidence not produced by the harness

Capture separately during the approved staging session:

- Supabase Edge logs contain no raw question, provider response, token, or business-row content; verify threshold/latency/fallback alerts reach their owners.
- Android Crashlytics contains no question text, profile data, listing details, session token, or provider response.
- Retention policy removes operational quota records after the documented window; verify cleanup behavior in the staged database.
- Incident drill: disable the assistant/provider, confirm deterministic search still works, preserve approved audit evidence, and follow credential rotation and notification steps.
- Record the staging project ref, test-account identities, UTC timestamp, exact commands, request latency samples, snapshot comparison, and any failed check without recording credential values or user data.

Offline harness results are not evidence of production readiness, live RLS policy correctness, Auth revocation behavior, deployed observability, or real PostgreSQL concurrency. The guarded staging run is still required for those claims.

### Separate deterministic conversation holdouts

After full baseline probe and after both synthetic users' rate limiter window has reset, seed the designated approved 2026–27 K2023 standard tuition fixture (400000 VND/credit; no later matching published schedule). With the same strict isolated-stage configuration and explicit authorization, execute:

    node supabase/tests/student_assistant_staging/staging_probe.mjs --execute-holdout

Ten cases exercise actual Auth → Edge → Postgres, multi-turn tuition amount and unsupported term/language correction, cross-account context denial, and housing filter removal/negation. It makes no model/embedding calls, uses no real student details, and logs only case identifiers, outcome and duration. The separate command does not run the quota-race write. It still consumes normal synthetic-user request limits, so run baseline and holdouts in different windows. Dry-run remains network-free. UI/device and provider acceptance remain distinct.
