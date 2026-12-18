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
- **New:** `app/src/main/java/com/giathinh/uthconnect/data/repository/BookListingCacheStore.kt` (thread-safe `Mutex` + `MutableStateFlow` `entitiesById` + LRU-8 `querySlices`, session generation counter, per-id atomic mutation sequence guard, single-flight page request deduplicator)
- **New:** `app/src/main/java/com/giathinh/uthconnect/data/repository/BookListingQueryBuilder.kt` (PostgREST query serialization & local matcher for `searchQuery`, `dealType`, `condition`, `minPriceVnd`, `maxPriceVnd`, `includeSold`, `onlyMine`, keyset `(created_at, id)` vs offset `(price_vnd, id)` sorts)
- `app/src/main/java/com/giathinh/uthconnect/data/repository/SupabaseBookListingRepository.kt` (query-scoped keyset/offset pagination `limit=26` -> `PAGE_SIZE=25`, `getListingById(id)` direct detail fallback, `Prefer: return=representation` reconciliation, automatic session wipe via `client.userIds` and `401`/`403`, IO error snapshot preservation)
- `app/src/main/java/com/giathinh/uthconnect/presentation/books/{BooksUiState, BooksAction, BooksViewModel, BooksRoute, BooksScreen}.kt` + `res/values/strings.xml` + `res/values-en/strings.xml` (deterministic `.thenBy { it.id }` sorts, `toQuery()`, `300ms` search/price debounce, `OpenDeepLink`/`ClearDeepLink`, `LoadMore`, `rememberLazyGridState()`, pagination footer `>= 48dp`, `LiveRegionMode.Polite` refresh-failure banner)
- **Tests:** `SupabaseBookListingCacheTest.kt`, `BookListingCacheBenchmarkTest.kt`, `BooksViewModelTest.kt`

## 4. Risks & Shortcuts Documented
- `buildListingPayload` and `updateStatus` retain legacy client `updated_at` field (`// shortcut: server trigger for updated_at deferred to P06 after DB approval; never used for ordering.`) to satisfy existing contract `SupabaseBookListingRepositoryTest` and until a Postgres trigger is approved in `P06`. Client timestamps are never used for cache reconciliation or pagination cursor ordering.

## 5. Verification Evidence
- `.\gradlew.bat spotlessApply detekt spotlessCheck :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` -> **PASS (`BUILD SUCCESSFUL`, `913/913` unit tests passed across `111` suites, `0` failures/errors/skipped)** (`SupabaseBookListingCacheTest`: `13/13`, `BooksViewModelTest`: `22/22`, `BookListingCacheBenchmarkTest`: `1/1`).
- Round 1 & Round 2 (`P02-R2`) hardening verified:
  - **P1 #1 (Cancellation Safety):** `BookListingCacheStore.singleFlightPage` uses `try/finally` + `withContext(NonCancellable)` slot cleanup + waiter takeover when an owner coroutine cancels (`SupabaseBookListingCacheTest.kt`).
  - **P1 (Server-Side Filtering, Searching & Global Price Sorting):** `BookListingQueryBuilder` + LRU-8 slice cache in `BookListingCacheStore` push `searchQuery`, `dealType`, `condition`, `minPriceVnd`, `maxPriceVnd`, `includeSold`, `onlyMine`, and `PRICE_LOW`/`PRICE_HIGH` sorting to PostgREST (`SupabaseBookListingCacheTest.kt`, `BooksViewModelTest.kt`), eliminating the prior `PARTIAL` global price-sort gap (Scenario `#5` -> `PASS`).
  - **P1 (Independent Deep-Link Detail Fetch):** `BooksRoute` + `BooksViewModel.OpenDeepLink` + `SupabaseBookListingRepository.getListingById(id)` resolve page-2+ deep links directly without scanning only page 1 while still filtering out `SOLD` listings (`SupabaseBookListingCacheTest.kt`, `BooksViewModelTest.kt`).
  - **P2 (Strict Server-Sync TTL & First-`ON_RESUME` Check):** `lastSyncedAtMillis` updates strictly from server pagination emissions (`BookListingCacheStore` `replace == true`), never from local cache re-emits or failed refreshes; `BooksViewModel` drops `hasResumedOnce` so warm stale caches (`>= 30s`) refresh silently on first resume without duplicating in-flight cold loads (`BooksViewModelTest.kt`).
- Verified scenarios in `SupabaseBookListingCacheTest.kt` & `BooksViewModelTest.kt`: Scenarios #1, #2, #4, #5, #6, #7, #8, #9, #10, #11, #12 (automated offline/reconnect + resume TTL; live airplane-mode toggle partial), #14 (client `401`/`403` wipe), #17 (`Job` cancellation).
- Note: Physical device TalkBack / live Compose UI scroll-retention test was not executed on an emulator/device (`NOT RUN` hardware UI -> `PARTIAL` for Scenario #18).

## 6. Rollback Strategy
Revert Android pilot commit on `feat/book-marketplace-cache-pilot`; PostgREST endpoints and `public.book_listings` table remain unchanged.
