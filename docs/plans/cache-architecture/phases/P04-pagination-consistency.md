# P04 — Cross-Platform Pagination & Filter Boundary Consistency

- **Status:** `IMPLEMENTED & VERIFIED`

## 1. Scope
Enforce behavioral parity between Android keyset pagination (`P02`) and Web server pagination (`P03`) under equal-timestamp/equal-price ties, cross-page price edits, filter exclusions, deletions, and concurrent page navigation (`Scenario #5`, `#6`, `#7`, `#11`).

## 2. Implementation Summary
1. **Deterministic Total Ordering (`ADR-007`):**
   - `newest`: `(created_at DESC, id ASC)` on Android (`BookListingQueryBuilder` + `BooksUiState`) and Web (`books/page.tsx` + `fetchBookMarketPage` + `admin/books/page.tsx`).
   - `price_asc`: `(price_vnd ASC NULLS LAST, id ASC)` executed server-side in PostgreSQL on both Web and Android (`BookListingQueryBuilder`), plus matching RAM tie-break comparator `compareBy<BookListing> { it.priceVnd ?: Long.MAX_VALUE }.thenBy { it.id }`.
   - `price_desc`: `(price_vnd DESC NULLS LAST, id ASC)` executed server-side in PostgreSQL on both Web and Android (`BookListingQueryBuilder`), plus matching RAM tie-break comparator.
2. **Authoritative Re-Ordering & Eviction:**
   - Android (`BookListingCacheStore` + `BookListingQueryBuilder`) isolates up to 8 LRU query slices (`BookListingsQuery`), pushes filters/search/price-sort to PostgREST (`limit=26`), deduplicates appends by `id`, invalidates paginated slices on cross-page structural edits (`lastSyncedAtMillis = 0L` -> silent `BooksViewModel` refresh), and preserves `lastServerCursor` (`VERIFICATION_MATRIX` Scenario `#5` & `#6` = **`PASS`** on both Android and Web).
   - Web (`reconcileBookMutation` + `fetchBookMarketPage`) patches non-structural edits directly, fences concurrent stale `GET` responses via `bookMutationRevision` (`reconciledListings`) + `bookKeys.lists` cancellation, handles stop-matching and start-matching search edits across active/inactive/multi-page filter groups, invalidates active lists (`refetchType: "active"`) when `price_vnd`/`status`/`deal_type`/`condition`/`subject`/`is_hidden`/`DELETE` alters membership/page boundaries, and steps back cleanly on `PGRST103` / HTTP `416`.

## 3. Verification Evidence
- `web/booksPaginationConsistency.test.cjs` (`500`-item tie-breaking, cross-page `price_vnd` migration, `PGRST103`/`416` clamp on tail deletion) -> **PASS**.
- `app/.../SupabaseBookListingCacheTest.kt` & `BooksViewModelTest.kt` (keyset tie-break, concurrent `loadNextPage` + `deleteListing`, `id` tie-break sorts) -> **PASS**.
