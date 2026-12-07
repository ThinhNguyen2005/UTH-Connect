# KAN-190: data contracts checkpoint

Date: 2026-12-07. Branch: feature/kan190-web-ssr-type-audit.
Tested source: changes included with this report, parent 952db9f7.
Status: PARTIAL; not final acceptance.

## Changes

- Explicit EventDetail, HousingDetail, NotificationListItem and selected profile row types replace any state in event detail, housing detail, notifications and admin users. Supabase return generics describe the selected row contracts. Event updater callback infers its parameter from typed state.
- Contracts were checked against initial event/profile/notification schema, housing schema rebuild and public contact restoration migrations. No runtime schema or RLS policy was changed.
- Housing phone copying now guards an absent post; its map URL handles a missing destination. Admin student-ID callback passes an empty string for missing IDs, retaining the existing handler validation.
- Registration accepts unknown and validates the optional string/null fields before existing required-email/password, domain and student-ID checks or signUp. Malformed metadata cannot reach string trimming. Additional unrelated fields remain ignored as before.
- Housing image deletion accepts the SDK's public storage/rpc capabilities rather than any. Existing expected-origin checks still inspect supabaseUrl when present; caught URL errors are narrowed to Error before accessing their message. Image-first deletion, incomplete-delete checks and RPC order are unchanged.

## Executed validation

Temporary Node 26.14.0/npm 11.21.3, lockfile dependencies; commands in web/.

| Command | Result | Exit |
|---|---|---|
| npx tsc --noEmit | PASS | 0 |
| npm run lint | No ESLint warnings or errors | 0 |
| node --test (all *.test.cjs and *.test.mjs files) | 93 passed, 0 failed/skipped/cancelled | 0 |
| npm run build | PASS; 32/32 pages generated; four required SSR routes remain dynamic | 0 |
| TypeScript AST traversal over all web/src .ts/.tsx | 18 -> 10 explicit any keywords | 0 |
| git diff --check | PASS before commit | 0 |

Two new registration-input tests cover valid/optional metadata, null/array/primitive input, incorrect field types and inherited malformed fields. Existing housing tests cover origin mismatch, image-first deletion, failure preservation and incomplete/retried deletion. Existing auth/role regression tests remain green. Tests emit the existing Node module-type warning.

Build uses public placeholder Supabase settings. Live registration, profile modification, storage deletion, RLS and role-account acceptance were NOT RUN. Type declarations describe repository schema and do not constitute validation of a remote database's current schema.

## Remaining findings

Explicit any remains only in admin/books (5) and admin/moderation (5), both overlapping another contributor's open PR at the last remote audit. Recheck current PR/files before proceeding; this is pending coordination, not a completed type audit.

New code-review finding to fix next: events/[id]/page.tsx load() sets registered only inside if(user?.id), with no logout reset or response-generation check. An old user's registration response can update state after a session/event switch. The join response similarly needs scoping to the active event/session. This behavior was found in existing code while applying types; it is NOT fixed by this checkpoint and needs a regression test and implementation change.

Follow-up: the finding above was reproduced and fixed locally in [event detail session regression](2026-12-07-event-detail-session.md), with seven regression cases and 100 passing web tests. Live browser/account acceptance remains NOT RUN.

Other outstanding KAN-190 requirements remain: admin reports extraction, live SSR/browser/session validation, SQL migration/history checks, cross-task integration, documentation and external evidence. No push, production mutation or Jira transition was performed.
