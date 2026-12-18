# P01 — Security & Session Isolation (PR #223 Remediation)

## 1. Scope
Eliminate cross-account, cross-role, late-response, and persistent browser-storage leaks across Web Admin briefings, Housing Moderation triage badges, Refine/TanStack Query v4 client caches, and cross-tab sessions. Delivered as an independent security PR (`fix/cache-session-isolation`).

## 2. Dependencies
- `origin/main` @ `c456af7e` (PR #223 baseline)
- Context7 verified APIs: `@tanstack/query-core@4.44.0` (`queryClient.cancelQueries()`, `queryClient.clear()`, `queryClient.getMutationCache().clear()`).

## 3. Affected Files
- **New:** `web/src/utils/sessionCacheCoordinator.ts`, `web/sessionCacheIsolation.test.cjs`
- **Modified:**
  - `web/src/features/admin-briefing/clientCache.ts`, `model.ts`, `service.ts`, `components/AdminBriefingCard.tsx`
  - `web/src/app/api/admin/assistant/briefing/route.ts`
  - `web/src/features/moderation-triage/useModerationTriageQueue.ts`
  - `web/src/utils/refineSessionSync.ts`
  - `web/src/components/RefineWrapper.tsx`
  - `web/src/providers/auth-provider.ts`
  - `web/src/app/admin/page.tsx`, `web/src/app/admin/reports/page.tsx`, `web/src/features/system-monitoring/components/SystemMonitoring.tsx`
  - `web/adminBriefing.test.cjs`, `web/moderationTriage.test.cjs`, `web/refineSessionSync.test.cjs`, `web/auth-provider.test.mjs`

## 4. Risks
- Breaking existing regex/source assertions in `web/uth-auth.test.mjs` (`assert.doesNotMatch(authProviderSrc, /error\?\.status\s*===\s*403/)`) or `web/roles.test.cjs`.
- Breaking `auth-provider.test.mjs` ESM import hooks if `@/utils/sessionCacheCoordinator` alias is omitted.
- Re-introducing stale UI flash on `AdminGuard` if logout timing shifts.

## 5. Implementation Steps
1. Create `sessionCacheCoordinator.ts` with monotonic `generation`, `{ userId, authScope }`, synchronous invalidation listeners, legacy `localStorage` purge, and `BroadcastChannel` + `storage` cross-tab invalidation.
2. Remove `localStorage` writes from `admin-briefing/clientCache.ts`; bind in-memory entries to `{ generation, userId, authScope, inputSignature }` and auto-scrub `uth_admin_briefing_cache_v1`.
3. Key server `briefingCache` (`admin-briefing/service.ts`) by `actorScope`, `actorId`, and SHA-256 of `contextData`.
4. Update `AdminBriefingCard.tsx` + callers (`/admin`, `/admin/reports`, `SystemMonitoring.tsx`) to pass `dataSignature`, verify `isSessionEpochCurrent` on resolve, clear state immediately on `401`/`403` and session invalidation, and surface stale badge when input digest changes.
5. Epoch-tag `clientTriageCache` in `useModerationTriageQueue.ts`, clear synchronously on session invalidation, drop un-aborted late responses from stale epochs, and revoke on `401`/`403`.
6. Upgrade `refineSessionSync.ts`, `RefineWrapper.tsx`, and `auth-provider.ts` to call `invalidateSessionCaches`, `cancelQueries()`, `queryClient.clear()`, and live role downgrade sync (`syncSessionOwner`).

## 6. Acceptance Criteria
- Privileged admin briefings never persist in `localStorage`.
- Switching `A -> B` or signing out wipes all React Query keys, client briefing cache, and moderation triage cache synchronously.
- An un-aborted in-flight Account A promise resolving after Account B logs in cannot repopulate UI or memory caches.
- `403` permission revocation or live DB role downgrade immediately clears confidential caches.
- Cross-tab logout/revocation invalidates sibling tabs cleanly.

## 7. Test Cases
- `web/sessionCacheIsolation.test.cjs` (Scenarios #1, #2, #3, cross-tab `storage`/`BroadcastChannel`).
- `web/adminBriefing.test.cjs` (zero `localStorage`, legacy scrub, late epoch drop, `403` clears `prev.data`, input digest invalidation).
- `web/moderationTriage.test.cjs` (account isolation, late `GET`/`POST` epoch rejection, `403` cleanup).
- `web/refineSessionSync.test.cjs` (full `queryClient.clear()` + late query sweep).
- `web/auth-provider.test.mjs` (`logout()` + `resolveAuthProviderError(403)` cache purge).

## 8. Rollback Strategy
Revert the `fix/cache-session-isolation` PR commit; all changes are confined to client/API route cache coordinators with zero DB migrations.

## 9. Verification Evidence
- `node scripts/architecture-check.mjs` -> `PASS: All architecture, token, i18n, docs, and secret hygiene checks passed.`
- `node --test scripts/architecture-check.test.mjs scripts/agent-quality.test.mjs` -> `11/11 PASS`
- `web`: `npm run typecheck` (`0` errors)
- `web`: `npm run lint` (`No ESLint warnings or errors`)
- `web`: `npm test` -> **`287/287 PASS`** (`sessionCacheIsolation.test.cjs`, `adminBriefing.test.cjs`, `moderationTriage.test.cjs`, `refineSessionSync.test.cjs`, `auth-provider.test.mjs`, and full existing suite)
- `web`: `npm run build` -> **`36/36` routes built cleanly** (`Compiled successfully`, `Middleware 88.3 kB`)
- `node scripts/agent-quality.mjs dslop` -> manually reviewed all Phase 1 signals (all new `catch` blocks are restricted-storage/BroadcastChannel best-effort cleanup guards).
- Independent Security PR [#224](https://github.com/ThinhNguyen2005/UTH-Connect/pull/224) (`fix/cache-session-isolation` @ `76f80d1d`) CI checks **ALL PASS**: `Build & Unit Test`, `Detekt & Spotless Check`, `PR validation`, `Typecheck, Lint, Test & Build`, `Unit Test Results`, `Vercel`, `Vercel Preview Comments`. Local Web test count: **`294/294 PASS`**, including Round 1 hardening (`ModerationTriagePanel` / `/admin/moderation` / `initialHydration`, `authScope` check in `isSessionEpochCurrent`) and Round 2 (`P01-R2`): `authRevocationFence` fencing async `check`/`getPermissions`/`getIdentity` across account switches & role downgrades in `auth-provider.ts`, plus `broadcastSeq`/`eventId` deduplication and `broadcast: false` loop prevention across two concurrent Admin tabs in `sessionCacheCoordinator.ts` (`auth-provider.test.mjs`, `sessionCacheIsolation.test.cjs`).
