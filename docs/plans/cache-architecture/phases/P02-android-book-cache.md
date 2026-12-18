# P02 — Android Book Marketplace Pilot

- **Status:** `IMPLEMENTED & VERIFIED (UNIT + DETEKT + SPOTLESS)`

## 1. Scope
Eliminate full-table reloads after mutations and introduce deterministic keyset pagination, server-authoritative `id` reconciliation, scroll preservation, and session-scoped entity caching in the Android Book Marketplace (`BookListingCacheStore`, `SupabaseBookListingRepository`, `BooksViewModel`, `BooksScreen`).

## 2. Dependencies
- `P01` completed & CI verified (`PR #224`).
- Verified stack (`gradle/libs.versions.toml`): Kotlin `2.4.21`, Compose BOM `2026.09.00`, `supabase-kt` `3.8.0`, Ktor `3.6.1` (`androidx.room` intentionally omitted per `ADR-004`).

## 3. Actual Affected Files
- `app/src/main/java/com/giathinh/uthconnect/domain/model/BookListing.kt` (added server `updatedAt: Long = createdAt`)
- `app/src/main/java/com/giathinh/uthconnect/domain/repository/BookListingRepository.kt` (added `BookListingsPaginationState`, `observePaginationState()`, `loadNextPage()`, `clearCache()` with backwards-compatible default methods)
- `app/src/main/java/com/giathinh/uthconnect/domain/usecase/BookListingUseCases.kt` (added `paginationState` and `loadNextPage()`)
- **New:** `app/src/main/java/com/giathinh/uthconnect/data/repository/BookListingCacheStore.kt` (thread-safe `Mutex` + `MutableStateFlow` entity map keyed by `id`, session generation counter, per-id atomic mutation sequence guard, single-flight page request deduplicator)
- `app/src/main/java/com/giathinh/uthconnect/data/repository/SupabaseBookListingRepository.kt` (keyset pagination `limit=26` -> `PAGE_SIZE=25`, `Prefer: return=representation` reconciliation with minimal mock fallback, automatic session wipe via `client.userIds` and `401`/`403`, IO error snapshot preservation)
- `app/src/main/java/com/giathinh/uthconnect/presentation/books/{BooksUiState, BooksAction, BooksViewModel, BooksScreen}.kt` + `res/values/strings.xml` + `res/values-en/strings.xml` (deterministic `.thenBy { it.id }` sorts, `LoadMore` action, `rememberLazyGridState()`, pagination footer `>= 48dp`, `LiveRegionMode.Polite` refresh-failure banner)
- **Tests:** `SupabaseBookListingCacheTest.kt`, `BookListingCacheBenchmarkTest.kt`, `BooksViewModelTest.kt`

## 4. Risks & Shortcuts Documented
- `buildListingPayload` and `updateStatus` retain legacy client `updated_at` field (`// shortcut: server trigger for updated_at deferred to P06 after DB approval; never used for ordering.`) to satisfy existing contract `SupabaseBookListingRepositoryTest` and until a Postgres trigger is approved in `P06`. Client timestamps are never used for cache reconciliation or pagination cursor ordering.

## 5. Verification Evidence
- `.\gradlew.bat detekt spotlessCheck :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` -> **PASS (`BUILD SUCCESSFUL`, `905/905` unit tests passed, `0` failures/skipped)**.
- Post-review hardening verified:
  - **P1 #1 (Cancellation Safety):** `BookListingCacheStore.singleFlightPage` uses `try/finally` + `withContext(NonCancellable)` slot cleanup + waiter takeover when an owner coroutine cancels (`SupabaseBookListingCacheTest.kt`).
  - **P1 #4 & P2 #5 (Fetch Fence & Tail Cursor):** `BookFetchFence` + `lastServerCursor` prevent stale refresh overwrites and preserve keyset cursor when all loaded items are deleted locally.
  - **P2 #4 (Explicit 30s Staleness Policy):** `lastSyncedAtMillis` tracking + `BooksRoute` `LifecycleEventEffect(ON_RESUME)` (`BooksAction.Resumed`) + `NetworkMonitor` reconnect silent auto-refresh (`BOOK_CACHE_STALE_TTL_MS = 30_000L`, `BooksViewModelTest.kt`).
- Verified scenarios in `SupabaseBookListingCacheTest.kt` & `BooksViewModelTest.kt`: Scenarios #1, #2, #4, #6, #7, #8, #9, #10, #11, #12 (automated offline/reconnect + resume TTL; live airplane-mode toggle partial), #14 (client `401`/`403` wipe), #17 (`Job` cancellation). Scenario #5 (`price_asc`/`price_desc`) is **`PARTIAL`** on Android (client-window sort over loaded keyset pages).
- Note: Physical device TalkBack / live Compose UI scroll-retention test was not executed on an emulator/device (`NOT RUN` hardware UI -> `PARTIAL` for Scenario #18).

## 6. Rollback Strategy
Revert Android pilot commit on `feat/book-marketplace-cache-pilot`; PostgREST endpoints and `public.book_listings` table remain unchanged.
