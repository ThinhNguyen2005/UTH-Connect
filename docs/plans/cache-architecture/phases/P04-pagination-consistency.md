# P04 — Cross-Platform Pagination & Filter Boundary Consistency

- **Status:** `IMPLEMENTED & VERIFIED`

## 1. Scope
Enforce behavioral parity between Android keyset pagination (`P02`) and Web server pagination (`P03`) under equal-timestamp/equal-price ties, cross-page price edits, filter exclusions, deletions, and concurrent page navigation (`Scenario #5`, `#6`, `#7`, `#11`).

## 2. Implementation Summary
1. **Deterministic Total Ordering (`ADR-007`):**
   - `newest`: `(created_at DESC, id ASC)` on Android (`SupabaseBookListingRepository` + `BooksUiState`) and Web (`books/page.tsx` + `fetchBookMarketPage` + `admin/books/page.tsx`).
   - `price_asc`: `(price_vnd ASC NULLS LAST, id ASC)` on Web; `compareBy<BookListing> { it.priceVnd ?: Long.MAX_VALUE }.thenBy { it.id }` on Android.
   - `price_desc`: `(price_vnd DESC NULLS LAST, id ASC)` on Web; `compareByDescending<BookListing> { it.priceVnd ?: Long.MIN_VALUE }.thenBy { it.id }` on Android.
2. **Authoritative Re-Ordering & Eviction:**
   - Android (`BookListingCacheStore`) deduplicates keyset appends by `id` (`entities[id] = ...`) and re-sorts deterministically so deleting on Page 1 while Page 2 is in flight produces zero duplicate or orphaned rows. **Honest Parity Limit:** `price_asc`/`price_desc` on Android sorts the loaded keyset window in RAM rather than issuing a separate global price-ordered PostgREST query (`VERIFICATION_MATRIX` Scenario #5 = `PARTIAL` for Android global price sort; Web = `PASS`).
   - Web (`reconcileBookMutation` + `fetchBookMarketPage`) patches non-structural edits directly, handles both stop-matching and start-matching search edits across active/inactive/multi-page filter groups in QueryCache, invalidates active lists (`refetchType: "active"`) when `price_vnd`/`status`/`deal_type`/`condition`/`subject`/`is_hidden`/`DELETE` alters membership/page boundaries, and steps back cleanly on `PGRST103` / HTTP `416`.

## 3. Verification Evidence
- `web/booksPaginationConsistency.test.cjs` (`500`-item tie-breaking, cross-page `price_vnd` migration, `PGRST103`/`416` clamp on tail deletion) -> **PASS**.
- `app/.../SupabaseBookListingCacheTest.kt` & `BooksViewModelTest.kt` (keyset tie-break, concurrent `loadNextPage` + `deleteListing`, `id` tie-break sorts) -> **PASS**.
