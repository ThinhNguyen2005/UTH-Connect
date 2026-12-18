# UTH Connect — Production Cache & Synchronization Architecture

---

## 1. Layer Overview

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                    Layer 0: Session & Security Epoch                     │
│  Web: sessionCacheCoordinator (generation, userId, authScope, eventId)  │
│       + auth-provider authRevocationFence across async checks           │
│  Android: SupabaseRestClient.userIds -> Repository clears & cancels     │
│  Rule: Every read/write checks active epoch; late promises drop silent. │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │
          ┌─────────────────────────┴──────────────────────────┐
          ▼                                                    ▼
┌───────────────────────────────────────┐    ┌───────────────────────────────────────┐
│  Android Pilot (Book Marketplace)     │    │  Web Pilot (TanStack Query v4 + RSC)    │
│  - Entities map + LRU-8 query slices  │    │  - bookKeys factory (epoch-scoped)      │
│  - BookListingQueryBuilder (keyset/   │    │  - Server-paginated list/admin queries  │
│    offset, search, filter, price sort)│    │  - bookMutationRevision stale-GET fence │
│  - getListingById (page-2+ deep link) │    │  - Mutation response patch for edits    │
│  - Prefer: return=representation      │    │    not affecting membership/order       │
│  - Compose key={it.id}, keep scroll   │    │  - Targeted active invalidation when    │
└───────────────────────────────────────┘    │    price/status/hidden/deal/delete shift│
                                             └───────────────────────────────────────┘
          │                                                    │
          └─────────────────────────┬──────────────────────────┘
                                    ▼
┌─────────────────────────────────────────────────────────────────────────┐
│         Backend Authority (PostgreSQL 17 + PostgREST + Next API)         │
│  - Authoritative server row returned via Prefer: return=representation   │
│  - Server-generated timestamps (never trust client Instant.now())        │
│  - Next.js 14: dynamic='force-dynamic' & Cache-Control: private, no-store│
│  - Future (P06): pg_current_xact_id() + tombstone log / Broadcast trigger│
└─────────────────────────────────────────────────────────────────────────┘
```

---

## 2. Reconcile vs. Invalidate Decision Rule

After a confirmed server mutation returns an authoritative `BookListing` row:

| Mutation Change | Membership / Filter Impact? | Sort Order Impact? | Required Client Cache Action |
| :--- | :--- | :--- | :--- |
| Edit `title`, `subject`, `description`, `condition` (when no condition filter/sort is active), `contact`, `seller_name`, `image_path` | None (unless query text / condition filter excludes it) | None (list sorted by `created_at` / `price_vnd`) | **Direct ID Patch** in detail cache + loaded list slices (`0` extra `GET`s). If active text/condition filter matches change or drops it, remove/invalidate matching query. |
| Change `price_vnd` | Possible (`minPrice`/`maxPrice`) | Yes (`price_asc`/`price_desc`) | Update detail cache by `id`, then **reconcile/invalidate active paginated list** when `price_asc`/`price_desc` or price bounds are active (or re-sort loaded contiguous window when complete). |
| Toggle `status` (`AVAILABLE` ↔ `SOLD`) or `deal_type` | Yes (`status` / `deal_type` filters) | Possible | Update detail cache by `id`; drop/patch item in non-matching list filters or **invalidate active list queries** + Admin KPI counts (never hand-patch KPI totals from stale assumptions if server count matters). |
| `DELETE` or Admin `HIDE` | Removed from public/active lists | Page boundary shifts | Remove from detail cache (`removeQueries`) and loaded list items immediately, and mark affected paginated queries stale (`refetchType: 'active'`) to fill the trailing slot without losing scroll position. |
| Dataset Aggregate (`AdminBriefingCard`) | Depends on whole table/metrics | N/A | Compute `dataSignature` digest; mark briefing **stale** on mismatch and require explicit/forced refresh — never patch summary prose per row. |

---

## 3. Verified Library Contracts (Context7 @ 2026-12-18)

- **TanStack Query v4 (`@tanstack/query-core@4.44.0` for installed `^4.36.1`):**
  - Use `queryClient.cancelQueries(filters)` before `setQueryData` / `setQueriesData` or session cleanup to prevent in-flight fetches from overwriting newer cache writes.
  - Use `invalidateQueries({ queryKey, refetchType: 'active' })` (Note: v4 option is `refetchType`, NOT v5 `refetch` or object-only assumptions) and `cacheTime` (NOT v5 `gcTime`).
  - Use `queryClient.clear()` + `queryClient.getMutationCache().clear()` on user switch or sign-out.
- **Next.js 14 (`v14.2.35` for installed `^14.2.24`):**
  - `fetch()` defaults to `force-cache` (shared server Data Cache). Every authenticated or admin API route and RSC page must keep `export const dynamic = "force-dynamic"` and `Cache-Control: private, no-store, max-age=0` (`Vary: Cookie`). Only 100% public endpoints may opt into `next: { tags }` / `revalidateTag`.
- **Supabase Realtime (`postgres_changes`):**
  - Runs single-threaded and checks RLS per subscriber per change (`100` subscribers × `1` INSERT = `100` DB auth checks).
  - `DELETE` events on RLS tables skip RLS and emit **only the primary key** in `old`, even under `REPLICA IDENTITY FULL`.
  - WebSocket disconnects drop events; therefore Realtime is treated strictly as an **invalidation/wake-up trigger** paired with reconnect reconciliation (or Realtime Broadcast at scale), evaluated in `P06`.

---

## 4. Explicit Staleness Policy & Multi-Device Sync Triggers (`ADR-008`)

Because Option A uses session-scoped RAM caches without WebSocket subscriptions during the Book Marketplace pilot, stale cross-device reads are bounded by a **`30s` freshness TTL** and explicit invalidation/refetch triggers:

| Trigger Event | Android Behavior (`BooksRoute` / `BooksViewModel` / `BookListingCacheStore`) | Web Behavior (`BookMarket` / `TanStack Query v4`) |
| :--- | :--- | :--- |
| **Screen revisit / Background -> Foreground** | `LifecycleEventEffect(Lifecycle.Event.ON_RESUME)` dispatches `BooksAction.Resumed` (evaluates `lastSyncedAtMillis` strictly from server pagination sync even on initial mount/warm remount). Refetches silently (`announce = false`) iff `now - lastSyncedAtMillis >= 30_000 ms` or `loadFailure != null`, skipping only while already busy loading/refreshing. | `staleTime = 30_000 ms`; remounting after `30s` triggers background refetch while preserving cached page UI (`keepPreviousData: true`). |
| **Network loss -> Recovery** | `NetworkMonitor.isOnline.distinctUntilChanged()` triggers silent refresh on `false -> true` transition while retaining cached snapshot. | Browser reconnect / next mount or active retry reloads stale queries; cached snapshot remains intact during outage. |
| **Manual Pull-to-Refresh / Button** | `BooksAction.Refresh` / `Retry` bypasses the `30s` TTL (`forceRefresh = true`, guarded by `!isLoading && !isRefreshing && !isLoadingMore`). | `listQuery.refetch()` bypasses `staleTime` (guarded by `!listQuery.isFetching`). |
| **Session change / Scope escalation / `401`/`403`** | `observeUserIds()` / `ensureSession` / `401`/`403` bumps `sessionGeneration`, wipes RAM cache immediately, and cancels active mutations. | `invalidateSessionCaches` / `permission-changed` / `permission-revoked` bumps `generation`, enforces `isSessionEpochCurrent` on `generation + userId + authScope`, clears `QueryClient`, and resets sibling tabs. |
