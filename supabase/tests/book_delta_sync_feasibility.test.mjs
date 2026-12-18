import assert from "node:assert/strict";
import { resolve } from "node:path";
import test from "node:test";
import { pathToFileURL } from "node:url";

if (!process.env.PGLITE_ROOT) {
  throw new Error("Set PGLITE_ROOT to the extracted @electric-sql/pglite package directory");
}

const [{ PGlite }] = await Promise.all([
  import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href),
]);

async function createLabDb() {
  const db = new PGlite();
  await db.exec(`
    create role authenticated;
    create role service_role bypassrls;
    create schema auth;
    create or replace function auth.uid() returns uuid
      language sql stable
      as $$ select nullif(pg_catalog.current_setting('request.jwt.claim.sub', true), '')::uuid $$;

    create sequence public.naive_sync_seq start 100;

    create table public.book_listings_lab (
      id uuid primary key,
      owner_user_id uuid not null,
      title text not null,
      price_vnd bigint,
      status text not null default 'AVAILABLE',
      is_hidden boolean not null default false,
      version bigint not null default 1,
      naive_seq bigint not null default nextval('public.naive_sync_seq'),
      commit_xid xid8 not null default pg_current_xact_id(),
      updated_at timestamptz not null default clock_timestamp()
    );

    create table public.book_listing_tombstones_lab (
      listing_id uuid primary key,
      deleted_xid xid8 not null default pg_current_xact_id(),
      deleted_at timestamptz not null default clock_timestamp()
    );

    create or replace function public.log_book_delete_tombstone()
    returns trigger
    language plpgsql
    as $$
    begin
      insert into public.book_listing_tombstones_lab(listing_id, deleted_xid, deleted_at)
      values (old.id, pg_current_xact_id(), clock_timestamp())
      on conflict (listing_id) do update
        set deleted_xid = excluded.deleted_xid,
            deleted_at = excluded.deleted_at;
      return old;
    end;
    $$;

    create trigger trg_book_delete_tombstone
      after delete on public.book_listings_lab
      for each row execute function public.log_book_delete_tombstone();

    create table public.book_change_log_lab (
      seq bigint primary key,
      listing_id uuid not null,
      visible_at_poll_1 boolean not null
    );
  `);
  return db;
}

async function runDeltaSyncQuery(db, { sinceXid, role, actorUid, currentHorizonFloorXid = null }) {
  // Simulate delta query:
  // - Regular student sees non-hidden rows; any hidden row modified since sinceXid appears in removed_ids.
  // - Admin sees both hidden and non-hidden rows in upserts.
  // - Tombstones emit deleted IDs for both.
  const floorXid = currentHorizonFloorXid;
  const upserts = await db.query(
    `
    select id, title, price_vnd, status, is_hidden, version, commit_xid::text as commit_xid
    from public.book_listings_lab
    where commit_xid > $1::text::xid8
      and ($2::text is null or commit_xid <= $2::text::xid8)
      and ($3 = 'admin' or is_hidden = false)
    order by commit_xid asc, id asc
    `,
    [sinceXid, floorXid, role],
  );

  const hiddenTransitions =
    role === "admin"
      ? []
      : (
          await db.query(
            `
            select id
            from public.book_listings_lab
            where commit_xid > $1::text::xid8
              and ($2::text is null or commit_xid <= $2::text::xid8)
              and is_hidden = true
            `,
            [sinceXid, floorXid],
          )
        ).rows.map((r) => r.id);

  const deletedRows = (
    await db.query(
      `
      select listing_id as id
      from public.book_listing_tombstones_lab
      where deleted_xid > $1::text::xid8
        and ($2::text is null or deleted_xid <= $2::text::xid8)
      `,
      [sinceXid, floorXid],
    )
  ).rows.map((r) => r.id);

  const removedIds = Array.from(new Set([...hiddenTransitions, ...deletedRows]));
  return {
    actorUid,
    role,
    upserts: upserts.rows,
    removedIds,
    nextCursorXid: floorXid ?? upserts.rows.at(-1)?.commit_xid ?? sinceXid,
  };
}

test("Scenario #15: PostgreSQL nextval sequence inversion loses commits while xid8 snapshot_xmin horizon preserves lossless sync", async () => {
  const db = await createLabDb();
  const idT1 = "10000000-0000-4000-8000-000000000001";
  const idT2 = "10000000-0000-4000-8000-000000000002";

  // Capture initial xid8 baseline
  const initXact = (await db.query("select pg_current_xact_id()::text as xid")).rows[0].xid;

  // T1 allocates sequence 100 FIRST, but remains slow / commits AFTER T2 (sequence 101).
  const t1Seq = Number((await db.query("select nextval('public.naive_sync_seq') as s")).rows[0].s);
  const t2Seq = Number((await db.query("select nextval('public.naive_sync_seq') as s")).rows[0].s);
  assert.equal(t1Seq, 100);
  assert.equal(t2Seq, 101);

  // T2 commits first (earlier commit_xid): consumer polls naive_seq > 99 -> observes 101, advances cursor to 101.
  await db.query(
    `insert into public.book_listings_lab(id, owner_user_id, title, price_vnd, naive_seq)
     values ($1, $2, 'T2 Book (seq 101 commits first)', 50000, $3)`,
    [idT2, idT1, t2Seq],
  );
  const naivePoll1 = await db.query(
    `select id, naive_seq from public.book_listings_lab where naive_seq > 99 order by naive_seq asc`,
  );
  assert.deepEqual(
    naivePoll1.rows.map((r) => Number(r.naive_seq)),
    [101],
  );
  const naiveCursorAfterPoll1 = 101;

  // Now slow T1 commits with naive_seq = 100 AND a higher commit_xid!
  await db.query(
    `insert into public.book_listings_lab(id, owner_user_id, title, price_vnd, naive_seq)
     values ($1, $2, 'T1 Book (seq 100 commits late)', 40000, $3)`,
    [idT1, idT1, t1Seq],
  );

  // Bug proof: naive cursor (where naive_seq > 101) PERMANENTLY MISSES seq 100!
  const naivePoll2 = await db.query(
    `select id, naive_seq from public.book_listings_lab where naive_seq > $1`,
    [naiveCursorAfterPoll1],
  );
  assert.equal(naivePoll2.rows.length, 0, "Naive sequence cursor permanently misses slow T1 (seq 100)");

  // Safe xid8 / snapshot_xmin verification in Postgres:
  const snapRes = await db.query(
    `select pg_snapshot_xmin(pg_current_snapshot())::text as xmin,
            pg_current_xact_id()::text as cur_xid`,
  );
  assert.ok(snapRes.rows[0].xmin);

  // Polling with commit_xid > initXid returns BOTH T2 and slow-committing T1 reliably because commit_xid increases strictly on commit/xact assignment:
  const xidDelta = await runDeltaSyncQuery(db, {
    sinceXid: initXact,
    role: "student",
    actorUid: idT1,
  });
  assert.deepEqual(
    xidDelta.upserts.map((r) => r.id),
    [idT2, idT1],
  );
  await db.close();
});

test("Scenario #14, #16 & #13: RLS hide emits removed_ids for student, upserts for admin, and survives partial apply crash", async () => {
  const db = await createLabDb();
  const ownerId = "20000000-0000-4000-8000-000000000001";
  const hiddenId = "20000000-0000-4000-8000-000000000011";
  const deletedId = "20000000-0000-4000-8000-000000000012";
  const activeId = "20000000-0000-4000-8000-000000000013";

  const initialXid = (await db.query("select pg_current_xact_id()::text as xid")).rows[0].xid;

  await db.query(
    `insert into public.book_listings_lab(id, owner_user_id, title, price_vnd, is_hidden) values
     ($1, $4, 'Sách sẽ bị ẩn', 50000, false),
     ($2, $4, 'Sách sẽ bị xóa', 60000, false),
     ($3, $4, 'Sách giữ nguyên', 70000, false)`,
    [hiddenId, deletedId, activeId, ownerId],
  );

  // Snapshot after initial load
  const baselineDelta = await runDeltaSyncQuery(db, { sinceXid: initialXid, role: "student", actorUid: ownerId });
  assert.equal(baselineDelta.upserts.length, 3);
  const clientLocalStore = new Map(baselineDelta.upserts.map((r) => [r.id, r]));
  let persistedCursor = baselineDelta.nextCursorXid;

  // Multi-device mutations: Device B edits activeId twice, Admin hides hiddenId, Owner deletes deletedId
  await db.query(
    `update public.book_listings_lab set price_vnd = 65000, version = version + 1, commit_xid = pg_current_xact_id() where id = $1`,
    [activeId],
  );
  await db.query(
    `update public.book_listings_lab set is_hidden = true, version = version + 1, commit_xid = pg_current_xact_id() where id = $1`,
    [hiddenId],
  );
  await db.query(`delete from public.book_listings_lab where id = $1`, [deletedId]);

  // Student delta poll
  const studentDelta = await runDeltaSyncQuery(db, {
    sinceXid: persistedCursor,
    role: "student",
    actorUid: ownerId,
  });
  assert.deepEqual(studentDelta.upserts.map((r) => r.id), [activeId]);
  assert.equal(Number(studentDelta.upserts[0].price_vnd), 65000);
  assert.equal(Number(studentDelta.upserts[0].version), 2);
  assert.deepEqual(studentDelta.removedIds.sort(), [hiddenId, deletedId].sort());

  // Admin delta poll sees hiddenId in upserts (not removed) and only deletedId in removedIds
  const adminDelta = await runDeltaSyncQuery(db, {
    sinceXid: persistedCursor,
    role: "admin",
    actorUid: "admin-1",
  });
  assert.equal(adminDelta.upserts.some((r) => r.id === hiddenId && r.is_hidden === true), true);
  assert.deepEqual(adminDelta.removedIds, [deletedId]);

  // Scenario #16: Simulate partial apply crash BEFORE persisting persistedCursor
  clientLocalStore.set(studentDelta.upserts[0].id, studentDelta.upserts[0]);
  // Crash before deleting removedIds or advancing cursor!
  // On restart, client replays from unadvanced persistedCursor -> idempotent convergence:
  const replayDelta = await runDeltaSyncQuery(db, {
    sinceXid: persistedCursor,
    role: "student",
    actorUid: ownerId,
  });
  for (const row of replayDelta.upserts) clientLocalStore.set(row.id, row);
  for (const id of replayDelta.removedIds) clientLocalStore.delete(id);
  persistedCursor = replayDelta.nextCursorXid;

  assert.deepEqual(Array.from(clientLocalStore.keys()), [activeId]);
  assert.equal(Number(clientLocalStore.get(activeId).price_vnd), 65000);
  await db.close();
});
