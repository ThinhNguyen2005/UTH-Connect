# Codebase & Database Baseline (`origin/main` @ `c456af7e`)

Every fact below was inspected directly from `origin/main` (`c456af7e`), `web/package.json`, `gradle/libs.versions.toml`, and Supabase project `bvxilfcctwmgmrwrncvd`.

---

## 1. Security & Session Isolation Baseline (PR #223 & Auth Flow)

| Surface | File | Current Defect | Risk |
| :--- | :--- | :--- | :--- |
| **Admin Briefing Client Cache** | `web/src/features/admin-briefing/clientCache.ts` | Writes `AdminBriefingResult` to `window.localStorage` (`uth_admin_briefing_cache_v1`) and in-memory `memoryStore` keyed only by `${scope}:${days}:${from}:${to}` (no `userId`, no `generation`, no `authScope`, no `inputSignature`). | **P0 Privacy / Cross-Account Leak:** Account B or shared workstation user reads Account A's executive briefing; stale summaries persist across data updates. |
| **Admin Briefing Card** | `web/src/features/admin-briefing/components/AdminBriefingCard.tsx` | On HTTP error (including `401`/`403`), keeps `data: prev.data`; only aborts on `controller.signal.aborted` or `activeKeyRef` change; ignores session switch or revocation while request is in flight. | **P0 Stale UI / Revocation Bypass:** Demoted admin still sees previous confidential summary; late response from Account A can render/write under Account B if `contextKey` matches. |
| **Server Briefing Cache** | `web/src/features/admin-briefing/service.ts` | `briefingCache` keys only `${scope}:${cacheKey}:${summaryModel}` (ignores `contextData` hash, `actorId`, and `actorScope`). `AdminBriefingCard` and server return 5m/30m stale text even if underlying counts changed. | **P1 Integrity / Cross-Actor Bleed:** Outdated AI summary served after metrics/moderation queue changes; technical-admin monitoring briefing not keyed by actor. |
| **Moderation Triage Client Cache** | `web/src/features/moderation-triage/useModerationTriageQueue.ts` | Module-level `clientTriageCache` (`Map<string, ModerationTriageResult>`) has `clearClientTriageCache()`, which has **zero callers**. Late `GET`/`POST` responses check only `signal.aborted`. No `401`/`403` invalidation. | **P0 Session Leak:** Admin A's moderation triage badges remain in memory across SPA logout/account switch to Account B. |
| **Web Logout Handler** | `web/src/providers/auth-provider.ts` | `logout()` deletes `window.localStorage.removeItem("uth_admin_briefing_cache_v1")` directly; never calls `clearClientBriefingCache()`, `clearClientTriageCache()`, or `queryClient.clear()`, and does not notify sibling tabs. `resolveAuthProviderError` does not clear privileged caches on `401`/`403`. | **P0 Residual Memory Cache:** In-memory caches survive SPA logout/403 revocation. |
| **Refine Session Sync** | `web/src/utils/refineSessionSync.ts` | On `A -> B`, cancels/resets only `[["getUserIdentity"], ["usePermissions"], ["useCan"]]`, leaving all other React Query caches (`unrelated` / domain data) intact and vulnerable to stale in-flight completion if not swept again. | **P0 Cross-User Query Cache Leak:** Any React Query key outside those 3 survives across user switch. |
| **Cross-Tab Sync** | `web/src/components/RefineWrapper.tsx` | Listens only to `supabaseBrowserClient.auth.onAuthStateChange`; no explicit `BroadcastChannel` / `storage` cache invalidation listener or live role downgrade hook. | **P1 Multi-Tab Drift:** Second tab retains stale admin UI/briefing/triage in memory after sign-out or role revocation in Tab 1. |

---

## 2. Android Book Marketplace Baseline

- **Repository (`app/.../data/repository/SupabaseBookListingRepository.kt`):**
  - `observeListings()` subscribes to `revision: MutableStateFlow(0L)` and executes `client.table("book_listings?select=*&order=created_at.desc")` on **every** mutation (`saveListing`, `updateStatus`, `deleteListing`, `refresh()`).
  - `SupabaseRestClient.kt` already sends `Prefer: return=representation` on `PATCH` and `POST /rest/v1/...`, yet `persistListing()`, `updateStatus()`, and `deleteListing()` discard the returned JSON record and call `refresh()`.
  - `buildListingPayload()` writes `"updated_at", Instant.now().toString()` using the **client device clock**.
- **Domain Model (`BookListing.kt` & `BookListingRepository.kt`):** No `updatedAt` timestamp mapped from server response; `BookListingRepository` returns `Result<Unit>` instead of server-confirmed entity or explicit keyset pagination API.
- **ViewModel (`BooksViewModel.kt`) & UI (`BooksUiState.kt`, `BooksScreen.kt`):**
  - `BooksUiState.visibleListings` filters and sorts the entire loaded list in memory (`NEWEST`, `PRICE_LOW`, `PRICE_HIGH`, `condition`, `minimumPrice`, `maximumPrice`, `query`, `includeSold`, `onlyMine`).
  - `BooksScreen.kt` already uses `LazyVerticalGrid` with `items(items = visibleListings, key = { it.id })` and distinguishes `isLoading` vs `isRefreshing` via `hasSnapshot`, but lacks pagination footer/load-more and receives full-list replacement on every mutation.

---

## 3. Web Book Marketplace Baseline

- **Public/Student List (`web/src/app/books/page.tsx` + `web/src/components/books/BookMarket.tsx`):**
  - `page.tsx` (`export const dynamic = "force-dynamic"`) queries **all** rows from `book_listings` (`select(...)`, no `.range()` or limit) on every SSR load and passes `initialListings` as static prop into `BookMarket.tsx`.
  - `BookMarket.tsx` performs all filtering/sorting/tabbing (`"all"` / `"mine"`) client-side, does not use TanStack Query (`@tanstack/react-query@^4.36.1` is mounted in `RefineWrapper.tsx`), and on `handleToggleStatus` / `handleDeleteListing` calls `startRefresh(() => router.refresh())` (re-fetching the entire RSC payload for all rows).
  - `handleToggleStatus` sends client timestamp `updated_at: new Date().toISOString()`.
- **Detail Page (`web/src/app/books/[id]/page.tsx`):** Uses component-local `useState`, reloads the entire page record + related books (`router.refresh()` + `loadDetail()`), and leaves `/books` list cache untouched.
- **Admin Page (`web/src/app/admin/books/page.tsx`):** Implements server pagination (`PAGE_SIZE = 25`), `is_hidden` filtering, and 4 `head: true` KPI count queries (`loadStats`), but uses manual `useState` + `requestId` ref instead of TanStack Query and reloads all 25 rows + all 4 counts after every status toggle, hide/restore, or delete.

---

## 4. PostgreSQL Schema Baseline (`public.book_listings` on `bvxilfcctwmgmrwrncvd`)

- **Columns (16):** `id (uuid PK)`, `owner_user_id (uuid)`, `title (text)`, `subject (text)`, `condition (text)`, `deal_type (text)`, `price_vnd (bigint nullable)`, `description (text)`, `seller_name (text)`, `contact (text)`, `image_path (text nullable)`, `image_paths (text[])`, `seller_avatar_url (text nullable)`, `status (text default 'AVAILABLE')`, `created_at (timestamptz default now())`, `updated_at (timestamptz default now())`. *(Note: Code queries `is_hidden` in `admin/books/page.tsx` and `relatedBooks.ts` with missing-column fallback where noted; live `book_listings` currently has `row_count = 7` and does NOT have `sync_seq` or `deleted_at`.)*
- **Indexes (4):** `book_listings_pkey (id)`, `book_listings_created_idx (created_at DESC)`, `book_listings_owner_idx (owner_user_id)`, `book_listings_status_idx (status)`.
- **Triggers:** None (`0` triggers — `updated_at` is NOT auto-maintained server-side on `UPDATE`).
- **RLS Policies (4):**
  - `book_listings_read` (`SELECT`, `{authenticated}`, `true`)
  - `book_listings_own_insert` (`INSERT`, `{authenticated}`, `owner_user_id = (SELECT auth.uid())`)
  - `book_listings_own_update` (`UPDATE`, `{authenticated}`, `owner_user_id = (SELECT auth.uid())`)
  - `book_listings_own_delete` (`DELETE`, `{authenticated}`, `owner_user_id = (SELECT auth.uid())`)
