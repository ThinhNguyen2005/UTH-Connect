# KAN-190: housing SSR checkpoint

Date: 2026-12-07. Repository: ThinhNguyen2005/UTH-Connect.
Branch: feature/kan190-web-ssr-type-audit. Tested changes are included with this report, parent ee22943c.
Status: implementation tested locally; live browser/Supabase acceptance NOT RUN. KAN-190 remains PARTIAL.

## Implementation

- /housing now loads initial listings in an async Server Component using a fresh cookie-bound Supabase client and force-dynamic rendering. It uses the existing anon key/session setup, not a service-role key.
- The campus filter is a URL query parameter. Only CS1_QUANG_TRUNG, CS2_THU_DUC and CS3_TO_KY are accepted; missing, array or unexpected input defaults to ALL before a query is built. Queries retain status=OPEN, descending creation order, the existing profile join and legacy campus aliases.
- HousingListings receives initial rows, generic error, verified user ID and selected campus. Campus links request server-filtered results. Cover image fallback, HTTPS image checks, image count, rent, amenities, labels and detail links are retained.
- No client mount query repeats the server query. Auth changes request a server refresh and hide data belonging to the previous session until matching props arrive. Subscription cleanup is present.
- A server error remains visible even if user verification fails while the browser session is signed in. A regression test was observed failing before that fix and passing afterward.
- Shared housing types and query functions replace the previous page-local type and client fetch effect. The existing housing test harness now executes the actual shared query and renders the moved component; its assertions were preserved. Production admin/detail files were not changed.

## Actual validation

Temporary Node 26.14.0/npm 11.21.3; existing lockfile dependencies. Commands run in web/.

| Command | Result | Exit |
|---|---|---|
| npx tsc --noEmit | PASS after component extraction correction | 0 |
| npm run lint | No ESLint warnings or errors | 0 |
| node --test housing.test.cjs | 28 passed, 0 failed/skipped/cancelled | 0 |
| node --test housingSsr.test.cjs before error-state correction | 2 passed, 1 failed at missing error display | 1 |
| node --test (all *.test.cjs and *.test.mjs), after final correction | 84 passed, 0 failed/skipped/cancelled | 0 |
| npm run build, after final correction | PASS, including lint/type checking; 32/32 generated; dynamic `ƒ /housing` | 0 |
| git diff --check | PASS before commit | 0 |

The initial extraction script encountered a newline-boundary mismatch, caught by TypeScript TS1005; the component was regenerated from the committed source and typechecked successfully. Tests emit the existing Node MODULE_TYPELESS_PACKAGE_JSON warning. No lint rule or assertion was disabled to obtain these results.

Three new tests cover campus input/OPEN/legacy filter behavior and query errors; per-request server client/data isolation; and session changes, no initial duplicate refresh, old-row hiding, failed verification error display, new props and subscription cleanup. Existing housing tests still cover images, Zalo, details, admin rendering and storage deletion logic.

Build uses process-local public placeholder Supabase settings. It verifies compilation and route configuration, not real credentials, RLS enforcement or live data. The new tests use mocked clients/session callbacks and React server markup. Actual browser navigation, hydration, desktop/mobile behavior and authorized account switching still require QA verification.

## Remaining scope

/books and /housing now have server initial loading locally. / and /events still require SSR. Remaining explicit any cleanup, admin reports extraction, database history/migration validation, live QA, KAN-201 integration, documentation and external Jira/GitHub/Firebase acceptance remain open. No push or production/shared database changes were performed.
