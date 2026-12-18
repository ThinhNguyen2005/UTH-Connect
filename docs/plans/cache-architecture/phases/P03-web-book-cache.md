# P03 — Web Book Marketplace Pilot

## 1. Scope
Migrate `/books`, `/books/[id]`, `/books/create`, and `/admin/books` to a consistent `@tanstack/react-query@^4.36.1` architecture paired with server pagination, explicit mutation reconciliation vs. targeted active invalidation, and `force-dynamic` / `private, no-store` private route isolation.

## 2. Dependencies
- `P01` (`sessionCacheCoordinator` + full `QueryClient.clear()` in `RefineWrapper`).
- Context7 verified TanStack Query v4 (`setQueryData`, `setQueriesData`, `invalidateQueries({ refetchType: 'active' })`, `cancelQueries`, `cacheTime`, `keepPreviousData`) and Next.js 14 (`dynamic = 'force-dynamic'`).

## 3. Affected Files (Planned)
- **New:** `web/src/features/books/queries.ts` (session-scoped `bookKeys` factory, server pagination fetcher, surgical mutation reconciler)
- **Modified:** `web/src/app/books/page.tsx`, `web/src/components/books/BookMarket.tsx`, `web/src/app/books/[id]/page.tsx`, `web/src/app/books/create/page.tsx`, `web/src/app/admin/books/page.tsx`
- **Tests:** `web/booksQueryCache.test.cjs` + updates to `web/booksSsr.test.cjs` / `web/bookAdminPagination.test.cjs`

## 4. Risks
- Using TanStack Query v5 options (`gcTime` instead of `cacheTime`) against installed `4.36.1` causes TypeScript errors.
- Blindly patching paginated list arrays when `price_vnd`, `status`, `is_hidden`, or `DELETE` alters ordering/boundaries would drift across pages (`ADR-003`).

## 5. Implementation Steps
1. Define `bookKeys` query key factory anchored by `browserUserId` / session epoch (`detail(uid, id)`, `list(uid, filters, page)`, `adminList(uid, filters, page)`, `adminStats(uid)`).
2. Replace unpaginated full-table SSR query in `/books/page.tsx` with server-paginated initial slice (`PAGE_SIZE = 25`) + `initialUserId` hydration into `useQuery` (`keepPreviousData: true`).
3. Ensure every mutation returns the authoritative row via `.select(...)` (`.maybeSingle()`) and remove client `updated_at: new Date().toISOString()` overrides where server defaults/triggers apply.
4. Implement surgical `reconcileBookMutation(queryClient, ...)` helper:
   - Non-ordering/non-filter edits (`title`, `subject` when unfiltered, `description`, `contact`) -> `cancelQueries` + `setQueryData(detail)` + `setQueriesData(lists)`.
   - `price_vnd`, `status`, `deal_type`, `is_hidden`, `DELETE` -> update/remove `detail` immediately + `invalidateQueries({ queryKey: listsRoot, refetchType: 'active' })` (and `adminStats` when in Admin).
5. Preserve keyboard focus, ARIA live announcements, and stale/error banners when background refetch fails.

## 6. Acceptance Criteria
- Editing `title` on `/books/[id]` updates detail and active `/books` cache via mutation response with `0` extra full-table list `GET`s.
- Changing price/status/hiding/deleting reconciles affected active page and marks Admin counts/AI briefings stale.
- Switching accounts wipes all `bookKeys` entries cleanly via `P01` coordinator.

## 7. Test Cases
- `web/booksQueryCache.test.cjs`: verify `bookKeys` session scoping, mutation response patch vs. `refetchType: 'active'` invalidation, `DELETE` removal, non-destructive refresh failure, and `401`/`403` invalidation.
- `npm run typecheck`, `npm run lint`, `npm test`, `npm run build`.

## 8. Rollback Strategy
Revert Web Book Pilot PR commit; `/books`, `/books/[id]`, and `/admin/books` remain backed by unchanged `public.book_listings` RLS & queries.

## 9. Verification Evidence
- *NOT RUN — awaiting `P01` merge/review and `P03` authorization.*
