# P04 — Cross-Platform Pagination & Filter Boundary Consistency

## 1. Scope
Verify and harden behavioral parity between Android keyset pagination (`P02`) and Web server pagination (`P03`) under concurrent edits, price sorting switches, filter exclusions, deletions, and page-boundary shifts (`Scenario #5`, `#6`, `#7`, `#11`).

## 2. Dependencies
- `P02` (Android keyset pagination) and `P03` (Web server pagination & TanStack Query reconciliation).

## 3. Affected Files (Planned)
- `supabase/functions/` or PostgREST query helpers on Android (`SupabaseBookListingRepository.kt`) and Web (`web/src/features/books/queries.ts`, `web/src/utils/bookAdminPagination.ts`)
- Cross-platform scenario tests (`web/booksPaginationConsistency.test.cjs` and Android `BooksPaginationTest.kt`)

## 4. Risks
- Tie-breaking instability on identical `created_at` or equal `price_vnd` causing duplicated/skipped rows between page 1 and page 2 under offset/keyset transitions.
- Stale page-2 fetch landing after a user changes `sortBy` or deletes an item on page 1.

## 5. Implementation Steps
1. Enforce deterministic total order on all paginated queries: `(created_at DESC, id ASC)` for `newest`, `(price_vnd ASC NULLS LAST, id ASC)` for `price_asc`, `(price_vnd DESC NULLS LAST, id ASC)` for `price_desc`.
2. Ensure cursor/page fetches attach a filter-epoch token; reject stale page appends if filters, sort, or session changed mid-flight.
3. Verify `DELETE` / `HIDE` on page N shifts cleanly without blank tail gaps or Range-Not-Satisfiable `416` crashes (`getAdjustedBookPage`).

## 6. Acceptance Criteria
- Concurrent pagination + mutation never duplicates rows by `id` or leaves dead items from another filter.
- Changing price across page boundary reconciles cleanly to the new server page.

## 7. Test Cases
- Automated tests covering tie-breaking with identical `created_at`/`price_vnd`, concurrent page-2 load during page-1 delete, and price-band migration across pages.

## 8. Rollback Strategy
Revert pagination-hardening commit; existing single-page clamps remain safe.

## 9. Verification Evidence
- *NOT RUN — awaiting `P02` and `P03`.*
