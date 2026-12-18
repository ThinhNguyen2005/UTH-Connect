# Verification Matrix — 18 Mandatory Scenarios

Statuses follow strict reporting rules: **`PASS`**, **`FAIL`**, **`PARTIAL`**, **`BLOCKED`**, **`NOT RUN`**, or **`NOT APPLICABLE`**. Missing evidence is never upgraded to `PASS`.

| # | Scenario | Owner Phase | Planned Verification / Evidence | Status | Notes |
| :---: | :--- | :---: | :--- | :---: | :--- |
| **1** | Account A logs out and Account B logs in. | `P01`, `P02`, `P03` | `web/sessionCacheIsolation.test.cjs`, `web/refineSessionSync.test.cjs`, `web/auth-provider.test.mjs`, `web/adminBriefing.test.cjs`, `web/moderationTriage.test.cjs` (Web Admin + Auth); Android `BooksViewModelTest` (`P02`) | `PARTIAL` | **Web P01 PASS** (`287/287` Web tests green); Android/Web Book list queries pending `P02`/`P03`. |
| **2** | Account A request completes after Account B logs in. | `P01`, `P02`, `P03` | Un-aborted late response epoch tests in `web/sessionCacheIsolation.test.cjs`, `web/adminBriefing.test.cjs` | `PARTIAL` | **Web P01 PASS** (late un-aborted responses dropped); Android/Web Book repo pending `P02`/`P03`. |
| **3** | Administrative permissions are revoked during an active session. | `P01` | `web/sessionCacheIsolation.test.cjs` (`syncSessionOwner` downgrade), `web/adminBriefing.test.cjs` (HTTP `403` clears summary), `web/auth-provider.test.mjs` (`403` + role downgrade) | `PASS` | Verified locally across all 3 test files + `tsc`/`lint`/`next build`. |
| **4** | A listing is edited without affecting sorting or filtering. | `P02`, `P03` | Mutation response patches cached entity in-place with `0` extra full-table `GET` | `NOT RUN` | Scheduled in P02 & P03 |
| **5** | A listing changes price and moves between pages. | `P02`, `P03`, `P04` | Targeted active list reconciliation moves listing to correct server-sorted page | `NOT RUN` | Scheduled in P02–P04 |
| **6** | A listing no longer matches the active filter. | `P02`, `P03`, `P04` | Item evicted from filtered list without stale ghost card | `NOT RUN` | Scheduled in P02–P04 |
| **7** | A listing is deleted or hidden. | `P02`, `P03`, `P04` | Detail & list caches drop record cleanly; page backfill keeps consistency | `NOT RUN` | Scheduled in P02–P04 |
| **8** | Multiple mutations complete out of order. | `P02`, `P03` | Per-id / request-sequence guard prevents older mutation response overwriting newer state | `NOT RUN` | Scheduled in P02 & P03 |
| **9** | Refresh fails while valid cached data exists. | `P02`, `P03` | Cached snapshot stays visible; non-destructive banner/error shown; refresh state resets | `NOT RUN` | Scheduled in P02 & P03 |
| **10** | User repeatedly presses Save or Refresh. | `P02`, `P03` | Request deduplication (`inFlight` / TanStack `isFetching` / mutation guard) prevents duplicate writes/fetches | `NOT RUN` | Scheduled in P02 & P03 |
| **11** | Pagination runs concurrently with mutations. | `P04` | Keyset cursor stability & epoch cancellation prevent duplicate/skipped rows across page append + edit/delete | `NOT RUN` | Scheduled in P04 |
| **12** | Network connectivity is interrupted and restored. | `P02`, `P03`, `P06` | Cached view preserved during outage; explicit status on failure; recovery sync check | `NOT RUN` | Scheduled in P02/P03/P06 |
| **13** | Multiple devices modify the same listing. | `P06` | Feasibility analysis + prototype verification of server-authoritative reconciliation / delta sync | `NOT RUN` | Scheduled in P06 |
| **14** | Record becomes inaccessible because of RLS changes. | `P01`, `P06` | `web/sessionCacheIsolation.test.cjs`, `web/auth-provider.test.mjs`, `web/adminBriefing.test.cjs` (`401`/`403` wipe); listing RLS hide delta pending `P06` | `PARTIAL` | Admin `401`/`403` purge verified in `P01`; book RLS hiding transition pending `P06`. |
| **15** | Concurrent DB transactions commit out of sequence allocation order. | `P06` | PostgreSQL MVCC `xid8` / commit-visibility analysis against synthetic transaction ordering | `NOT RUN` | Scheduled in P06 |
| **16** | Synchronization response is partially applied or interrupted. | `P06` | Feasibility design requiring atomic cursor advancement only after full local apply | `NOT RUN` | Scheduled in P06 |
| **17** | Application lifecycle changes occur during active requests. | `P02`, `P03` | Cancellation + remount cache restoration without duplicate fetch or crash | `NOT RUN` | Pending P01 remount / P02 lifecycle |
| **18** | Cached content remains accessible with TalkBack and keyboard navigation. | `P02`, `P03` | Compose semantics (`BooksScreen` stability) + Web keyboard/focus/live-region checks | `NOT RUN` | Scheduled in P02 & P03 |
