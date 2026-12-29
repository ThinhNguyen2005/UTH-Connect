# Checkpoint

- Baseline inspected and pinned by tree. Existing PR is draft.
- Work packages active: WP1 server, WP2 routing, WP3 grounding, WP4 clients, WP5 held-out acceptance and verification.
- Real hosted staging not provisioned/approved. No production mutation, actual model call or real device check. Do not use unrelated Supabase project. Final gate remains BLOCKED pending evidence.

## Integrated candidate evidence

- WP1: versioned explicit provider permission, independent opt-in flags, legacy deterministic-only, categorical gap telemetry and request status/latency. Identifiable-canary and independent consent tests passed. No blanket guarantee of anonymization, no live provider calls.
- WP2: 206/206 focused fixture tests passed, including edits/negation and tuition current/year ambiguity. Handler holdout negative correction passed without DB/provider query. Unknown semantic exclusions ask for clarification.
- WP3: 25/25 focused fixtures and 4/4 local PGlite SQL tests passed, including actual handler backed by in-process PostgreSQL engine and RLS role fixture, not hosted Supabase Auth. Approved debt restriction, withdrawal, conflicting source outside top five, existing reviewed 36 rows.
- WP4: Web full 338/338 + TypeScript passed (callback-based React and mocked transport, not real browser/device). Android source tests written; Gradle wrapper 9.9.1 could not download distribution (network unreachable) before compilation. Static/CI/Android acceptance must be run on candidate.
- WP5: Deno runtime integration 1/1 passed with local fixture HTTP transport (not real Supabase service). Combined Node/PGlite suite initially 500/501 with new fixture missing Content-Type; exact fixture corrected, targeted 4/4 passed. Final integrated rerun 503/503 passed after independent bare calendar-year and natural-fragment regressions (79/79 targeted tuition). Architecture and git diff checks passed. Guarded staging holdout mode dry-run passed; missing consent fails closed. No real staged auth, provider, production mutation, or device. No Docker/psql/ADB/Supabase CLI available here.
- Release gate: NO-GO, draft only. Need independent candidate review, CI, explicitly approved isolated staging, actual Auth→Edge→Postgres, Web/APK tests, accessibility/device, provider and operational acceptance. No historical gap data cleanup or production changes authorized.
- Independent review follow-up: bare 2027 in full tuition question no longer inherits latest 2026. Explicit academic-year choice required, and compatible natural scope fragments are accepted. Web now caps four completed prior turns plus current, preserves exact retry, rejects expired/newer mismatched context, and disables stale suggestions; targeted callback+typecheck passed; full Web rerun 338/338 + typecheck passed. Canonical deployment guide updated.
