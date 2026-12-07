# KAN-190: event detail session regression

Date: 2026-12-07. Repository: ThinhNguyen2005/UTH-Connect.
Branch: feature/kan190-web-ssr-type-audit. Tested source: this commit's changes over dfe7df21.
Status: local regression fixed; overall KAN-190 remains PARTIAL.

## Finding and fix

The event detail page retained registration state after logout. Delayed event, registration or join responses could update a different account/event. Two clicks before React committed busy state could submit two join RPCs.

Each load now resets transient state and owns a request generation. Responses and errors only update their current generation. Cleanup invalidates pending work; the rendered scope hides previous data immediately when the route or identity changes. Joining uses an immediate ref lock and only updates the matching event. Failed loading offers retry and rejected requests release busy/loading state.

Files: web/src/app/events/[id]/page.tsx and web/eventDetailSession.test.cjs. No database schema, RPC, role permissions or RLS changes.

## Executed validation

Windows; temporary Node 26.14.0/npm 11.21.3; commands run in web/ with lockfile dependencies.

| Command | Result | Exit |
|---|---|---|
| node --test eventDetailSession.test.cjs, first four tests before fix | 4 failed, reproducing logout, stale registration, stale join and duplicate join | 1 |
| Same first four tests after fix | 4 passed | 0 |
| npx tsc --noEmit | PASS | 0 |
| npm run lint | No ESLint warnings or errors | 0 |
| node --test --test-reporter=dot (all *test.* files) | 100 passed, no failures; includes 7 event detail tests | 0 |
| npm run build | PASS; 32/32 pages generated; /, /books, /events, /housing dynamic | 0 |
| git diff --check | PASS | 0 |

The seven regression cases execute the real page component with controlled hook and Supabase mocks: logout reset, stale registration, stale join, duplicate clicks plus rejected join, stale event response, failed load and retry, and successful current-event registration.

Build uses nonsecret placeholder public Supabase settings. Live browser identity invalidation, account switching, backend authorization and real registration were NOT RUN. These local tests do not constitute live RLS or end-to-end acceptance. No push, production operation or Jira status change.
