# UTH Connect — Production Cache Architecture Master Plan

- **Baseline Commit:** `origin/main` @ `c456af7e` (*PR #223: fix(web-admin): persist Gemini briefing and triage cache across tab switches*)
- **Target Database:** Supabase PostgreSQL 17 (`bvxilfcctwmgmrwrncvd`, `eu-central-1`)
- **Pilot Scope:** Book Marketplace (`public.book_listings`) + Security Remediation for Web Admin & Session Caches (`#223`)
- **Installed Stack Versions (Verified):**
  - **Android (`gradle/libs.versions.toml`):** Kotlin `2.4.21`, Compose BOM `2026.09.00`, Material3 `1.5.0`, Hilt `2.60.1`, Ktor `3.6.1`, `supabase-kt` `3.8.0` (`realtime-kt`), DataStore Preferences `1.3.0`, WorkManager `2.12.0`, `kotlinx-serialization-json` `1.13.0`. *(Note: `androidx.room` is NOT installed.)*
  - **Web (`web/package.json`):** Next.js `^14.2.24` (installed `14.2.35`), React `^18.3.1`, `@tanstack/react-query` `^4.36.1` (`@tanstack/query-core@4.44.0`), `@refinedev/core` `^4.58.0`, `@refinedev/supabase` `^5.9.8`, `@supabase/supabase-js` `^2.49.1`, `@supabase/ssr` `^0.5.2`, TypeScript `^5.7.3`.

---

## 1. Objectives & Architectural Principles

1. **Zero Cross-Account & Cross-Role Data Leaks:** Privileged admin data must never be stored in `localStorage` or shared unkeyed caches; every cache entry is scoped by `{ generation, userId, authScope }` and invalidated synchronously on logout, account switch, session expiry (`401`), permission revocation (`403` / role downgrade), or cross-tab sign-out.
2. **Surgical Updates Without Full-Table Reloads:** After a successful mutation, use the authoritative representation returned by PostgREST (`Prefer: return=representation` / `.select(...)`) to patch matching cached records by stable `id`. Never mutate caches optimistically with unconfirmed writes or client clocks.
3. **Consistency Over Blind Patching:** When a mutation alters membership, visibility, ordering, or page boundaries (e.g., `price_vnd`, `status`, `is_hidden`, `deal_type`, `DELETE`), invalidate/reload only the affected active query or paginated slice rather than guessing client-side list positions.
4. **AI Summaries Are Set-Dependent:** Row-level tables update by `id`; aggregate KPIs and AI executive briefings (`AdminBriefingCard`) depend on the whole dataset and must be marked **stale** via input digest rather than row-patched.
5. **No Premature Complexity:** Avoid introducing Room or PostgreSQL delta-sync triggers/tombstones until justified by verified product requirements and feasibility review (`P06`).

---

## 2. Phase Dependency Graph

```text
P01 (Security & Session Isolation — Independent Security PR)
 ├──► P02 (Android Book Marketplace Pilot: Id-Keyed Cache, Mutation Reconciliation, Keyset Pagination)
 │     └──► P04 (Cross-Platform Pagination & Filter Boundary Consistency)
 └──► P03 (Web Book Marketplace Pilot: TanStack Query v4, Server Pagination, Mutation/Invalidation Parity)
       └──► P04 (Cross-Platform Pagination & Filter Boundary Consistency)
             └──► P05 (500-Listing Benchmark & Performance Verification)
                   └──► P06 (PostgreSQL Delta Sync, Tombstones & Realtime Broadcast Feasibility Study)
                         └──► FINAL_REPORT.md (Zero-Trust Independent Review & GO/NO-GO)
```

---

## 3. Phase Status & Release Discipline

| Phase | Plan File | PR Boundary | Status | Blocking Dependency |
| :--- | :--- | :--- | :--- | :--- |
| **P01** | [P01-session-isolation.md](./phases/P01-session-isolation.md) | Independent Security PR [#224](https://github.com/ThinhNguyen2005/UTH-Connect/pull/224) (`fix/cache-session-isolation` @ `76f80d1d`) | `VERIFIED & CI GREEN (AWAITING MERGE)` | None |
| **P02** | [P02-android-book-cache.md](./phases/P02-android-book-cache.md) | Stacked Pilot PR [#225](https://github.com/ThinhNguyen2005/UTH-Connect/pull/225) (`feat/book-marketplace-cache-pilot`) | `VERIFIED (DETEKT + SPOTLESS + 913/913 UNIT TESTS)` | `P01` (`PR #224`) |
| **P03** | [P03-web-book-cache.md](./phases/P03-web-book-cache.md) | Stacked Pilot PR [#225](https://github.com/ThinhNguyen2005/UTH-Connect/pull/225) (`feat/book-marketplace-cache-pilot`) | `VERIFIED (TSC + LINT + 305/305 UNIT + 36/36 BUILD)` | `P01` (`PR #224`) |
| **P04** | [P04-pagination-consistency.md](./phases/P04-pagination-consistency.md) | Shared verification inside Pilot PR | `VERIFIED` | `P02` + `P03` |
| **P05** | [P05-performance-verification.md](./phases/P05-performance-verification.md) | Benchmark harness & metrics (`BENCHMARK_RESULTS.md`) | `VERIFIED (MEASURED LOCAL NODE + JVM HARNESSES)` | `P02` + `P03` + `P04` |
| **P06** | [P06-delta-sync-feasibility.md](./phases/P06-delta-sync-feasibility.md) | Feasibility ADR + PGlite (`ADR-006`: Option A selected; no prod SQL) | `VERIFIED (PGLITE 2/2 PASS; OPTION B DEFERRED)` | `P05` + Product decision |
| **Accept** | [FINAL_REPORT.md](./FINAL_REPORT.md) | Zero-trust review + GO/NO-GO in Vietnamese | `COMPLETE` | `P01`–`P06` |

---

## 4. Non-Negotiable Repository Gates

- **Architecture & Hygiene:** `node scripts/architecture-check.mjs` & `node scripts/agent-quality.mjs dslop`
- **Web (`web/`):** `npm run typecheck`, `npm run lint`, `npm test`, `npm run build`
- **Android (`./gradlew`):** `./gradlew detekt spotlessCheck :app:testDebugUnitTest`
- **Production Safety:** Never mutate production database `bvxilfcctwmgmrwrncvd`, deploy production Edge Functions, or merge PRs without explicit user authorization.
