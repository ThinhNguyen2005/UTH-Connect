import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";
import test from "node:test";

if (!process.env.PGLITE_ROOT) throw new Error("Set PGLITE_ROOT to an extracted @electric-sql/pglite package.");
const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href);

test("Lost & Found visibility, ownership, moderation and storage deletion stay role-scoped", async () => {
  const db = new PGlite();
  const student = "11111111-1111-4111-8111-111111111111";
  const other = "22222222-2222-4222-8222-222222222222";
  const admin = "33333333-3333-4333-8333-333333333333";
  await db.exec(`
    create role anon; create role authenticated;
    create schema auth; create schema storage;
    grant usage on schema storage to authenticated;
    create table storage.objects (bucket_id text, name text, owner_id text);
    alter table storage.objects enable row level security;
    grant delete on storage.objects to authenticated;
    grant select on storage.objects to anon, authenticated;
    create policy public_lost_found_objects on storage.objects for select using (bucket_id = 'lost-found');
    create function auth.uid() returns uuid language sql stable as $$
      select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
    create table public.profiles (id uuid primary key, role text not null);
    insert into public.profiles values ('${student}', 'student'), ('${other}', 'student'), ('${admin}', 'admin');
    create function public.is_admin() returns boolean language sql stable security definer set search_path = '' as $$
      select exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin') $$;
    create table public.lost_found_items (
      id uuid primary key default gen_random_uuid(), title text not null, description text not null default '',
      kind text not null, category text not null, location text not null, date text not null,
      contact_name text not null default '', contact_phone text not null, image_url text,
      is_resolved boolean not null default false, user_id uuid, created_at timestamptz not null default now(),
      updated_at timestamptz not null default now()
    );
    alter table public.lost_found_items enable row level security;
    grant select on public.lost_found_items to anon, authenticated;
    grant insert (title,description,kind,category,location,date,contact_name,contact_phone,image_url,user_id) on public.lost_found_items to authenticated;
    grant update (title,description,kind,category,location,date,contact_name,contact_phone,image_url,is_resolved,user_id) on public.lost_found_items to authenticated;
    grant delete on public.lost_found_items to authenticated;
    create policy lost_found_select_all on public.lost_found_items for select using (true);
    create policy lost_found_insert_all on public.lost_found_items for insert to authenticated with check (user_id = auth.uid());
    create policy lost_found_update_all on public.lost_found_items for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());
    create policy lost_found_delete_all on public.lost_found_items for delete to authenticated using (user_id = auth.uid());
    insert into public.lost_found_items (id,title,kind,category,location,date,contact_phone,user_id) values
      ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa','Visible listing','LOST','OTHER','CS1','2026-12-19','0900000000','${student}'),
      ('bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb','Hidden listing','FOUND','OTHER','CS2','2026-12-19','0900000001','${other}');
    insert into storage.objects values ('lost-found','items/${other}/bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb.jpg','${other}');
  `);
  await db.exec(await readFile("supabase/migrations/20261219020000_lost_found_moderation.sql", "utf8"));

  await db.query("select set_config('request.jwt.claim.sub', $1, false)", [admin]);
  assert.equal((await db.query("select public.is_admin() as admin")).rows[0].admin, true);
  await db.query("update public.lost_found_items set is_hidden = true where id = $1", ["bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"]);
  await db.query("select set_config('request.jwt.claim.sub', '', false)");
  await db.exec("set role anon");
  assert.deepEqual((await db.query("select title from public.lost_found_items order by title")).rows, [{ title: "Visible listing" }]);
  await db.exec("reset role; set role authenticated");
  await db.query("select set_config('request.jwt.claim.sub', $1, false)", [student]);
  assert.equal((await db.query("select title from public.lost_found_items order by title")).rows.length, 1);
  await db.query("update public.lost_found_items set is_hidden = true where id = $1", ["aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"])
    .then(() => assert.fail("Owner must not hide or unhide a listing"), (error) => assert.match(error.message, /Only administrators/));
  await db.query("update public.lost_found_items set user_id = $1 where id = $2", [other, "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"])
    .then(() => assert.fail("Owner must not transfer a listing"), (error) => assert.match(error.message, /Only administrators/));
  assert.equal((await db.query("delete from storage.objects where name = $1 returning name", [`items/${other}/bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb.jpg`])).rows.length, 0);
  await db.exec("reset role; set role authenticated");
  await db.query("select set_config('request.jwt.claim.sub', $1, false)", [admin]);
  assert.equal((await db.query("select public.is_admin() as admin")).rows[0].admin, true);
  assert.equal((await db.query("select title from public.lost_found_items")).rows.length, 2);
  await db.query("update public.lost_found_items set is_hidden = true where id = $1", ["aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"]);
  assert.equal((await db.query("delete from storage.objects where name = $1 returning name", [`items/${other}/bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb.jpg`])).rows.length, 1);
  await db.exec("reset role");
  assert.equal((await db.query("select title from public.lost_found_items where id = $1", ["aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"])).rows[0].title, "Visible listing");
  await db.close();
});
