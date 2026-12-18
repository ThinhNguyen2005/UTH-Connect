# P03 — Web Book Marketplace Pilot

- **Status:** `IMPLEMENTED & VERIFIED (TYPECHECK + LINT + UNIT + NEXT BUILD)`

## 1. Scope
Migrate `/books`, `/books/[id]`, `/books/create`, and `/admin/books` to session-scoped `@tanstack/react-query@^4.36.1` caching paired with server-side pagination (`25/page`), mutation response patching vs. targeted active invalidation (`refetchType: "active"`), per-listing sequence guards, and Next.js 14 `force-dynamic` isolation.

## 2. Actual Affected Files
- **New:** `web/src/features/books/queries.ts` (`bookKeys` factory anchored by `userId`, `captureBookSessionEpoch`, `fetchBookMarketPage`, `reconcileBookMutation`, `isNonStructuralBookEdit`, `allocateBookMutationToken`, `useOptionalQueryClient`)
- `web/src/app/books/page.tsx` (`force-dynamic`, `BOOK_LIST_COLUMNS`, `.range(0, 24)`, `{ count: "exact" }`, deterministic `(created_at DESC, id ASC)`)
- `web/src/components/books/BookMarket.tsx` (`useQuery` with `keepPreviousData: true`, SSR `initialData` for page 0 default query, `sessionMismatch` guard, server pagination controls, deduplicated refresh, non-destructive refresh failure alert, `reconcileBookMutation` on toggle/delete, SSR fallback `BookMarketStandalone`)
- `web/src/app/books/[id]/page.tsx` (reads/populates `bookKeys.detail(uid, id)`, uses `.select(BOOK_MUTATION_RETURN_COLUMNS).maybeSingle()`, calls `reconcileBookMutation` on edit/status/delete without `router.refresh()`)
- `web/src/app/books/create/page.tsx` (selects authoritative inserted row, runs `reconcileBookMutation`, navigates via `router.push("/books")` preserving warm session cache)
- `web/src/app/admin/books/page.tsx` (epoch-guarded `loadData`/`loadStats`, `401`/`403` invalidation, non-destructive error banner + table preservation on refresh error, calls `clearClientBriefingCache()` + `reconcileBookMutation` on moderate/hide/delete)
- **Tests:** `web/booksQueryCache.test.cjs`, `web/booksPaginationConsistency.test.cjs`, `web/booksSsr.test.cjs`, `web/bookAdminPagination.test.cjs`, `web/bookDisplayAndRelated.test.cjs`

## 3. Verification Evidence
- `web`: `npm run typecheck` (`0` errors), `npm run lint` (`No ESLint warnings or errors`), `npm test` (`305/305 PASS`), `npm run build` (`36/36` routes compiled, Middleware `88.3 kB`).
- Post-review Rounds 1 & 2 (`P03-R2`) remediation verified:
  - `/books/[id]` removes `user?.id`/`queryClient` from `loadBook` deps, syncs edit form from cached detail & edit click, clears/displays `401`/`403` auth errors via `isAuthStatusFailure` + `subscribeSessionInvalidation`.
  - `BookMarket` debounces `searchQuery` (`300ms`) and protects `myCountQuery` with epoch + `401`/`403` invalidation.
  - `queries.ts`: `reconcileSearchFiltersAfterEdit` handles stop-matching evictions, start-matching refetches, multi-filter isolation, page 2/3 shifts, and inactive `staleTime` reopen invalidation; non-structural edits cancel both `bookKeys.detail` and `bookKeys.lists`; and `bookMutationRevision` (`reconciledListings`) fences un-aborted stale `fetchBookMarketPage` `GET`s so older list responses cannot overwrite newer edits, resurrect deleted items, or keep search-excluded rows (`booksQueryCache.test.cjs`), alongside `admin/books` `416` previous-page clamp and `loadStats` auth wipe.
- Verified Scenarios #1, #2, #3, #4, #5 (Web `PASS`), #6, #7, #8, #9, #10, #11, #14 (`401`/`403`), #17 (remount cache hit), #18 (ARIA live-region & keyboard attributes on controls).

## 4. Rollback Strategy
Revert Web Book Pilot changes on `feat/book-marketplace-cache-pilot`; routes return immediately to uncached RSC/client fetches without DB impact.
