# P06 — PostgreSQL Delta Sync, Tombstones & Realtime Feasibility Study

- **Status:** `COMPLETE (DESIGN & LOCAL PGLITE FEASIBILITY VERIFIED; PRODUCTION MIGRATION DEFERRED PENDING APPROVAL)`
- **Evidence Harness:** `supabase/tests/book_delta_sync_feasibility.test.mjs` (local PGlite WASM PostgreSQL; **zero** production migrations added under `supabase/migrations/`, **zero** Room Gradle dependencies added).
- **Decision Reference:** [DECISIONS.md](../DECISIONS.md) (`ADR-004`, `ADR-006`, `ADR-007`).

---

## 1. Purpose
Evaluate whether cross-device incremental delta synchronization and persistent local SQLite/Room storage are justified for UTH Connect beyond the `P02` + `P03` pilot (mutation-response ID reconciliation + keyset/server pagination + pull-to-refresh + epoch-scoped memory caches), and specify a lossless PostgreSQL synchronization design across all **15 failure modes** required before approving any DB migration.

---

## 2. Deep Analysis of All 15 Synchronization Mechanics & Failure Modes

### 2.1 PostgreSQL Transaction Isolation (`READ COMMITTED`)
PostgREST requests in Supabase run under `READ COMMITTED` by default. Each `SELECT` sees all transactions committed **before that statement started** — it does **not** pause for older in-flight transactions holding earlier sequence values or timestamps.

### 2.2 Sequence Allocation Order vs. Transaction Commit Order (Empirically Proven in PGlite)
- `nextval()` / `BIGSERIAL` / `IDENTITY` columns increment **outside transaction rollback/commit serialization** at statement execution time.
- **Concrete Counterexample (`Scenario #15`):**
  1. `T1` begins (`INSERT ...`, gets `naive_seq = 100`) and uploads storage metadata or waits on lock.
  2. `T2` begins (`INSERT ...`, gets `naive_seq = 101`) and commits first.
  3. Client polls `WHERE naive_seq > 99` -> sees only `101`, advances client cursor to `101`.
  4. `T1` commits `naive_seq = 100`.
  5. Next client poll asks `WHERE naive_seq > 101` -> **`100` is permanently missed!**
- **Empirical Verification:** `supabase/tests/book_delta_sync_feasibility.test.mjs` reproduced this exact missing-row anomaly on PostgreSQL WASM and verified that `pg_current_xact_id()` (`xid8`) + `pg_snapshot_xmin(pg_current_snapshot())` horizon eliminates missed commits.
- **Why `(updated_at, id)` Also Fails:** `now()` / `transaction_timestamp()` returns **transaction start time**, not commit visibility time; `clock_timestamp()` can drift backward across NTP skew. Both share the same late-commit hole.

### 2.3 Cursor Consistency & Concurrent Transactions (`xid8` Horizon)
A lossless commit-order cursor uses PostgreSQL's 64-bit monotonic transaction ID (`xid8`, non-wrapping across server lifetime in PostgreSQL 13+):
- Every `INSERT`/`UPDATE` writes `commit_xid = pg_current_xact_id()` (trigger or default) — **Wait:** even `pg_current_xact_id()` is assigned when a transaction first modifies data, so an older open `xid8` could still commit after a younger `xid8`!
- **Therefore**, the server MUST compute a safe upper-bound watermark:
  ```sql
  safe_horizon := coalesce(pg_snapshot_xmin(pg_current_snapshot()), pg_current_xact_id());
  ```
  Wait: `pg_snapshot_xmin(pg_current_snapshot())` equals the oldest **still-active uncommitted** `xid8`! Returning changes strictly in `(since_xid, safe_horizon]` (or advancing client cursor strictly below `xmin` — `xmin - 1` when active writers exist) guarantees **no earlier in-flight transaction can commit behind the returned cursor**!
  *(Alternative at PostgreSQL infra level: `track_commit_timestamp = on` + `pg_xact_commit_timestamp()`, though Supabase managed DB may not guarantee user access to `track_commit_timestamp`, making `xid8` + `pg_snapshot_xmin()` portable and RLS-friendly.)*

### 2.4 Snapshot-to-Delta Handoff
If Page 1 snapshot is read without recording a watermark, writes occurring between snapshot read and delta poll #1 are lost.
- **Safe Pattern:** Wrap initial snapshot RPC in a `REPEATABLE READ` read-only transaction (`BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY`):
  1. Capture `snapshot_horizon := pg_snapshot_xmin(pg_current_snapshot())::text` from the SAME snapshot.
  2. Read initial rows visible to that snapshot.
  3. Subsequent delta syncs pass `since_xid = snapshot_horizon` -> **zero gap and zero double-miss at handoff**.

### 2.5 Hard Deletion vs. Soft Deletion & Tombstone Retention
- Under **hard deletion**, once PostgREST/SQL executes `DELETE FROM book_listings`, the row is gone: `SELECT ... WHERE updated_at > cursor` never sees it, and Supabase Realtime `postgres_changes` under RLS emits **only the primary key** in `old` (never knowing whether the deleted row belonged to a student's filtered view without client lookup, and leaking existence or dropping when WebSocket is disconnected).
- **Tombstone Log Design:** Maintain `book_listing_tombstones(listing_id uuid PK, deleted_xid xid8, deleted_at timestamptz)` written via `AFTER DELETE` trigger, pruned via scheduled job (e.g., `pg_cron`) after **`TTL = 14 days`**.
- **Soft Delete Trade-off:** `deleted_at IS NOT NULL` clutters every public `SELECT`/index/RLS predicate unless hidden behind views; keeping a tiny separate tombstone table keeps `book_listings` partial indexes clean.

### 2.6 Cursor Expiration & `resync_required`
If a device returns offline after `> 14 days` (tombstone retention window expired), a delta poll could miss hard deletes purged from `book_listing_tombstones`.
- Store oldest retained watermark `min_retained_xid` in metadata table.
- If `since_xid < min_retained_xid`, delta RPC returns `{ resync_required: true, upserts: [], removed_ids: [] }` -> client clears local store/cursor and fetches a fresh paginated snapshot cleanly!

### 2.7 RLS Visibility Transitions & Permission Revocation
- **Hidden/Unpublished Transition (`Scenario #14`):** When Admin hides a listing (`is_hidden = true`), the row is NOT deleted in DB, yet **disappears under Student RLS**. If delta RPC uses naive `SELECT ... WHERE is_hidden = false`, students never hear that the listing was hidden and retain a zombie card!
- **Required Solution:** Verified in `book_delta_sync_feasibility.test.mjs`:
  - Delta RPC emits rows transitioning out of the caller's visibility window (e.g. `is_hidden = true` or `owner` private scope) into **`removed_ids`** for non-admin callers, while admins continue receiving them in `upserts` (`removed_ids` only contains hard tombstones).
  - If user role/permissions change or HTTP `401`/`403` occurs, Layer 0 (`SessionCacheCoordinator` on Web / `SupabaseBookListingRepository.clearSession()` on Android) immediately invalidates all caches and resets cursors.

### 2.8 Partial Delta Responses, Idempotent Replay & Atomic Client Cursor Advancement
- **Network Interrupt / Paged Delta (`Scenario #16`):** If a multi-page delta sync (e.g., 80 changes in 2 batches of 50) fails after Batch 1, advancing `sync_cursor` after Batch 1 permanently drops Batch 2!
- **Required Rules:**
  1. Server returns `has_more` + intermediate cursor OR delivers bounded batch within single sync response.
  2. Client NEVER advances persisted `sync_cursor` until ALL `upserts` (idempotent `INSERT ... ON CONFLICT DO UPDATE`) AND `removed_ids` (`DELETE WHERE id IN (...)`) commit inside **one atomic local database transaction** (e.g., Room `@Transaction`).
  3. On crash mid-apply before cursor commit, replaying the exact `since_xid` is 100% idempotent (`Map.put` / SQL upsert & delete).

### 2.9 Realtime Disconnects & Scaling Bottlenecks
- Per Supabase official docs (Context7 verified): `postgres_changes` runs on a single thread in Realtime Server and issues **1 RLS authorization check query per subscriber per row change** (`1,000` active students × `1` edit = `1,000` extra DB reads for a single listing update!), and loses events silently during mobile backgrounding or Wi-Fi/5G handoff.
- **Required Pattern:** Do **NOT** attach `postgres_changes` directly on `book_listings` to all student clients. Treat Supabase **Broadcast** (triggered server-side or via lightweight notification channel) strictly as a **debounced invalidation wake-up trigger** paired with pull reconciliation on reconnect / foreground resume (`Scenario #12`).

### 2.10 Multi-Device Consistency (`Scenario #13`)
When Phone A (Android) and Browser B (Web) edit the same listing concurrently:
- Mutation responses always return the authoritative Postgres row (`Prefer: return=representation` / `.select(...)`).
- Optimistic version/etag guard (`If-Match` / `version = expected_version` on `PATCH`) rejects stale overwrites with `409 Conflict` / 0-row array so the second device reconciles from server truth before re-applying user edits.

---

## 3. Architecture Options Comparison

| Criteria | **Option A: Current Pilot (`P02` + `P03`)** (In-memory ID cache + keyset/offset pagination + pull-to-refresh) | **Option B: Lightweight Delta RPC + In-Memory Cache** (`xid8` cursor + tombstones + on-resume delta poll) | **Option C: Full Offline-First Room + Delta Sync + Broadcast** (`androidx.room` + `xid8` RPC + tombstones + Broadcast trigger) |
| :--- | :--- | :--- | :--- |
| **Schema / Dependencies Needed** | **None** (`0` migrations, `0` new deps) | New SQL migration (`xid8` column/trigger, `book_listing_tombstones`, cron cleanup, RPC) | Option B migrations + `androidx.room` + SQLite PII purge on logout/revocation |
| **Current Pilot Impact (`500` listings)** | **-97.9% rows/bytes** vs baseline; `0` reload on non-structural edits | Marginally smaller pull-to-refresh payload when 2/500 changed (`2` rows vs `25` page-1 rows) | Offline cold-start persistence + instant cached render on airplane mode |
| **Live Dataset Scale (`bvxilfcctwmgmrwrncvd`)** | Currently `7` live rows (`25/page` already covers 100% in 1 request; at `500` rows saves 97.9%) | Overkill until daily churn & multi-device concurrency justify tombstone/trigger maintenance | Over-engineered unless product requires full offline browsing across app kills |
| **Operational & Bug Risk** | Very low (`0` trigger lock overhead, zero local SQLite leak risk) | Moderate (tombstone cleanup job, cursor expiry resets, migration maintenance) | High (Room schema migrations, cross-user SQLite wipe guarantees, clock/sync edge cases) |

---

## 4. Recommendation
**Adopt Option A (`P02` + `P03` + `P04`) for immediate Production Staging/Release.**
- With **-97.9%** reduction in rows/payload on 500 listings (`2,502 -> 52` rows; `1.11 MB -> 23.1 KB`) and **0 full-table reloads** on entity edits, Option A solves 100% of the measured bandwidth, UI flicker, and security isolation bottlenecks without adding SQL triggers, tombstone cron jobs, or `androidx.room` local PII attack surface.
- **Re-evaluate Option B (and Option C if offline cold-start becomes a requirement) ONLY when:**
  1. Active catalog exceeds `>= 1,000` concurrent active listings or pull-to-refresh churn causes measurable server load, AND
  2. Product explicitly approves adding server-side `updated_at` / `xid8` triggers, `is_hidden` RLS column alignment, and a tombstone retention cron (`pg_cron`), AND
  3. Staging verification tests concurrent multi-writer transactions (`T1/T2`), tombstone expiry recovery, and Room logout wipe.

---

## 5. Verification Evidence
- Executed `PGLITE_ROOT=...\@electric-sql\pglite node --test supabase/tests/book_delta_sync_feasibility.test.mjs` -> **`2/2 PASS`**:
  1. `Scenario #15`: Empirically proved `naive_seq` misses slow-committing `T1` (`0` rows after advancing to `101`), while `xid8` / `pg_snapshot_xmin(pg_current_snapshot())` captures both `T2` and `T1`.
  2. `Scenario #14, #16 & #13`: Empirically verified `is_hidden = true` emits `removedIds` for students while remaining in `upserts` for admins, and crashed partial apply replays idempotently from unadvanced cursor to final convergence.
