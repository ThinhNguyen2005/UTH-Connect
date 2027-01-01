import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";
import test from "node:test";

if (!process.env.PGLITE_ROOT) {
  throw new Error("Set PGLITE_ROOT to an extracted @electric-sql/pglite package.");
}
const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href);

const DRIVER = "11111111-1111-4111-8111-111111111111";
const PASS1 = "22222222-2222-4222-8222-222222222222";
const PASS2 = "33333333-3333-4333-8333-333333333333";
const STRANGER = "44444444-4444-4444-8444-444444444444";
const UNVERIFIED = "55555555-5555-4555-8555-555555555555";
const ADMIN = "66666666-6666-4666-8666-666666666666";

function haversineMeters(lat1, lng1, lat2, lng2) {
  const toRad = (deg) => (deg * Math.PI) / 180;
  const r = 6371000;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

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
      avatar_url text,
      phone_number text,
      role text not null default 'student',
      student_id_verified boolean not null default false
    );
    insert into public.profiles (id, display_name, phone_number, role, student_id_verified) values
      ('${DRIVER}', 'Driver A', '0901111111', 'student', true),
      ('${PASS1}', 'Pass One', '0902222222', 'student', true),
      ('${PASS2}', 'Pass Two', '0903333333', 'student', true),
      ('${STRANGER}', 'Stranger', '0904444444', 'student', true),
      ('${UNVERIFIED}', 'Unverified', '0905555555', 'student', false),
      ('${ADMIN}', 'Admin', '0906666666', 'admin', true);

    create function public.is_admin() returns boolean
      language sql stable security definer set search_path = '' as $$
        select exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
      $$;
    grant execute on function public.is_admin() to authenticated;
  `);
  await db.exec(await readFile("supabase/migrations/20261231100000_ride_share_core.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231100100_ride_share_rpc.sql", "utf8"));
  // Re-run both to verify idempotency.
  await db.exec(await readFile("supabase/migrations/20261231100000_ride_share_core.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231100100_ride_share_rpc.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231151341_ride_reviews_and_weekly_schedules.sql", "utf8"));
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

test("Ride-share core RLS, privacy blur, post limits, atomic last-seat lock, reveal, and reopen rules", async () => {
  const db = await setupDb();
  try {
    // 1. respond_ride_match must lock rows with FOR UPDATE.
    const fnDef = (
      await db.query("select pg_get_functiondef('public.respond_ride_match(uuid, boolean)'::regprocedure) as def")
    ).rows[0].def;
    assert.match(fnDef, /order\s+by\s+id\s+for\s+update/i);

    // 2. Unverified student cannot create posts.
    await asUser(db, UNVERIFIED);
    await assert.rejects(
      db.query("select public.create_ride_post($1::jsonb)", [
        JSON.stringify({
          role: "DRIVER",
          direction: "TO_CAMPUS",
          destination_campus: "CS3_TO_KY",
          exact_lat: 10.83,
          exact_lng: 106.66,
          exact_address: "123 Quang Trung",
          area_label: "Go Vap",
          timing: "NOW",
          seats_total: 1,
          cost: "FREE",
          author_gender: "MALE",
          gender_preference: "ANY",
          vehicle: "MOTORBIKE",
          has_spare_helmet: true,
          vehicle_plate: "59X1-12345",
          contact_phone: "0905555555",
          contact_zalo_enabled: true,
          note: "Test",
        }),
      ]),
      (err) => err.code === "42501" && /STUDENT_NOT_VERIFIED/.test(err.message),
    );

    // 3. Direct INSERT fails for authenticated.
    await asUser(db, DRIVER);
    await assert.rejects(
      db.query(
        `insert into public.ride_posts (
          author_id, role, direction, destination_campus, public_lat, public_lng,
          timing, departure_at, expires_at, author_gender, vehicle
        ) values ($1, 'DRIVER', 'TO_CAMPUS', 'CS3_TO_KY', 10.83, 106.66, 'NOW', now(), now() + interval '45 minutes', 'MALE', 'MOTORBIKE')`,
        [DRIVER],
      ),
      /permission denied/i,
    );

    // 4. Create NOW post and verify +45m expiry & blur distance 190..310m.
    const exactLat = 10.83;
    const exactLng = 106.66;
    const nowPostId = (
      await db.query("select public.create_ride_post($1::jsonb) as id", [
        JSON.stringify({
          role: "DRIVER",
          direction: "TO_CAMPUS",
          destination_campus: "CS3_TO_KY",
          exact_lat: exactLat,
          exact_lng: exactLng,
          exact_address: "123 Hem bi mat",
          area_label: "Go Vap",
          timing: "NOW",
          seats_total: 1,
          cost: "SPLIT_FUEL",
          author_gender: "MALE",
          gender_preference: "ANY",
          vehicle: "MOTORBIKE",
          has_spare_helmet: true,
          vehicle_plate: "59X1-99999",
          contact_phone: "0901234567",
          contact_zalo_enabled: false,
          note: "Di nhanh",
        }),
      ])
    ).rows[0].id;

    const nowPost = (
      await db.query(
        `select public_lat, public_lng,
                extract(epoch from (expires_at - departure_at)) as ttl_sec
         from public.ride_posts where id = $1`,
        [nowPostId],
      )
    ).rows[0];
    assert.equal(Math.round(Number(nowPost.ttl_sec)), 45 * 60);
    const blurMeters = haversineMeters(exactLat, exactLng, nowPost.public_lat, nowPost.public_lng);
    assert.ok(blurMeters >= 190 && blurMeters <= 310, `expected blur 190..310m, got ${blurMeters}`);

    // 5. Private details table returns 0 rows via RLS even to author & stranger.
    assert.equal((await db.query("select * from public.ride_post_private_details")).rows.length, 0);
    await asUser(db, STRANGER);
    assert.equal((await db.query("select * from public.ride_post_private_details")).rows.length, 0);

    // 6. <45m gap conflict rejected; valid SCHEDULED (+15m) allowed; day-after-tomorrow rejected.
    await asUser(db, DRIVER);
    const conflictDep = new Date(Date.now() + 20 * 60 * 1000).toISOString();
    await assert.rejects(
      db.query("select public.create_ride_post($1::jsonb)", [
        JSON.stringify({
          role: "DRIVER",
          direction: "TO_CAMPUS",
          destination_campus: "CS1_QUANG_TRUNG",
          exact_lat: 10.8,
          exact_lng: 106.7,
          timing: "SCHEDULED",
          departure_at: conflictDep,
          seats_total: 2,
          author_gender: "MALE",
          vehicle: "CAR",
        }),
      ]),
      /RIDE_POST_TIME_CONFLICT/,
    );

    const tooFarDep = new Date(Date.now() + 72 * 3600 * 1000).toISOString();
    await assert.rejects(
      db.query("select public.create_ride_post($1::jsonb)", [
        JSON.stringify({
          role: "DRIVER",
          direction: "TO_CAMPUS",
          destination_campus: "CS1_QUANG_TRUNG",
          exact_lat: 10.8,
          exact_lng: 106.7,
          timing: "SCHEDULED",
          departure_at: tooFarDep,
          seats_total: 1,
          author_gender: "MALE",
          vehicle: "MOTORBIKE",
        }),
      ]),
      /RIDE_INVALID_DEPARTURE/,
    );

    const sched1 = new Date(Date.now() + 60 * 60 * 1000).toISOString();
    const sched2 = new Date(Date.now() + 120 * 60 * 1000).toISOString();

    const schedPostId = (
      await db.query("select public.create_ride_post($1::jsonb) as id", [
        JSON.stringify({
          role: "DRIVER",
          direction: "TO_CAMPUS",
          destination_campus: "CS1_QUANG_TRUNG",
          exact_lat: 10.8,
          exact_lng: 106.7,
          timing: "SCHEDULED",
          departure_at: sched1,
          seats_total: 1,
          author_gender: "MALE",
          vehicle: "MOTORBIKE",
        }),
      ])
    ).rows[0].id;
    const schedPost = (
      await db.query(
        "select extract(epoch from (expires_at - departure_at)) as ttl_sec from public.ride_posts where id = $1",
        [schedPostId],
      )
    ).rows[0];
    assert.equal(Math.round(Number(schedPost.ttl_sec)), 15 * 60);

    // Create a 3rd post, then verify RIDE_POST_LIMIT on a fixed tomorrow VN day (midnight-safe).
    await db.query("select public.create_ride_post($1::jsonb)", [
      JSON.stringify({
        role: "DRIVER",
        direction: "TO_CAMPUS",
        destination_campus: "CS1_QUANG_TRUNG",
        exact_lat: 10.8,
        exact_lng: 106.7,
        timing: "SCHEDULED",
        departure_at: sched2,
        seats_total: 1,
        author_gender: "MALE",
        vehicle: "MOTORBIKE",
      }),
    ]);

    // Explicitly test RIDE_POST_LIMIT on same VN day using tomorrow 12:00 VN (always valid regardless of clock hour).
    await asOwner(db);
    const sameDayDep = (
      await db.query(
        `select ((date_trunc('day', now() at time zone 'Asia/Ho_Chi_Minh') + interval '1 day 12 hours') at time zone 'Asia/Ho_Chi_Minh') as dep`,
      )
    ).rows[0].dep;
    const targetDayPosts = (
      await db.query("select id from public.ride_posts where author_id = $1 order by created_at", [DRIVER])
    ).rows;
    assert.equal(targetDayPosts.length, 3);
    // Align 3 posts on same VN date as sameDayDep (09:00, 10:00, 11:00 VN).
    for (let i = 0; i < targetDayPosts.length; i++) {
      await db.query(
        `update public.ride_posts
         set departure_at = $2::timestamptz - ($3 * interval '60 minutes'),
             expires_at = $2::timestamptz - ($3 * interval '60 minutes') + interval '15 minutes'
         where id = $1`,
        [targetDayPosts[i].id, sameDayDep, i + 1],
      );
    }
    await asUser(db, DRIVER);
    await assert.rejects(
      db.query("select public.create_ride_post($1::jsonb)", [
        JSON.stringify({
          role: "DRIVER",
          direction: "TO_CAMPUS",
          destination_campus: "CS1_QUANG_TRUNG",
          exact_lat: 10.8,
          exact_lng: 106.7,
          timing: "SCHEDULED",
          departure_at: new Date(sameDayDep).toISOString(),
          seats_total: 1,
          author_gender: "MALE",
          vehicle: "MOTORBIKE",
        }),
      ]),
      /RIDE_POST_LIMIT/,
    );

    // 7. Two passengers request the last seat of nowPostId.
    await asUser(db, PASS1);
    const m1 = (
      await db.query("select public.request_ride_match($1, 1::smallint, 'Cho minh di chung') as id", [nowPostId])
    ).rows[0].id;
    // Reveal before CONFIRMED must fail.
    await assert.rejects(
      db.query("select public.reveal_ride_match_details($1)", [m1]),
      /RIDE_MATCH_NOT_CONFIRMED/,
    );

    await asUser(db, PASS2);
    const m2 = (
      await db.query("select public.request_ride_match($1, 1::smallint, 'Minh nua') as id", [nowPostId])
    ).rows[0].id;

    // Driver accepts m1 -> post becomes MATCHED, m2 auto-rejected.
    await asUser(db, DRIVER);
    await db.query("select public.respond_ride_match($1, true)", [m1]);

    const postAfter = (await db.query("select status, seats_filled from public.ride_posts where id = $1", [nowPostId])).rows[0];
    assert.equal(postAfter.status, "MATCHED");
    assert.equal(postAfter.seats_filled, 1);

    const m2Status = (await db.query("select status from public.ride_matches where id = $1", [m2])).rows[0].status;
    assert.equal(m2Status, "REJECTED");

    // 8. MATCHED post is hidden from STRANGER via RLS, visible to author & PASS1 & ADMIN.
    await asUser(db, STRANGER);
    assert.equal((await db.query("select id from public.ride_posts where id = $1", [nowPostId])).rows.length, 0);
    await asUser(db, PASS1);
    assert.equal((await db.query("select id from public.ride_posts where id = $1", [nowPostId])).rows.length, 1);
    await asUser(db, ADMIN);
    assert.equal((await db.query("select id from public.ride_posts where id = $1", [nowPostId])).rows.length, 1);

    // 9. Reveal after CONFIRMED: zalo_url MUST be null because contact_zalo_enabled = false.
    await asUser(db, PASS1);
    const revealed = (await db.query("select public.reveal_ride_match_details($1) as data", [m1])).rows[0].data;
    assert.equal(revealed.exact_lat, exactLat);
    assert.equal(revealed.exact_lng, exactLng);
    assert.equal(revealed.exact_address, "123 Hem bi mat");
    assert.equal(revealed.contact_phone, "0901234567");
    assert.equal(revealed.zalo_url, null);
    assert.equal(revealed.vehicle_plate, "59X1-99999");

    // Target driver revealing requester without requester_post gets profile phone fallback + zalo_url.
    await asUser(db, DRIVER);
    const revealedRequester = (await db.query("select public.reveal_ride_match_details($1) as data", [m1])).rows[0].data;
    assert.equal(revealedRequester.exact_lat, null);
    assert.equal(revealedRequester.contact_phone, "0902222222");
    assert.equal(revealedRequester.zalo_url, "https://zalo.me/0902222222");

    // list_my_ride_matches works cleanly.
    const myMatches = (await db.query("select * from public.list_my_ride_matches()")).rows;
    assert.ok(myMatches.some((r) => r.id === m1 && r.counterpart_name === "Pass One"));

    // 10. Cancel after CONFIRMED while unexpired reopens post to OPEN.
    await asUser(db, PASS1);
    await db.query("select public.cancel_ride_match($1, 'Ban dot xuat')", [m1]);
    await asUser(db, DRIVER);
    const reopened = (await db.query("select status, seats_filled from public.ride_posts where id = $1", [nowPostId])).rows[0];
    assert.equal(reopened.status, "OPEN");
    assert.equal(reopened.seats_filled, 0);

    // 11. Accept again, expire timestamp past now(), then cancel -> must NOT reopen!
    await asUser(db, PASS2);
    const m3 = (await db.query("select public.request_ride_match($1, 1::smallint, 'Lai nhe') as id", [nowPostId])).rows[0].id;
    await asUser(db, DRIVER);
    await db.query("select public.respond_ride_match($1, true)", [m3]);
    await asOwner(db);
    await db.query("update public.ride_posts set expires_at = now() - interval '5 minutes' where id = $1", [nowPostId]);
    await asUser(db, PASS2);
    await db.query("select public.cancel_ride_match($1, 'Tre gio')", [m3]);
    await asOwner(db);
    const stayedClosed = (await db.query("select status, seats_filled from public.ride_posts where id = $1", [nowPostId])).rows[0];
    assert.equal(stayedClosed.status, "MATCHED");
    assert.equal(stayedClosed.seats_filled, 0);

    // 12. Seat bounds check constraint enforced on ride_posts.
    await assert.rejects(
      db.query(
        `insert into public.ride_posts (
          author_id, role, direction, destination_campus, public_lat, public_lng,
          timing, departure_at, expires_at, seats_total, seats_filled, author_gender, vehicle
        ) values ($1, 'DRIVER', 'TO_CAMPUS', 'CS3_TO_KY', 10.83, 106.66, 'NOW', now(), now() + interval '45 minutes', 2, 3, 'MALE', 'MOTORBIKE')`,
        [DRIVER],
      ),
      /check constraint|ride_posts_seats_filled_check/i,
    );

    // 13. CAMPUS_TO_CAMPUS defaults exact coords to origin campus when omitted.
    await asUser(db, PASS1);
    const c2cId = (
      await db.query("select public.create_ride_post($1::jsonb) as id", [
        JSON.stringify({
          role: "PASSENGER",
          direction: "CAMPUS_TO_CAMPUS",
          origin_campus: "CS1_QUANG_TRUNG",
          destination_campus: "CS2_THU_DUC",
          timing: "NOW",
          seats_total: 1,
          author_gender: "FEMALE",
        }),
      ])
    ).rows[0].id;
    await asOwner(db);
    const c2cPriv = (
      await db.query("select exact_lat, exact_lng from public.ride_post_private_details where post_id = $1", [c2cId])
    ).rows[0];
    assert.equal(c2cPriv.exact_lat, 10.8049);
    assert.equal(c2cPriv.exact_lng, 106.7168);
  } finally {
    await db.close();
  }
});

test("Review only completed matches once and confirm each weekly departure explicitly", async () => {
  const db = await setupDb();
  try {
    const post = JSON.stringify({
      role: "DRIVER", direction: "TO_CAMPUS", destination_campus: "CS3_TO_KY",
      exact_lat: 10.83, exact_lng: 106.66, area_label: "Go Vap", timing: "NOW",
      author_gender: "MALE", vehicle: "MOTORBIKE", contact_phone: "0905555555",
    });
    await asUser(db, ADMIN);
    await assert.rejects(db.query("select public.create_ride_post($1)", [post]), /STUDENT_NOT_VERIFIED/);
    await asUser(db, DRIVER);
    const id = (await db.query("select public.create_ride_post($1) id", [post])).rows[0].id;
    await asUser(db, PASS1);
    const match = (await db.query("select public.request_ride_match($1, 1::smallint, '') id", [id])).rows[0].id;
    const rate = async stars => (await db.query("select public.ride_match_rating($1, $2) r", [match, stars])).rows[0].r;
    const schedule = days => db.query("select public.set_ride_weekdays($1,$2)", [id, days]);
    const schedules = async () => (await db.query("select *, next_departure::text as exact from public.my_ride_schedules()")).rows;
    const confirm = date => db.query("select public.confirm_weekly_ride($1,$2)", [id, date]);
    await assert.rejects(schedule([1]), /FORBIDDEN/);
    await assert.rejects(rate(4), /INVALID_REVIEW/);
    await asUser(db, DRIVER);
    await db.query("select public.respond_ride_match($1,true)", [match]);
    await assert.rejects(rate(4), /INVALID_REVIEW/);
    await db.query("select public.complete_ride_match($1)", [match]);
    await assert.rejects(rate(6), /INVALID_REVIEW/);
    assert.equal((await rate(5)).mine, 5);
    assert.equal((await rate(1)).mine, 5);
    await assert.rejects(schedule([8]), /INVALID_WEEKDAYS/);
    await schedule([1,2,3,4,5,6,7]);
    const [next] = await schedules();
    assert.equal(JSON.stringify(next).includes("0905555555"), false);
    await asUser(db, STRANGER);
    await assert.rejects(rate(1), /FORBIDDEN/);
    await assert.rejects(confirm(next.exact), /INVALID_DEPARTURE/);
    assert.deepEqual(await schedules(), []);
    await asUser(db, PASS1);
    assert.deepEqual(await rate(4), { mine: 4, average: 4, count: 1 });
    await asUser(db, DRIVER);
    assert.equal((await rate(null)).average, 5);
    await assert.rejects(confirm("2000-01-01"), /INVALID_DEPARTURE/);
    await confirm(next.exact);
    await assert.rejects(confirm(next.exact), /INVALID_DEPARTURE/);
    assert.equal((await db.query("select count(*)::int n from public.ride_posts")).rows[0].n, 2);
    await schedule([]);
    assert.deepEqual(await schedules(), []);
  } finally {
    await db.close();
  }
});
