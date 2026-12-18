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
- **Status:** Accepted (`P06` Verified Option A for Pilot)
- **Context:** Naive `updated_at` or `BIGSERIAL` (`nextval()`) cursors drop `DELETE`s, RLS visibility transitions (`is_hidden`), and slow-committing concurrent transactions under PostgreSQL `READ COMMITTED` MVCC; `postgres_changes` runs single-threaded RLS per subscriber and emits PK-only `DELETE` payloads.
- **Decision:** Do NOT add `sync_seq`, tombstone tables, triggers, or Realtime subscriptions during the Book Marketplace pilot (`P01`–`P04`). Approve **Option A** (session-scoped memory cache + `Prefer: return=representation` ID patching + keyset/server pagination + `401`/`403` invalidation) for production pilot; treat `P06`'s `xid8` (`pg_current_xact_id()` + `pg_snapshot_xmin()`) + 14-day tombstone + Broadcast wake-up blueprint (`supabase/tests/book_delta_sync_feasibility.test.mjs`) as the approved future path if multi-device delta sync is scheduled later.

## ADR-007: Book Marketplace Deterministic Total Order Tie-Breaker
- **Status:** Accepted (Phase 4 / Parity)
- **Context:** Ordering solely by `created_at DESC` or `price_vnd ASC/DESC` produces duplicate/skipped rows across page boundaries (`range(0, 24)` / keyset cursors) whenever multiple listings share identical timestamps or prices (including `NULL` exchange prices).
- **Decision:** Enforce deterministic total ordering across both Android and Web:
  - `newest`: `(created_at DESC, id ASC)`
  - `price_asc`: `(price_vnd ASC NULLS LAST, id ASC)`
  - `price_desc`: `(price_vnd DESC NULLS LAST, id ASC)`
- **Consequences:** Keyset cursors `(created_at, id)` on Android and `range(from, to)` offset pagination on Web converge with zero cross-page overlaps under `500+`-row equal-timestamp/equal-price ties.

## ADR-008: Explicit Client Staleness Policy (`30s` TTL), Server-Side Android Query Slices & Race Fences (`P01-R2` / `P02-R2` / `P03-R2`)
- **Status:** Accepted (Review Rounds 1 & 2 Complete)
- **Context:** Without delta sync (`ADR-006` Option A), edits performed on another device would remain stale until manual refresh. Review Round 2 also identified: (1) Android client-only search/filter/price-sort & first-page-only deep link limits; (2) Web in-flight list `GET` vs. concurrent mutation races in `queries.ts`; (3) Web async `auth-provider` verification races & two-tab Admin `permission-changed` broadcast loops; and (4) Android ViewModel warm-cache `ON_RESUME` skip & premature `lastSyncedAtMillis` advancement.
- **Decision:**
  1. Standardize a **`30_000 ms` (`30s`) freshness TTL** across Web (`staleTime: 30_000`) and Android (`BOOK_CACHE_STALE_TTL_MS = 30_000L` updated strictly from `BookListingCacheStore` server syncs). Android evaluates `BooksAction.Resumed` without skipping the initial `ON_RESUME` (avoiding duplicate cold starts via `!isLoading && !isRefreshing`), auto-refreshes on `NetworkMonitor` reconnect, resets on UID/`401`/`403`, and releases `singleFlightPage` waiters via `try/finally` + `NonCancellable`.
  2. Support server-side `BookListingsQuery` slices (search, deal, condition, min/max price, `onlyMine`, `includeSold`, `newest` keyset vs. `price_asc`/`price_desc` offset pagination, LRU-8 slice cache) via `BookListingQueryBuilder` + `BookListingCacheStore` (`300ms` Search/Price debounce in `BooksViewModel`) and independent deep-link resolution via `getListingById(id)`.
  3. Enforce `bookKeys.lists` query cancellation on Web non-structural edits and fence un-aborted in-flight `fetchBookMarketPage` `GET`s with `bookMutationRevision` (`reconciledListings`) so concurrent edits/deletes or search exclusions are never overwritten by older `GET` responses.
  4. Fence async `auth-provider.ts` checks (`check`, `getPermissions`, `getIdentity`) with `authRevocationFence`, verify `authScope` inside `isSessionEpochCurrent`, bump `generation` on both downgrade (`"permission-revoked"`) and escalation (`"permission-changed"`), and prevent two-tab Admin ping-pong loops via `broadcastSeq` / `eventId` dedupe + `broadcast: false` on local verification updates.
- **Consequences:** Full Android/Web parity on server-side search/filter/global price sort and deep links; zero two-tab permission ping-pong loops; zero stale `GET` or stale auth verification overwrites.
