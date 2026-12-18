# P02 — Android Book Marketplace Pilot

## 1. Scope
Eliminate full-table reloads after mutations and introduce deterministic keyset pagination, server-authoritative `id` reconciliation, scroll preservation, and session-scoped entity caching in the Android Book Marketplace (`presentation/books` & `SupabaseBookListingRepository`).

## 2. Dependencies
- `P01` completed & reviewed.
- Verified stack (`gradle/libs.versions.toml`): Kotlin `2.4.21`, Compose BOM `2026.09.00`, `supabase-kt` `3.8.0`, Ktor `3.6.1`. (`androidx.room` intentionally omitted per `ADR-004`).

## 3. Affected Files (Planned)
- `app/src/main/java/com/giathinh/uthconnect/domain/model/BookListing.kt` (add `updatedAt` epoch ms from server)
- `app/src/main/java/com/giathinh/uthconnect/domain/repository/BookListingRepository.kt` (cursor/page API + server-confirmed `Result<BookListing>`)
- `app/src/main/java/com/giathinh/uthconnect/data/repository/SupabaseBookListingRepository.kt`
- `app/src/main/java/com/giathinh/uthconnect/presentation/books/BooksUiState.kt`, `BooksViewModel.kt`, `BooksScreen.kt`
- Unit & UI tests (`BooksViewModelTest.kt`, `SupabaseBookListingRepositoryTest.kt`)

## 4. Risks
- Breaking existing UI/unit test fakes implementing `BookListingRepository` if interface changes without default adapters.
- Out-of-order `PATCH` responses on the same listing ID overwriting newer saves if per-id sequence tracking is omitted.
- Removing client `updated_at = Instant.now()` before verifying Postgres `updated_at` trigger behavior if updates don't bump server timestamp automatically.

## 5. Implementation Steps
1. Read server-returned JSON row from `SupabaseRestClient.patchTable` / `insertTable` (`Prefer: return=representation`) instead of calling `refresh()`.
2. Remove client-clock `Instant.now()` write; parse authoritative server `created_at` and `updated_at`.
3. Maintain an in-memory `LinkedHashMap<String, BookListing>` in repository scoped by active `client.userId`, cleared immediately on user switch/logout.
4. Implement deterministic keyset pagination `(created_at, id)` (`limit = 25`) with non-destructive refresh failure (keep snapshot + surface error).
5. Enforce per-listing mutation serialization / sequence tokens so concurrent or repeated Save clicks cannot apply stale responses out of order.
6. Verify `BooksScreen` `LazyVerticalGrid(key = { it.id })` keeps scroll position on refresh/load-more and shows skeleton only when `!uiState.hasSnapshot`.

## 6. Acceptance Criteria
- Editing 1 listing sends `1 PATCH` returning `1` row and `0` full-table `GET`s.
- Repeated Save/Refresh taps deduplicate safely; network failures keep cached grid intact.
- TalkBack & Compose semantics preserve loading/refreshing/error accessibility announcements.

## 7. Test Cases
- Repository unit tests with fake `SupabaseRestClient`: mutation reconciliation, out-of-order sequence rejection, user switch cache purge, HTTP `401`/`403` wipe, keyset pagination cursor advancement.
- `BooksViewModelTest`: Scenarios #1, #2, #4, #5, #6, #7, #8, #9, #10, #17, #18.

## 8. Rollback Strategy
Revert Android Book Pilot PR commit; backend schema remains backward compatible.

## 9. Verification Evidence
- *NOT RUN — awaiting `P01` completion and planner authorization.*
