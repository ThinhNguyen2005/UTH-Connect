import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";
import test from "node:test";

if (!process.env.PGLITE_ROOT) {
  throw new Error("Set PGLITE_ROOT to an extracted @electric-sql/pglite package.");
}
const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href);

const USER_A = "11111111-1111-4111-8111-111111111111";
const USER_B = "22222222-2222-4222-8222-222222222222";
const USER_C = "33333333-3333-4333-8333-333333333333";
const ADMIN = "44444444-4444-4444-8444-444444444444";

async function setupDb() {
  const db = new PGlite();
  await db.exec(`
    create role anon;
    create role authenticated;
    create schema auth;
    grant usage on schema auth to anon, authenticated;
    create function auth.uid() returns uuid language sql stable as $$
      select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid
    $$;
    grant execute on function auth.uid() to anon, authenticated;

    create table public.profiles (
      id uuid primary key,
      display_name text not null default '',
      student_id text,
      email text,
      avatar_url text,
      phone_number text,
      role text not null default 'student',
      student_id_verified boolean not null default false
    );
    insert into public.profiles (id, display_name, role, student_id_verified) values
      ('${USER_A}', 'Alice', 'student', true),
      ('${USER_B}', 'Bob', 'student', true),
      ('${USER_C}', 'Charlie', 'student', true),
      ('${ADMIN}', 'Admin', 'admin', true);

    create function public.is_admin() returns boolean
      language sql stable security definer set search_path = '' as $$
        select exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
      $$;
    grant execute on function public.is_admin() to authenticated;

    create type public.notification_category as enum ('GENERAL', 'ACADEMIC', 'EXAMINATION', 'ACTIVITIES');
    create table public.notifications (
      id uuid primary key default gen_random_uuid(),
      title text not null,
      summary text not null default '',
      content text not null default '',
      category public.notification_category not null default 'GENERAL',
      author text,
      published_at timestamptz not null default now(),
      is_pinned boolean not null default false,
      attachment_url text,
      image_url text,
      created_at timestamptz not null default now(),
      user_id uuid references public.profiles(id) on delete cascade,
      recipient_id uuid references public.profiles(id) on delete cascade,
      type text not null default 'SYSTEM',
      is_read boolean not null default false,
      target_id uuid
    );
    create table public.notification_inbox (
      id uuid primary key default gen_random_uuid(),
      recipient_id uuid not null references public.profiles(id) on delete cascade,
      target_type text not null constraint notification_inbox_target_type_check
        check (target_type in ('EVENT', 'ACADEMIC', 'HOUSING', 'SYSTEM', 'INCIDENT'))
    );
  `);

  await db.exec(await readFile("supabase/migrations/20261231100000_ride_share_core.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231100100_ride_share_rpc.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231100200_ride_share_safety_cron.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231100300_ride_share_notifications.sql", "utf8"));
  // Re-run safety + notifications migrations to confirm idempotency.
  await db.exec(await readFile("supabase/migrations/20261231100200_ride_share_safety_cron.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231100300_ride_share_notifications.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231151341_ride_reviews_and_weekly_schedules.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231192000_admin_ride_management.sql", "utf8"));
  return db;
}

async function asUser(db, userId) {
  await db.exec("reset role; set role authenticated;");
  await db.query("select set_config('request.jwt.claim.sub', $1, false)", [userId]);
}

async function asOwner(db) {
  await db.exec("reset role;");
  await db.query("select set_config('request.jwt.claim.sub', '', false)");
}

test("Admin worklists enforce permissions, VN day filters, matching participants and safe cancellation", async () => {
  const db = await setupDb();
  const list = async (kind, term = "", campus = null, status = null, day = null, offset = 0, limit = 20) =>
    (await db.query("select public.admin_list_rides($1,$2,$3,$4,$5,$6,$7) as data",
      [kind, term, campus, status, day, offset, limit])).rows[0].data;
  const moderate = (kind, row) => db.query("select public.admin_moderate_ride($1,$2,$3)", [kind, row.id, row.updated_at]);
  try {
    await db.exec(`
      update profiles set student_id = '123456', email = 'alice@school.test' where id = '${USER_A}';
      update profiles set student_id = '098765', email = 'bob@school.test' where id = '${USER_B}';
      insert into ride_posts(author_id,role,direction,destination_campus,public_lat,public_lng,timing,
        departure_at,expires_at,seats_total,seats_filled,author_gender,vehicle,status) values
        ('${USER_A}','DRIVER','TO_CAMPUS','CS2_THU_DUC',10,106,'SCHEDULED','2035-01-01 17:00Z',now()+interval '1 day',2,2,'MALE','CAR','MATCHED'),
        ('${USER_B}','PASSENGER','TO_CAMPUS','CS2_THU_DUC',10,106,'SCHEDULED','2035-01-01 16:59Z',now()+interval '1 day',1,1,'FEMALE',null,'MATCHED');
      insert into ride_matches(target_post_id,requester_id,requester_post_id,seats_requested,status)
        select a.id, b.author_id,b.id,2,'CONFIRMED' from ride_posts a, ride_posts b where a.role='DRIVER' and b.role='PASSENGER';
    `);
    await db.exec("set role anon");
    await assert.rejects(list("posts"), /permission denied/);
    await asUser(db, USER_C);
    await assert.rejects(list("matches"), /ADMIN_REQUIRED/);
    await assert.rejects(moderate("posts", {id: USER_A, updated_at: null}), /ADMIN_REQUIRED/);
    await asUser(db, ADMIN);
    const posts = await list("posts", "", null, null, null, 0, 1);
    assert.equal(posts.total, 2);
    assert.equal(posts.rows.length, 1);
    assert.equal((await list("posts", "", null, null, null, 1, 1)).rows[0].author.display_name, "Bob");
    assert.equal((await list("posts", "ALICE", "CS2_THU_DUC", "MATCHED", "2035-01-02")).total, 1);
    assert.equal((await list("posts", "Alice", null, null, "2035-01-01")).total, 0);
    assert.equal((await list("posts", "%")).total, 0);
    assert.equal((await list("matches", "", "CS3_TO_KY")).total, 0);
    assert.equal((await list("matches", "098765")).total, 1);
    const match = (await list("matches", "ALICE@SCHOOL")).rows[0];
    assert.equal(match.requester.display_name, "Bob");
    await assert.rejects(moderate("matches", {...match, updated_at: null}), /RIDE_CHANGED/);
    await moderate("matches", match);
    await assert.rejects(moderate("matches", match), /RIDE_CHANGED/);
    const reopened = await list("posts", "", null, "OPEN");
    assert.equal(reopened.total, 2);
    assert.ok(reopened.rows.every((r) => r.seats_filled === 0));
    await assert.rejects(moderate("posts", posts.rows[0]), /RIDE_CHANGED/);
    await asUser(db, USER_C);
    const request = () => db.query("select public.request_ride_match($1, 1::smallint, '')", [reopened.rows[0].id]);
    await request();
    await asUser(db, ADMIN);
    const pending = (await list("matches", "", null, "PENDING")).rows[0];
    await moderate("matches", pending);
    assert.equal((await list("posts", "", null, "OPEN")).total, 2);
    await asUser(db, USER_B);
    await request();
    await asUser(db, ADMIN);
    await moderate("posts", reopened.rows[0]);
    assert.equal((await list("matches", "", null, "CANCELLED")).total, 3);
    assert.equal((await list("posts", "", null, "CANCELLED")).total, 1);
  } finally {
    await db.close();
  }
});

test("Two-way blocks, report limits, admin RBAC/context/stats, expiration cron, and 30s chat notification dedupe", async () => {
  const db = await setupDb();
  try {
    // 1. Alice creates a post; Bob requests match with opening message -> exactly 1 notification row for Alice.
    await asUser(db, USER_A);
    const postA = (
      await db.query("select public.create_ride_post($1::jsonb) as id", [
        JSON.stringify({
          role: "DRIVER",
          direction: "TO_CAMPUS",
          destination_campus: "CS2_THU_DUC",
          exact_lat: 10.8,
          exact_lng: 106.7,
          area_label: "Hang Xanh",
          timing: "NOW",
          seats_total: 2,
          author_gender: "FEMALE",
          vehicle: "MOTORBIKE",
        }),
      ])
    ).rows[0].id;

    await asUser(db, USER_B);
    const matchAB = (
      await db.query("select public.request_ride_match($1, 1::smallint, '') as id", [postA])
    ).rows[0].id;

    await asOwner(db);
    const notifsAfterRequest = (
      await db.query("select * from public.notifications where recipient_id = $1 and type = 'RIDE_SHARE'", [USER_A])
    ).rows;
    assert.equal(notifsAfterRequest.length, 1);
    assert.equal(notifsAfterRequest[0].target_id, matchAB);

    // 2. Notification inbox allows RIDE_SHARE target_type.
    await db.query(
      "insert into public.notification_inbox (recipient_id, target_type) values ($1, 'RIDE_SHARE')",
      [USER_A],
    );

    // 3. 3 chat messages from Bob within 10s -> only 1 chat notification row for Alice.
    await asUser(db, USER_B);
    await db.query("select public.send_ride_message($1, 'Chat 1', null)", [matchAB]);
    await db.query("select public.send_ride_message($1, 'Chat 2', null)", [matchAB]);
    await db.query("select public.send_ride_message($1, 'Chat 3', null)", [matchAB]);

    await asOwner(db);
    let chatNotifs = (
      await db.query(
        "select id, created_at from public.notifications where recipient_id = $1 and type = 'RIDE_SHARE' and title = 'Tin nhắn ghép xe mới'",
        [USER_A],
      )
    ).rows;
    assert.equal(chatNotifs.length, 1);

    // Backdate chat notification by 31 seconds; Alice replies then Bob sends -> 2nd chat notification appears.
    await db.query("update public.notifications set created_at = now() - interval '31 seconds' where id = $1", [
      chatNotifs[0].id,
    ]);
    await asUser(db, USER_A);
    await db.query("select public.send_ride_message($1, 'Alice reply', null)", [matchAB]);
    await asUser(db, USER_B);
    await db.query("select public.send_ride_message($1, 'Chat after 31s', null)", [matchAB]);

    await asOwner(db);
    chatNotifs = (
      await db.query(
        "select id from public.notifications where recipient_id = $1 and type = 'RIDE_SHARE' and title = 'Tin nhắn ghép xe mới'",
        [USER_A],
      )
    ).rows;
    assert.equal(chatNotifs.length, 2);

    // 4. Block hides both ways, cancels PENDING match, and rejects new match with RIDE_BLOCKED.
    await asUser(db, USER_A);
    await db.query("select public.block_ride_user($1)", [USER_B]);

    await asOwner(db);
    assert.equal(
      (await db.query("select status, cancel_reason from public.ride_matches where id = $1", [matchAB])).rows[0].status,
      "CANCELLED",
    );
    assert.equal(
      (await db.query("select cancel_reason from public.ride_matches where id = $1", [matchAB])).rows[0].cancel_reason,
      "BLOCKED",
    );

    await asUser(db, USER_B);
    assert.equal((await db.query("select id from public.ride_posts where id = $1", [postA])).rows.length, 0);
    await assert.rejects(
      db.query("select public.request_ride_match($1, 1::smallint, 'Thu lai')", [postA]),
      /RIDE_BLOCKED/,
    );
    await assert.rejects(
      db.query("select public.send_ride_message($1, 'After block', null)", [matchAB]),
      /RIDE_BLOCKED/,
    );

    // 5. Report limit: 5/day allowed, 6th rejected.
    await asUser(db, USER_C);
    let lastReportId;
    for (let i = 0; i < 5; i++) {
      lastReportId = (
        await db.query("select public.report_ride_user($1, $2, $3, 'NO_SHOW', $4) as id", [
          USER_A,
          postA,
          matchAB,
          `Detail ${i}`,
        ])
      ).rows[0].id;
    }
    await assert.rejects(
      db.query("select public.report_ride_user($1, $2, $3, 'HARASSMENT', '6th')", [USER_A, postA, matchAB]),
      /RIDE_REPORT_LIMIT/,
    );

    // 6. Non-admin cannot call admin RPCs (42501).
    for (const q of [
      ["select public.admin_ride_report_context($1)", [lastReportId]],
      ["select public.admin_resolve_ride_report($1, 'REVIEWED', 'note', false)", [lastReportId]],
      ["select public.admin_ride_share_stats()", []],
    ]) {
      await assert.rejects(db.query(q[0], q[1]), (err) => err.code === "42501");
    }

    // 7. Admin inspects context & stats, then resolves and closes post.
    await asUser(db, ADMIN);
    const ctx = (await db.query("select public.admin_ride_report_context($1) as data", [lastReportId])).rows[0].data;
    assert.equal(ctx.report.id, lastReportId);
    assert.equal(ctx.report.reporter_name, "Charlie");
    assert.equal(ctx.report.reported_user_name, "Alice");
    assert.equal(ctx.post.id, postA);
    assert.equal(ctx.messages.length, 5);

    const stats = (await db.query("select public.admin_ride_share_stats() as data")).rows[0].data;
    assert.equal(stats.open_by_campus.CS2_THU_DUC, 1);
    assert.equal(stats.open_by_campus.CS1_QUANG_TRUNG, 0);
    assert.equal(stats.matches_7d_total, 1);
    assert.equal(stats.matches_7d_confirmed, 0);
    assert.equal(stats.open_reports, 5);

    await db.query("select public.admin_resolve_ride_report($1, 'REVIEWED', 'Da xu ly', true)", [lastReportId]);
    await asOwner(db);
    assert.equal((await db.query("select status from public.ride_reports where id = $1", [lastReportId])).rows[0].status, "REVIEWED");
    assert.equal((await db.query("select status from public.ride_posts where id = $1", [postA])).rows[0].status, "CANCELLED");

    // 8. Expiration cron function marks past-expiry OPEN posts EXPIRED and cancels their PENDING matches.
    await asUser(db, USER_A);
    const expPost = (
      await db.query("select public.create_ride_post($1::jsonb) as id", [
        JSON.stringify({
          role: "DRIVER",
          direction: "TO_CAMPUS",
          destination_campus: "CS1_QUANG_TRUNG",
          exact_lat: 10.8,
          exact_lng: 106.7,
          area_label: "Binh Thanh",
          timing: "NOW",
          seats_total: 1,
          author_gender: "FEMALE",
          vehicle: "MOTORBIKE",
        }),
      ])
    ).rows[0].id;
    await asUser(db, USER_C);
    const expMatch = (
      await db.query("select public.request_ride_match($1, 1::smallint, 'Cho minh') as id", [expPost])
    ).rows[0].id;

    await asOwner(db);
    const expNotifs = (
      await db.query(
        "select count(*)::int as cnt from public.notifications where recipient_id = $1 and type = 'RIDE_SHARE' and target_id = $2",
        [USER_A, expMatch],
      )
    ).rows[0].cnt;
    assert.equal(expNotifs, 1);
    await db.query("update public.ride_posts set expires_at = now() - interval '1 minute' where id = $1", [expPost]);
    const expiredCount = (await db.query("select private.expire_ride_posts() as cnt")).rows[0].cnt;
    assert.equal(expiredCount, 1);
    assert.equal((await db.query("select status from public.ride_posts where id = $1", [expPost])).rows[0].status, "EXPIRED");
    const mRow = (await db.query("select status, cancel_reason from public.ride_matches where id = $1", [expMatch])).rows[0];
    assert.equal(mRow.status, "CANCELLED");
    assert.equal(mRow.cancel_reason, "EXPIRED");

    // 9. respond_ride_match still enforces RIDE_BLOCKED if a block row exists for a PENDING match.
    await asUser(db, USER_A);
    const blockPost = (
      await db.query("select public.create_ride_post($1::jsonb) as id", [
        JSON.stringify({
          role: "DRIVER",
          direction: "TO_CAMPUS",
          destination_campus: "CS3_TO_KY",
          exact_lat: 10.8,
          exact_lng: 106.7,
          area_label: "Go Vap",
          timing: "NOW",
          seats_total: 1,
          author_gender: "FEMALE",
          vehicle: "MOTORBIKE",
        }),
      ])
    ).rows[0].id;
    await asUser(db, USER_C);
    const pendingMatch = (
      await db.query("select public.request_ride_match($1, 1::smallint, 'Xin di nho') as id", [blockPost])
    ).rows[0].id;
    await asOwner(db);
    await db.query("insert into public.ride_user_blocks (blocker_id, blocked_id) values ($1, $2)", [USER_A, USER_C]);
    await asUser(db, USER_A);
    await assert.rejects(
      db.query("select public.respond_ride_match($1, true)", [pendingMatch]),
      /RIDE_BLOCKED/,
    );
  } finally {
    await db.close();
  }
});
