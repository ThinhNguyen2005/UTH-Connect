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
  await db.exec(await readFile("supabase/migrations/20270101103810_ride_tracking.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20270101134516_ride_matching_ux.sql", "utf8"));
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
          vehicle: "CAR",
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

    await asUser(db, USER_A);
    await db.query("select public.respond_ride_match($1, true)", [matchAB]);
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

    await asUser(db, USER_B);
    await db.query("select public.cancel_ride_match($1, 'Đổi lịch')", [matchAB]);
    const pendingAB = (await db.query("select public.request_ride_match($1, 1::smallint, '') as id", [postA])).rows[0].id;
    // 4. Block hides both ways, cancels PENDING match, and rejects new match with RIDE_BLOCKED.
    await asUser(db, USER_A);
    await db.query("select public.block_ride_user($1)", [USER_B]);

    await asOwner(db);
    assert.equal(
      (await db.query("select status, cancel_reason from public.ride_matches where id = $1", [pendingAB])).rows[0].status,
      "CANCELLED",
    );
    assert.equal(
      (await db.query("select cancel_reason from public.ride_matches where id = $1", [pendingAB])).rows[0].cancel_reason,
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
    assert.equal(stats.matches_7d_total, 2);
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
      await db.query("select public.request_ride_match($1, 1::smallint, '') as id", [expPost])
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
      await db.query("select public.request_ride_match($1, 1::smallint, '') as id", [blockPost])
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

test("Tracking isolates seats, PIN, bearer links and assigned incident location", async () => {
  const db = await setupDb();
  const call = async (sql, args = []) => (await db.query("select " + sql + " as result", args)).rows[0].result;
  try {
    await db.exec(`
      update profiles set student_id='1003' where id='${USER_C}';
      insert into ride_posts(author_id,role,direction,destination_campus,public_lat,public_lng,timing,
        departure_at,expires_at,seats_total,seats_filled,author_gender,vehicle,status) values
        ('${USER_A}','DRIVER','TO_CAMPUS','CS2_THU_DUC',10,106,'SCHEDULED',now(),now()+interval '1 day',2,2,'MALE','CAR','MATCHED');
      insert into ride_matches(target_post_id,requester_id,seats_requested,status)
        select id,'${USER_B}',2,'CONFIRMED' from ride_posts;`);
    const id = await call("(select id from ride_matches)");
    const act = (op, value = "", info = "") => call("ride_action($1,$2,$3,$4)", [id,op,value,info]);
    const state = () => call("my_ride_tracking($1)", [id]);
    const desk = kind => call("ride_desk($1)", [kind]);
    const point = help => call("ride_point($1,$2,10.23,106.82,now())", [id,help]);
    await asUser(db, USER_B);
    await assert.rejects(act("START"));
    await act("INVITE","1003");
    await asUser(db, USER_C);
    assert.equal((await state()).phase,"INVITED");
    const { child } = await act("ACCEPT");
    await assert.rejects(state());
    await asUser(db, USER_A);
    await act("START");
    await call("ride_action($1,'START')",[child]);
    assert.equal((await call("my_ride_tracking()")).items.length,2);
    await assert.rejects(call("complete_ride_match($1)",[id]));
    await act("GPS");
    assert.equal(await point(false),true);
    await act("ARRIVE");
    assert.equal((await state()).pin,undefined);
    assert.equal((await act("PIN","bad")).remaining,4);
    await asUser(db, USER_B);
    const pin = (await state()).pin;
    assert.match(pin,/^\d{4}$/);
    await assert.rejects(act("PIN",pin));
    assert.equal(await point(false),false);
    const link = () => act("SHARE","GI");
    const view = token => call("shared_ride($1,true)",[token]);
    const first = await link();
    assert.equal((await view(first.token)).location,undefined);
    await asUser(db, USER_A);
    await act("PIN",pin);
    await assert.rejects(act("PIN",pin));
    await act("OPTIONS","G");
    await asUser(db, USER_B);
    const {token} = await link();
    assert.equal(await view(first.token),null);
    await db.exec("reset role; set role anon");
    const guest = await view(token);
    assert.equal(guest.location.lat,10.23);
    assert.ok(guest.estimate.minutes > 0);
    assert.doesNotMatch(JSON.stringify(guest),/Alice|Bob|Charlie|phone|pin|address|@|11111111/);
    await assert.rejects(state());
    await asUser(db,USER_B);
    await act("REPORT","DANGER","need assistance");
    await act("HELP");
    await point(true);
    await assert.rejects(desk("live"));
    await asUser(db,USER_A);
    assert.equal((await state()).incident,undefined);
    await asUser(db,ADMIN);
    const cases = async () => (await desk("cases"))[0].incident;
    const c = await cases();
    assert.equal(c.location,null);
    const manage = (op,reason="") => call("ride_case($1,$2,$3)",[c.id,op,reason]);
    await assert.rejects(manage("ACCESS","incident"));
    await manage("ASSIGN");
    await assert.rejects(manage("ACCESS"));
    await manage("ACCESS","incident");
    assert.equal((await cases()).location.lat,10.23);
    assert.doesNotMatch(JSON.stringify(await desk("live")),/10\.23|106\.82|token/);
    await manage("CLOSE","resolved");
    assert.equal((await cases()).location,null);
    await asUser(db,USER_A);
    await act("END");
    await assert.rejects(act("END"));
    assert.equal(await view(token),null);
    await asUser(db,USER_B);
    await act("END");
    assert.equal((await state()).phase,"DONE");
    await asOwner(db);
    await db.exec("select private.expire_ride_tracking()");
  } finally { await db.close(); }
});

test("Missed pickups, expiring seats, old link revocation, cancellation and timed completion", async () => {
  const db = await setupDb();
  const call = async (sql, args = []) => (await db.query("select " + sql + " as result", args)).rows[0].result;
  const make = async (seats = 1) => {
    await asOwner(db);
    const { rows } = await db.query(`with car as (
      insert into ride_posts(author_id,role,direction,destination_campus,public_lat,public_lng,timing,
        departure_at,expires_at,seats_total,seats_filled,author_gender,vehicle,status) values
        ($1,'DRIVER','TO_CAMPUS','CS2_THU_DUC',10,106,'SCHEDULED',now(),now()+interval '1 day',$3,$3,'MALE','CAR','MATCHED')
      returning id)
      insert into ride_matches(target_post_id,requester_id,seats_requested,status)
        select id,$2,$3,'CONFIRMED' from car returning id`,[USER_A,USER_B,seats]);
    return rows[0].id;
  };
  try {
    let id = await make(2);
    await assert.rejects(db.exec("update ride_posts set vehicle='MOTORBIKE'"), /RIDE_POST_FULL/);
    const act = (op,value="") => call("ride_action($1,$2,$3)", [id,op,value]);
    const state = () => call("my_ride_tracking($1)",[id]);
    await db.exec(`update profiles set student_id='1003' where id='${USER_C}'`);
    await asUser(db,USER_B);
    await act("INVITE","1003");
    await asOwner(db);
    await db.exec("update private.ride_invites set until_at=now(); select private.expire_ride_tracking()");
    assert.equal(await call("(select seats_filled from ride_posts)"),1);
    await asUser(db,USER_A);
    await act("START");
    await act("ARRIVE");
    await assert.rejects(act("NO_SHOW","late"));
    for (let i = 0; i < 5; i++) await act("PIN","wrong");
    await assert.rejects(act("PIN","0000"));
    await asOwner(db);
    await db.exec("update private.ride_legs set arrived=now()-interval '11 minutes',pin_until=now()");
    await asUser(db,USER_B);
    await act("RENEW");
    assert.match((await state()).pin,/^\d{4}$/);
    await act("NO_SHOW","missed");
    assert.equal((await state()).phase,"NO_SHOW");
    id = await make();
    await asUser(db,USER_A);
    await act("START");
    const old = await act("SHARE");
    const { key } = (await state()).link;
    const next = await act("SHARE");
    await act("REVOKE",key);
    assert.equal(await call("shared_ride($1)",[old.token]),null);
    assert.equal((await call("shared_ride($1)",[next.token])).phase,"PICKUP");
    await call("cancel_ride_match($1)",[id]);
    assert.equal(await call("shared_ride($1)",[next.token]),null);
    id = await make();
    await asOwner(db);
    const carId = await call("(select target_post_id from ride_matches where id=$1)",[id]);
    await db.query("update ride_posts set seats_total=3, status='OPEN' where id=$1", [carId]);
    await asUser(db,USER_C);
    const late = await call("request_ride_match($1,1::smallint,'')", [carId]);
    await asUser(db,USER_A);
    await act("START");
    await act("ARRIVE");
    await asUser(db,USER_B);
    const code = (await state()).pin;
    await asUser(db,USER_A);
    await act("PIN",code);
    await act("END");
    await asOwner(db);
    await db.exec("update private.ride_legs set end_at=now()-interval '16 minutes' where phase='ENDING'; select private.expire_ride_tracking()");
    await asUser(db,USER_B);
    assert.equal((await state()).phase,"UNCONFIRMED");
    await asOwner(db);
    assert.equal(await call("(select status from ride_posts where id=$1)", [carId]), "COMPLETED");
    assert.equal(await call("(select status from ride_matches where id=$1)", [late]), "REJECTED");
  } finally { await db.close(); }
});

test("Incident access expires, is audit-bound and never follows a different administrator", async () => {
  const db = await setupDb();
  const call = async (sql, args = []) => (await db.query("select " + sql + " as result", args)).rows[0].result;
  try {
    await db.exec(`
      update profiles set role='admin' where id='${USER_C}';
      insert into ride_posts(author_id,role,direction,destination_campus,public_lat,public_lng,timing,
        departure_at,expires_at,seats_total,seats_filled,author_gender,vehicle,status) values
        ('${USER_A}','DRIVER','TO_CAMPUS','CS2_THU_DUC',10,106,'NOW',now(),now()+interval '1 day',1,1,'MALE','MOTORBIKE','MATCHED');
      insert into ride_matches(target_post_id, requester_id, status)
        select id,'${USER_B}','CONFIRMED' from ride_posts;`);
    const id = await call("(select id from ride_matches)");
    const act = (op, value = "", info = "") => call("ride_action($1,$2,$3,$4)", [id,op,value,info]);
    const issue = async () => (await call("ride_desk('cases')"))[0].incident;
    const point = () => call("ride_point($1,true,10.22,106.4,now())",[id]);
    await asUser(db,USER_A);
    await act("START");
    const {token} = await act("SHARE","G");
    await asUser(db,ADMIN);
    await assert.rejects(act("REPORT","OTHER","admin"));
    await asUser(db,USER_B);
    await act("REPORT","ACCIDENT","test");
    assert.equal(await point(),false);
    await act("ONCE");
    assert.equal(await point(),true);
    assert.equal(await point(),false);
    assert.equal((await call("shared_ride($1)",[token])).location,undefined);
    await asUser(db,ADMIN);
    const incident = await issue();
    const command = op => call("ride_case($1,$2,'review incident')",[incident.id,op]);
    await command("ASSIGN");
    await command("ACCESS");
    assert.ok((await issue()).location);
    await asUser(db,USER_C);
    assert.equal((await issue()).location,null);
    await assert.rejects(command("ASSIGN"));
    await assert.rejects(command("ACCESS"));
    await asOwner(db);
    await db.exec("update private.ride_incidents set access_until=now()-interval '1 second'");
    await asUser(db,ADMIN);
    assert.equal((await issue()).location,null);
    await command("ACCESS");
    await asUser(db,USER_B);
    await act("STOP_HELP");
    await asUser(db,ADMIN);
    assert.equal((await issue()).location,null);
    await assert.rejects(command("ACCESS"));
    const events = (await call("ride_desk('cases')"))[0].events;
    assert.equal(events.filter(e => e.action==="ACCESS" && e.actor==="Admin" && e.reason==="review incident").length,2);
    await asUser(db,USER_B);
    await call("block_ride_user($1)",[USER_A]);
    await call("unblock_ride_user($1)",[USER_A]);
    assert.equal(await call("shared_ride($1)",[token]),null);
  } finally { await db.close(); }
});

test("Only connected riders can chat, one active trip per participant and seats can share a car", async () => {
  const db = await setupDb();
  const call = async (sql, args = []) => (await db.query("select public." + sql + " as result", args)).rows[0].result;
  try {
    const post = async (role, lat, lng, seats = 1) => call("create_ride_post($1::jsonb)", [
      JSON.stringify({
        role, direction: "TO_CAMPUS", destination_campus: "CS2_THU_DUC", exact_lat: lat, exact_lng: lng,
        area_label: "Thủ Đức", timing: "NOW", seats_total: seats, author_gender: "FEMALE",
        vehicle: role === "DRIVER" ? "CAR" : null,
      }),
    ]);
    const request = (id, msg = "") => call("request_ride_match($1, 1::smallint, $2)", [id, msg]);
    const send = id => call("send_ride_message($1, 'Xin chào', null)", [id]);
    await asUser(db, USER_A);
    const car = await post("DRIVER", 10.8, 106.70, 2);
    await asUser(db, USER_B);
    await assert.rejects(request(car, "No intro"), /RIDE_CHAT_CLOSED/);
    const first = await request(car);
    await assert.rejects(send(first), /RIDE_CHAT_CLOSED/);
    await asUser(db, USER_A);
    await call("respond_ride_match($1,true)", [first]);
    await send(first);
    await asUser(db, USER_B);
    await assert.rejects(post("PASSENGER", 10.8, 106.71), /RIDE_ALREADY_MATCHED/);
    await send(first);
    await asUser(db, USER_C);
    const second = await request(car);
    await asUser(db, USER_A);
    await call("respond_ride_match($1,true)", [second]);
    await assert.rejects(post("DRIVER", 10.8, 106.71), /RIDE_ALREADY_MATCHED/);
    const act = (op, pin = "") => call("ride_action($1,$2,$3)", [first, op, pin]);
    await act("START");
    await act("ARRIVE");
    await asUser(db, USER_B);
    const { pin } = await call("my_ride_tracking($1)", [first]);
    await asUser(db, USER_A);
    await act("PIN", pin);
    await act("END");
    await asUser(db, USER_B);
    await act("END");
    await asUser(db, USER_A);
    await assert.rejects(send(first), /RIDE_CHAT_CLOSED/);
    await send(second);
    await asUser(db, USER_B);
    assert.ok(await post("PASSENGER", 10.8, 106.71));
    await asUser(db, USER_A);
    await call("cancel_ride_match($1, 'Đổi lịch')", [second]);
    await assert.rejects(send(second), /RIDE_CHAT_CLOSED/);
  } finally {
    await db.close();
  }
});

test("Candidates follow the driver segment and the closest eligible passenger comes first", async () => {
  const db = await setupDb();
  try {
    async function create(user, role, lat, lng) {
      await asUser(db, user);
      return (await db.query("select public.create_ride_post($1::jsonb) as id", [JSON.stringify({
        role, direction: "TO_CAMPUS", destination_campus: "CS2_THU_DUC", exact_lat: lat, exact_lng: lng,
        area_label: "Thủ Đức", timing: "NOW", author_gender: "MALE", vehicle: role === "DRIVER" ? "CAR" : null,
      })])).rows[0].id;
    }
    const car = await create(USER_A, "DRIVER", 10.7921, 106.67);
    const near = await create(USER_B, "PASSENGER", 10.7921, 106.68);
    const far = await create(USER_C, "PASSENGER", 10.7921, 106.72);
    const ids = async () => (await db.query("select post_id from public.find_ride_candidates($1)", [car]))
      .rows.map(row => row.post_id);
    await asUser(db, USER_A);
    assert.deepEqual(await ids(), [near, far]);
    await asOwner(db);
    await db.query("update ride_post_private_details set exact_lng = 106.668 where post_id = $1", [near]);
    await asUser(db, USER_A);
    assert.deepEqual(await ids(), [far]);
  } finally {
    await db.close();
  }
});
