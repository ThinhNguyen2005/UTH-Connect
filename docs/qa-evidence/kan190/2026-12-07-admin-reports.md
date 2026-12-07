# KAN-190: reports extraction and export errors

Date: 2026-12-07. Repository: ThinhNguyen2005/UTH-Connect.
Branch: feature/kan190-web-ssr-type-audit. Tested source: this commit's changes over 6f46ba4b.
Status: local implementation verified; live admin acceptance NOT RUN.

## Changes and findings

- The reports route now has 270 lines. AttendanceReport (96 lines) owns its panel markup; adminReports (245 lines) owns query-to-CSV conversion; downloadReportCsv (16 lines) owns the browser download. Search and selected-event state remain in the page so switching tabs preserves them. Existing four tabs, five export types, filters, file names, columns, formula escaping, UTF-8 BOM and AdminLayout remain.
- Previously every export ignored Supabase errors and reported success with empty data; a rejected request could leave exporting stuck. Export helpers now reject errors, the page shows a generic failure without downloading partial data, and finally releases the synchronous duplicate-export lock. Loading events has error/retry and cleanup protection; attendance distinguishes loading and empty results.
- Profile export previously read full_name/department, absent from the profiles schema in 20261103000000_init_uth_connect.sql. It now selects display_name/faculty and the other required fields explicitly.
- Existing CSV escaping is reused from attendanceCsv.ts. Blob URLs and the temporary anchor are cleaned even if clicking fails.

## Validation

Windows; Node 26.14.0/npm 11.21.3; commands in web/.

| Command | Result | Exit |
|---|---|---|
| npx tsc --noEmit | PASS | 0 |
| npm run lint | No warnings/errors | 0 |
| node --test adminReports.test.cjs | 7 passed, 0 failed/skipped/cancelled | 0 |
| node --test --test-reporter=spec (all *test.* files) | 107 passed, 0 failed/skipped/cancelled | 0 |
| npm run build | PASS; 32/32 pages generated | 0 |
| git diff --check | PASS | 0 |

New cases cover all seven query failure paths (both attendance queries, four other exports and event loading), event scoping, attendance matching, profile columns, report row values/filenames, formula escaping, BOM, download cleanup, panel search/loading/empty state, duplicate export prevention and recovery after rejection. The page test executes its real handler through rendered component props with mocked I/O.

Build uses nonsecret public placeholder Supabase settings. Browser downloads with real accounts, responsive device inspection, live RLS, large remote datasets and backend role acceptance remain NOT RUN. No service-role key, RPC or database policy was added or changed.

## PR overlap

PR #129 changes report tab classes/type attributes and the events/users card responsive classes. This extraction deliberately leaves those tab/card blocks in the route; the reviewed PR changes can still be applied there. No PR #129 code was copied wholesale, no branch of another contributor was edited, and no conflict-free integration is claimed. Keep both that responsive work and these export fixes when integrating after review.

Overall KAN-190 still requires SQL migration/history execution, live SSR/session/RLS/browser checks, cross-task integration and final evidence. No push or Jira transition.
