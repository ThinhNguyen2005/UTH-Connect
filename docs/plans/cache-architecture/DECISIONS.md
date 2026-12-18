# Architecture Decision Records (`DECISIONS.md`)

## ADR-001: Ban `localStorage` for Privileged Web Admin Data
- **Status:** Accepted (Phase 1)
- **Context:** PR #223 introduced `web/src/features/admin-briefing/clientCache.ts` storing executive AI briefings in `window.localStorage` (`uth_admin_briefing_cache_v1`) without user or session scoping.
- **Decision:** Keep privileged admin summaries strictly in memory (`Map`), bound to `{ generation, userId, authScope, inputSignature }`, and actively scrub `uth_admin_briefing_cache_v1` on read, write, logout, and invalidation.
- **Consequences:** Admin summaries no longer survive hard full-page browser reloads without re-fetching (`POST /api/admin/assistant/briefing`, backed by server TTL cache), eliminating residual disk exposure on shared browsers.

## ADR-002: Epoch-Guarded Cache Coordinator & Full `QueryClient.clear()` on Session Transitions
- **Status:** Accepted (Phase 1)
- **Context:** Canceling `fetch` via `AbortController` or calling `queryClient.cancelQueries()` does not protect against promises that resolve without checking cancellation or non-cancellable microtasks resolving during an `A -> B` account switch or `403` permission revocation. `refineSessionSync.ts` previously cleared only 3 keys (`getUserIdentity`, `usePermissions`, `useCan`).
- **Decision:** Introduce `web/src/utils/sessionCacheCoordinator.ts` tracking a monotonic `generation` + `{ userId, authScope }`. All caches (`clientCache.ts`, `useModerationTriageQueue.ts`, `RefineWrapper`'s `QueryClient`) subscribe synchronously to invalidation, execute `cancelQueries()` + `queryClient.clear()`, broadcast non-sensitive invalidation across tabs (`BroadcastChannel` + ephemeral `storage` ping), and require `isSessionEpochCurrent(capturedEpoch)` before committing any async response to state or memory.
- **Consequences:** Any late response from Account A is dropped silently after Account B logs in or permissions are downgraded.

## ADR-003: Prefer Authoritative Mutation Reconciliation Over Full-Table Refresh; Prefer Targeted Invalidation Over Fragile Page Math
- **Status:** Accepted (Phases 2 & 3)
- **Context:** Both Android (`SupabaseBookListingRepository.kt`) and Web (`BookMarket.tsx`, `admin/books/page.tsx`) discard or underuse PostgREST's returned row after `PATCH`/`POST`/`DELETE` and reload all rows.
- **Decision:** Always return the authoritative row from `PATCH`/`POST` (`Prefer: return=representation` / `.select(...)`) to update cached entities by `id`. When a mutation alters filter eligibility, sort key (`price_vnd`, `status`, `is_hidden`, `deal_type`), or page boundary (`DELETE`), remove/update the item immediately and trigger targeted active-page reconciliation (`refetchType: 'active'`) rather than manually computing cross-page shifts on the client.
- **Consequences:** Non-structural edits require `0` follow-up list `GET`s; price/status/delete edits remain 100% consistent with server pagination.

## ADR-004: Defer Android `androidx.room` Until Offline Cold-Start Requirement Is Approved
- **Status:** Accepted (Phase 2)
- **Context:** `gradle/libs.versions.toml` does not currently include `androidx.room`. Android Book Marketplace operates with live Supabase REST queries.
- **Decision:** Pilot `P02` using an in-memory, session-scoped `StateFlow` entity map + keyset pagination repository (no new Gradle Room dependencies). Re-evaluate Room only in `P06` if product requirements mandate offline cold-start persistence across process kills.
- **Consequences:** Zero build-graph bloat, no local SQLite PII cleanup risk on logout, faster pilot verification.

## ADR-005: Target Installed Framework APIs Exact to `web/package.json`
- **Status:** Accepted (Phase 3)
- **Context:** Web uses `@tanstack/react-query@^4.36.1` (`query-core@4.44.0`) and Next.js `14.2.24` (`14.2.35`).
- **Decision:** Use TanStack Query v4 signatures (`cacheTime`, `keepPreviousData`, `refetchType: 'active'`, `setQueriesData(filters, updater)`) and Next.js 14 `dynamic = 'force-dynamic'` + `Cache-Control: private, no-store`.

## ADR-006: Defer PostgreSQL Delta-Sync Migrations Until `P06` Feasibility & Approval
- **Status:** Accepted (Phase 4)
- **Context:** Naive `updated_at` cursors drop `DELETE`s and concurrent out-of-order commits under PostgreSQL MVCC; `postgres_changes` has single-thread RLS scaling limits and emits PK-only `DELETE` payloads.
- **Decision:** Do NOT add `sync_seq`, tombstone tables, triggers, or Realtime subscriptions during `P01`–`P03`. Complete `P06` feasibility analysis (`pg_current_xact_id()` / `xid8`, tombstone TTL, Broadcast trigger) before requesting approval for any DB migration.
