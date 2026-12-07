# KAN-190: events SSR checkpoint

Date: 2026-12-07. Branch: feature/kan190-web-ssr-type-audit.
Tested source: changes included with this report, parent b41eefca.
Status: implemented and tested locally; live browser/Supabase/QR acceptance NOT RUN. KAN-190 remains PARTIAL.

## Implementation and behavior

- /events now loads its initial data in an async Server Component with force-dynamic and a new cookie-bound Supabase client per request. The existing anon key/session model remains; no service-role credentials are used.
- Query fields have an explicit EventListItem contract, checked against events schema fields in 20261103000000_init_uth_connect.sql. Filters retain PUBLISHED, future start_at, open/null registration_deadline, campus and ascending start time.
- Campus comes from URL searchParams, normalized to CS1/CS2/CS3 or ALL before querying. Arrays and unexpected values cannot enter the query filter.
- Registrations are queried only for the UID returned by server auth.getUser(), with status REGISTERED. Guests make no registrations query. Query failures produce a visible retry state rather than silently appearing as empty data/no tickets.
- EventsList renders the initial data without repeating a mount query. Session changes hide old rows/ticket badges, close the QR scanner and request fresh server data. Cached identity from a different UID cannot show organizer controls. The existing QR component and role rules remain; successful check-in triggers server refresh.
- The existing Vietnam timezone for displayed event dates is retained.
- Removed the list state's explicit any; AST traversal of all .ts/.tsx files in web/src reports 22 -> 21 keywords.
- Fixed two missing-diacritic strings found during inspection: the new event retry label and the book reload fallback introduced during earlier component extraction. Cause was PowerShell's US-ASCII pipeline encoding for injected script literals. Direct UTF-8 patches restored both strings; source search across the moved book/housing/event components found no remaining instances of that corruption pattern. The event UI test asserts the correctly accented retry label.

## Executed validation

Environment: temporary Node 26.14.0/npm 11.21.3 and existing lockfile packages. Commands run from web/.

| Check | Outcome | Exit |
|---|---|---|
| npx tsc --noEmit | PASS | 0 |
| npm run lint | No ESLint warnings/errors | 0 |
| node --test (all *.test.cjs and *.test.mjs files) | 87 passed, 0 failed/skipped/cancelled | 0 |
| node --test eventsSsr.test.cjs after adding registration-query failure assertion | 3 passed, 0 failed/skipped/cancelled | 0 |
| npm run build | PASS; 32/32 generated pages; route table shows dynamic `ƒ /events`, `ƒ /books`, `ƒ /housing` | 0 |
| git diff --check | PASS before commit | 0 |

New tests execute query/filter logic with mocked clients, server-page invocation with separate users, and React markup/session callbacks. They cover guest ticket omission, UID/status filters, registration failure propagation, campus validation, server error redaction, no initial refresh, ticket/scanner hiding on logout, organizer controls and refresh after check-in. They do not prove live backend RLS or camera playback/check-in.

Build uses temporary public placeholder Supabase settings; dynamic pages do not contact a real QA database during prerendering. Existing Node MODULE_TYPELESS_PACKAGE_JSON warnings remain during tests. No test gate or lint rule was disabled.

## Remaining scope

SSR for /; remaining 21 explicit any keywords; admin report component extraction and coordination with open work; database migration/history validation; browser hydration/account switching and QR testing with authorized accounts; KAN-201 integration; final documentation and Jira/GitHub/Firebase evidence. No push, deploy or shared database operation was performed.
