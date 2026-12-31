import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";
import test from "node:test";

if (!process.env.PGLITE_ROOT) {
  throw new Error("Set PGLITE_ROOT to an extracted @electric-sql/pglite package.");
}
const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href);

const makeUid = (n) => `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`;
const DRIVER = makeUid(1);
const P1_ON_ROUTE = makeUid(2);
const P2_BEHIND = makeUid(3);
const P3_LATE = makeUid(4);
const P4_GENDER = makeUid(5);
const P5_BLOCKED = makeUid(6);
const STRANGER = makeUid(7);
const UNVERIFIED = makeUid(8);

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
    create function public.is_admin() returns boolean
      language sql stable security definer set search_path = '' as $$
        select exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
      $$;
    grant execute on function public.is_admin() to authenticated;
  `);

  const profiles = [
    [DRIVER, "Driver", true],
    [P1_ON_ROUTE, "P1 On Route", true],
    [P2_BEHIND, "P2 Behind", true],
    [P3_LATE, "P3 Late", true],
    [P4_GENDER, "P4 Gender", true],
    [P5_BLOCKED, "P5 Blocked", true],
    [STRANGER, "Stranger", true],
    [UNVERIFIED, "Unverified", false],
  ];
  for (let i = 10; i < 25; i++) {
    profiles.push([makeUid(i), `Extra ${i}`, true]);
  }
  for (const [id, name, verified] of profiles) {
    await db.query(
      "insert into public.profiles (id, display_name, student_id_verified) values ($1, $2, $3)",
      [id, name, verified],
    );
  }

  await db.exec(await readFile("supabase/migrations/20261231100000_ride_share_core.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231100100_ride_share_rpc.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261231100200_ride_share_safety_cron.sql", "utf8"));
  return db;
}

async function asUser(db, userId) {
  await db.exec("reset role; set role authenticated;");
  await db.query("select set_config('request.jwt.claim.sub', $1, false)", [userId]);
}

async function createPost(db, payload) {
  const res = await db.query("select public.create_ride_post($1::jsonb) as id", [JSON.stringify(payload)]);
  return res.rows[0].id;
}

test("CS3 corridor matching filters route, time, gender, block, caps at 12, allows unverified browse, and enforces chat rules", async () => {
  const db = await setupDb();
  try {
    // Base departure time within today/tomorrow VN safely (+2h from now).
    const baseMs = Date.now() + 2 * 3600 * 1000;
    const baseDep = new Date(baseMs).toISOString();
    const lateDep = new Date(baseMs + 60 * 60 * 1000).toISOString();

    // Driver: O=(10.8300, 106.6600) -> CS3=(10.8657, 106.6187), FEMALE, prefers ANY.
    await asUser(db, DRIVER);
    const driverPost = await createPost(db, {
      role: "DRIVER",
      direction: "TO_CAMPUS",
      destination_campus: "CS3_TO_KY",
      exact_lat: 10.83,
      exact_lng: 106.66,
      area_label: "Quang Trung",
      timing: "SCHEDULED",
      departure_at: baseDep,
      seats_total: 2,
      author_gender: "FEMALE",
      gender_preference: "ANY",
      vehicle: "MOTORBIKE",
    });

    // P1 on route (~midpoint).
    await asUser(db, P1_ON_ROUTE);
    const p1Post = await createPost(db, {
      role: "PASSENGER",
      direction: "TO_CAMPUS",
      destination_campus: "CS3_TO_KY",
      exact_lat: 10.8478,
      exact_lng: 106.6393,
      area_label: "Midpoint",
      timing: "SCHEDULED",
      departure_at: baseDep,
      seats_total: 1,
      author_gender: "FEMALE",
      gender_preference: "ANY",
    });

    // P2 behind origin (~2km back along opposite direction).
    await asUser(db, P2_BEHIND);
    await createPost(db, {
      role: "PASSENGER",
      direction: "TO_CAMPUS",
      destination_campus: "CS3_TO_KY",
      exact_lat: 10.812,
      exact_lng: 106.68,
      area_label: "Behind",
      timing: "SCHEDULED",
      departure_at: baseDep,
      seats_total: 1,
      author_gender: "FEMALE",
      gender_preference: "ANY",
    });

    // P3 on route but 60m gap.
    await asUser(db, P3_LATE);
    await createPost(db, {
      role: "PASSENGER",
      direction: "TO_CAMPUS",
      destination_campus: "CS3_TO_KY",
      exact_lat: 10.848,
      exact_lng: 106.639,
      area_label: "Late",
      timing: "SCHEDULED",
      departure_at: lateDep,
      seats_total: 1,
      author_gender: "FEMALE",
      gender_preference: "ANY",
    });

    // P4 on route but gender preference incompatible (MALE passenger wants MALE only, driver is FEMALE).
    await asUser(db, P4_GENDER);
    await createPost(db, {
      role: "PASSENGER",
      direction: "TO_CAMPUS",
      destination_campus: "CS3_TO_KY",
      exact_lat: 10.848,
      exact_lng: 106.639,
      area_label: "Gender mismatch",
      timing: "SCHEDULED",
      departure_at: baseDep,
      seats_total: 1,
      author_gender: "MALE",
      gender_preference: "MALE",
    });

    // P5 on route but blocked by driver.
    await asUser(db, P5_BLOCKED);
    await createPost(db, {
      role: "PASSENGER",
      direction: "TO_CAMPUS",
      destination_campus: "CS3_TO_KY",
      exact_lat: 10.848,
      exact_lng: 106.639,
      area_label: "Blocked",
      timing: "SCHEDULED",
      departure_at: baseDep,
      seats_total: 1,
      author_gender: "FEMALE",
      gender_preference: "ANY",
    });

    await asUser(db, DRIVER);
    await db.query("select public.block_ride_user($1)", [P5_BLOCKED]);

    // First corridor check with only P1 qualifying.
    const firstCandidates = (await db.query("select * from public.find_ride_candidates($1)", [driverPost])).rows;
    assert.equal(firstCandidates.length, 1);
    assert.equal(firstCandidates[0].post_id, p1Post);
    assert.ok(firstCandidates[0].cross_track_m < 300, `expected cross_track_m < 300, got ${firstCandidates[0].cross_track_m}`);
    assert.equal(firstCandidates[0].time_gap_min, 0);
    // Ensure no exact coordinates / phone / plate leaked in RPC row.
    assert.equal("exact_lat" in firstCandidates[0], false);
    assert.equal("contact_phone" in firstCandidates[0], false);
    assert.equal("vehicle_plate" in firstCandidates[0], false);

    // Add 14 more on-route passengers (total 15 valid) -> must cap at 12.
    for (let i = 10; i < 24; i++) {
      const uid = makeUid(i);
      await asUser(db, uid);
      await createPost(db, {
        role: "PASSENGER",
        direction: "TO_CAMPUS",
        destination_campus: "CS3_TO_KY",
        exact_lat: 10.8478 + (i - 10) * 0.0001,
        exact_lng: 106.6393 - (i - 10) * 0.0001,
        area_label: `Extra ${i}`,
        timing: "SCHEDULED",
        departure_at: new Date(baseMs + (i - 10) * 60 * 1000).toISOString(),
        seats_total: 1,
        author_gender: "FEMALE",
        gender_preference: "ANY",
      });
    }

    await asUser(db, DRIVER);
    const capped = (await db.query("select * from public.find_ride_candidates($1)", [driverPost])).rows;
    assert.equal(capped.length, 12);

    // Unverified user can browse_ride_posts cleanly (no cross_track/time_gap).
    await asUser(db, UNVERIFIED);
    const browsed = (
      await db.query("select * from public.browse_ride_posts('TO_CAMPUS', 'CS3_TO_KY', 'DRIVER')")
    ).rows;
    assert.equal(browsed.length, 1);
    assert.equal(browsed[0].cross_track_m, null);
    assert.equal(browsed[0].time_gap_min, null);

    // Chat rate limit while PENDING: 3 allowed, 4th fails, resets after counterpart reply.
    await asUser(db, P1_ON_ROUTE);
    const matchId = (
      await db.query("select public.request_ride_match($1, 1::smallint, 'Msg 1') as id", [driverPost])
    ).rows[0].id;
    await db.query("select public.send_ride_message($1, 'Msg 2', null)", [matchId]);
    await db.query("select public.send_ride_message($1, 'Msg 3', null)", [matchId]);
    await assert.rejects(
      db.query("select public.send_ride_message($1, 'Msg 4 should fail', null)", [matchId]),
      /RIDE_CHAT_RATE_LIMIT/,
    );

    // Stranger rejected.
    await asUser(db, STRANGER);
    await assert.rejects(
      db.query("select public.send_ride_message($1, 'Stranger', null)", [matchId]),
      /RIDE_MATCH_FORBIDDEN/,
    );

    // Driver replies -> resets P1's consecutive counter to 0.
    await asUser(db, DRIVER);
    await db.query("select public.send_ride_message($1, 'Ok minh di chung', null)", [matchId]);

    await asUser(db, P1_ON_ROUTE);
    await db.query("select public.send_ride_message($1, 'Reset 1', null)", [matchId]);
    await db.query("select public.send_ride_message($1, 'Reset 2', null)", [matchId]);
    await db.query("select public.send_ride_message($1, 'Reset 3', null)", [matchId]);
    await assert.rejects(
      db.query("select public.send_ride_message($1, 'Reset 4 fails', null)", [matchId]),
      /RIDE_CHAT_RATE_LIMIT/,
    );

    // Match closed after chat_closes_at rejects messages.
    await db.exec("reset role;");
    await db.query(
      "update public.ride_matches set chat_closes_at = now() - interval '1 minute' where id = $1",
      [matchId],
    );
    await asUser(db, DRIVER);
    await assert.rejects(
      db.query("select public.send_ride_message($1, 'Too late', null)", [matchId]),
      /RIDE_CHAT_CLOSED/,
    );
  } finally {
    await db.close();
  }
});
