import assert from "node:assert/strict";
import test from "node:test";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";

if (!process.env.PGLITE_ROOT) throw new Error("Set PGLITE_ROOT to the extracted @electric-sql/pglite package directory");
const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href);
const db = new PGlite();
const actor = "10000000-0000-4000-8000-000000000001";
const owner = "10000000-0000-4000-8000-000000000002";

function policyFromMigration(source, name) {
  const statement = source.match(new RegExp(`drop policy if exists ${name}[^;]*;\\s*create policy ${name}[^;]*;`, "i"));
  assert.ok(statement, `production migration must define ${name}`);
  return statement[0];
}

const [housingMigration, eventsMigration, booksMigration] = await Promise.all([
  readFile("supabase/migrations/20261114000000_housing_pre_moderation.sql", "utf8"),
  readFile("supabase/migrations/20261103010000_secure_core_workflows.sql", "utf8"),
  readFile("supabase/migrations/20261110000000_book_market.sql", "utf8"),
]);

await db.exec(`
  create role anon;
  create role authenticated;
  create schema auth;
  create function auth.uid() returns uuid language sql stable as 'select ''${actor}''::uuid';
  create function public.is_admin() returns boolean language sql stable as 'select false';
  create function public.is_organizer() returns boolean language sql stable as 'select false';
  create table public.profiles (id uuid primary key, student_id_verified boolean not null default false);
  create table public.housing_posts (
    id uuid primary key, author_id uuid not null, status text not null, type text not null,
    campus text not null, title text not null, address_label text not null,
    monthly_rent_vnd integer not null, available_slots integer not null,
    amenities text[] not null, created_at timestamptz not null
  );
  create table public.events (
    id uuid primary key, organizer_id uuid not null, status text not null,
    title text not null, location text, campus text, start_at timestamptz not null,
    end_at timestamptz not null, registration_deadline timestamptz,
    max_participants integer not null, current_registered integer not null, category text
  );
  create table public.book_listings (
    id uuid primary key, status text not null, title text not null, subject text not null,
    condition text not null, deal_type text not null, price_vnd bigint, created_at timestamptz not null
  );
  alter table public.housing_posts enable row level security;
  alter table public.events enable row level security;
  alter table public.book_listings enable row level security;
  grant usage on schema public, auth to authenticated;
  grant select on public.profiles, public.housing_posts, public.events, public.book_listings to authenticated;
`);

await db.exec(policyFromMigration(housingMigration, "housing_posts_select"));
await db.exec(policyFromMigration(eventsMigration, "events_select"));
await db.exec(policyFromMigration(booksMigration, "book_listings_read"));

await db.exec(`
  insert into public.profiles (id, student_id_verified) values ('${actor}', false), ('${owner}', true);
  insert into public.events (id, organizer_id, status, title, start_at, end_at, max_participants, current_registered)
    values
      ('20000000-0000-4000-8000-000000000001', '${owner}', 'PUBLISHED', 'Public event', now(), now() + interval '1 day', 10, 1),
      ('20000000-0000-4000-8000-000000000002', '${owner}', 'DRAFT', 'Private event', now(), now() + interval '1 day', 10, 1);
  insert into public.housing_posts (id, author_id, status, type, campus, title, address_label, monthly_rent_vnd, available_slots, amenities, created_at)
    values ('30000000-0000-4000-8000-000000000001', '${owner}', 'OPEN', 'ROOM_FOR_RENT', 'CS1_QUANG_TRUNG', 'Room', 'District 1', 1800000, 2, '{}', now());
  insert into public.book_listings (id, status, title, subject, condition, deal_type, price_vnd, created_at)
    values ('40000000-0000-4000-8000-000000000001', 'AVAILABLE', 'Book', 'Math', 'GOOD', 'SALE', 80000, now());
`);

const visibleIds = async (query) => (await db.query(query)).rows.map((row) => row.id);
const snapshot = async () => (await Promise.all([
  db.query("select to_jsonb(h) as row from public.housing_posts h order by id"),
  db.query("select to_jsonb(e) as row from public.events e order by id"),
  db.query("select to_jsonb(b) as row from public.book_listings b order by id"),
])).map(({ rows }) => rows.map(({ row }) => row));

test("TC153: authenticated non-organizer sees published events, not another organizer's draft", async () => {
  await db.exec("set role authenticated");
  try {
    assert.deepEqual(await visibleIds("select id from public.events order by id"), ["20000000-0000-4000-8000-000000000001"]);
  } finally {
    await db.exec("reset role");
  }
});

test("TC159: an RLS-hidden open housing row yields an empty result", async () => {
  await db.exec("set role authenticated");
  try {
    assert.deepEqual(await visibleIds("select id from public.housing_posts where status = 'OPEN'"), []);
  } finally {
    await db.exec("reset role");
  }
});

test("TC157: a fresh detail lookup is denied after listing permissions are revoked", async () => {
  const listingId = "30000000-0000-4000-8000-000000000001";
  await db.query("update public.profiles set student_id_verified = true where id = $1::uuid", [actor]);
  await db.exec("set role authenticated");
  try {
    assert.deepEqual(await visibleIds(`select id from public.housing_posts where id = '${listingId}'`), [listingId]);
  } finally {
    await db.exec("reset role");
  }
  await db.query("update public.profiles set student_id_verified = false where id = $1::uuid", [actor]);
  await db.exec("set role authenticated");
  try {
    assert.deepEqual(await visibleIds(`select id from public.housing_posts where id = '${listingId}'`), []);
  } finally {
    await db.exec("reset role");
  }
});

test("TC318: assistant-shaped public SELECTs leave business rows unchanged", async () => {
  const before = await snapshot();
  await db.exec("set role authenticated");
  try {
    await db.query("select id,status,type,campus,title,address_label,monthly_rent_vnd,available_slots,amenities,created_at from public.housing_posts where status = 'OPEN' and available_slots > 0 and type in ('ROOM_FOR_RENT', 'LOOKING_FOR_ROOMMATE') order by created_at desc,id asc limit 50");
    await db.query("select id,status,title,location,campus,start_at,end_at,registration_deadline,max_participants,current_registered,category from public.events where status in ('PUBLISHED', 'HAPPENING') order by start_at asc,id asc limit 50");
    await db.query("select id,status,title,subject,condition,deal_type,price_vnd,created_at from public.book_listings where status = 'AVAILABLE' order by created_at desc,id asc limit 50");
  } finally {
    await db.exec("reset role");
  }
  assert.deepEqual(await snapshot(), before);
});

test.after(async () => db.close());
