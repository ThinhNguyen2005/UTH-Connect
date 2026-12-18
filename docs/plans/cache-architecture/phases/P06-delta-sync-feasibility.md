# P06 — PostgreSQL Delta Sync & Realtime Feasibility Study

## 1. Scope
Evaluate whether multi-device incremental delta sync and persistent offline storage (Room on Android) are justified for UTH Connect beyond mutation-response patching + keyset/server pagination (`P02`–`P03`), and specify an anomaly-free PostgreSQL synchronization protocol prior to any schema change.

## 2. Dependencies
- `P05` benchmark metrics (`500+` listings).
- Context7 verified Supabase Realtime docs (`postgres_changes` single-thread & RLS per-subscriber bottleneck, PK-only `DELETE` payload with RLS, WebSocket drop miss behavior vs. Realtime Broadcast).

## 3. Affected Files (Design-Only in P06; No Prod Migrations Without Approval)
- Architectural specification & SQL prototype tested strictly on local **PGlite** (`supabase/tests/`) if authorized.
- Updates to `DECISIONS.md` and `FINAL_REPORT.md`.

## 4. Critical Failure Modes to Analyze Explicitly
1. **Sequence Allocation vs. Commit Order Anomaly (PostgreSQL MVCC):** `nextval()` / `BIGSERIAL` allocates numbers at statement start, NOT commit time. Transaction T1 (`seq = 101`) committing AFTER T2 (`seq = 102`) causes a consumer polling `since_seq = 100` to observe `102`, advance cursor to `102`, and permanently miss `101`. *Candidate fixes:* `pg_current_xact_id()` (`xid8`) commit-horizon / commit-LSN gating or holding visibility behind `pg_snapshot_xmin(pg_current_snapshot())`.
2. **`updated_at` Clock & Hard-Delete Loss:** Client clocks drift (`Instant.now()`); even server `now()` returns transaction start time (`transaction_timestamp()`), repeating the MVCC commit-order gap and missing `DELETE`s / RLS-hidden rows (`is_hidden = true`).
3. **Tombstones, Soft-Delete & RLS Transitions:** Hard `DELETE` cannot be evaluated against owner/visibility RLS once gone; either soft-delete/tombstone table (`book_listing_tombstones(listing_id, deleted_at, xact_id)`) with TTL retention (`7–14 days`) OR `SECURITY INVOKER` delta RPC returning `{ server_horizon, resync_required, upserts, removed_ids }`. Also handle a listing transitioning from accessible -> `is_hidden = true` (must appear in `removed_ids` for regular students, while remaining visible in `upserts` for admins!).
4. **Snapshot-to-Delta Handoff & Cursor Expiration:** Page 1 snapshot + subsequent delta must share a consistent transaction horizon; expired cursors (older than tombstone retention TTL) or permission changes MUST return `resync_required = true` cleanly.
5. **Atomic Client Cursor Advancement:** Never persist `new_cursor` before local store/Room transaction commits (`Scenario #16`).
6. **Realtime Bottleneck:** Never subscribe 100+ mobile/web clients directly to `postgres_changes` on high-churn tables; treat Broadcast (server-emitted invalidation signal) as wake-up only, followed by delta reconciliation on reconnect (`Scenario #12`, `#13`).

## 5. Implementation Steps (Analysis Only Unless Approved)
1. Document quantified multi-device staleness pain vs. engineering/ops cost using `P05` data.
2. Evaluate 3 options: (A) Mutation patch + keyset/server pagination + pull-to-refresh only; (B) Option A + lightweight ETag / `sync_delta` RPC using `xid8` + tombstone log; (C) Full offline-first Room + delta RPC + Broadcast invalidation trigger.
3. Prototype concurrency anomaly test (`Scenario #15`) in local PGlite/Postgres design notes.
4. Present options & recommendation for explicit Product Owner sign-off before authoring any migration or adding `androidx.room`.

## 6. Acceptance Criteria
- All 15 topics in Section 6 analyzed with concrete SQL/MVCC mechanics and trade-offs.
- Zero unauthorized production schema migrations or Gradle dependencies added.

## 7. Test Cases
- Feasibility walkthrough against Mandatory Scenarios #12, #13, #14, #15, #16.

## 8. Rollback Strategy
Design/decision document only — zero runtime surface until explicitly approved for a future PR.

## 9. Verification Evidence
- *NOT RUN — awaiting `P01`–`P05` completion.*
