// Local policy contract only. PGlite fixtures do not prove deployed Supabase RLS state.
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";

if (!process.env.PGLITE_ROOT) throw new Error("Set PGLITE_ROOT to the @electric-sql/pglite package directory.");
const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href);
const db = new PGlite();
const organizer = "10000000-0000-4000-8000-000000000001";
const legacyLecturer = "10000000-0000-4000-8000-000000000002";
const admin = "10000000-0000-4000-8000-000000000003";
const student = "10000000-0000-4000-8000-000000000004";

try {
  await db.exec(`
    create role authenticated;
    create role anon;
    create schema auth;
    create schema storage;
    create table auth.users (id uuid primary key, raw_app_meta_data jsonb not null default '{}');
    create type public.user_role as enum ('student', 'organizer', 'lecturer', 'admin');
    create table public.profiles (
      id uuid primary key, role public.user_role not null, email text,
      display_name text, student_id text
    );
    create table public.user_roles (
      user_id uuid not null, role public.user_role not null, unique (user_id, role)
    );
    create table public.notifications (
      id uuid primary key, user_id uuid, recipient_id uuid, category text, is_pinned boolean,
      type text not null default 'SYSTEM', target_id uuid, is_read boolean not null default false,
      published_at timestamptz not null default now(), title text not null default '', content text not null default ''
    );
    create table storage.objects (bucket_id text, name text, owner_id text);
    create function auth.uid() returns uuid language sql stable
      as $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
    create function storage.foldername(name text) returns text[] language sql immutable
      as $$ select string_to_array(name, '/') $$;
    create function public.is_admin() returns boolean language sql stable
      as $$ select exists(select 1 from public.profiles where id=auth.uid() and role='admin') $$;
    create function public.is_lecturer() returns boolean language sql stable
      as $$ select exists(select 1 from public.profiles where id=auth.uid() and role in ('admin','lecturer')) $$;
    create function public.admin_set_user_role(uuid, public.user_role) returns void
      language plpgsql as $$ begin return; end $$;
    create policy notifications_insert on public.notifications for insert to authenticated with check (false);
    create policy notifications_select on public.notifications for select to authenticated using (true);
    create policy notifications_update_staff on public.notifications for update to authenticated
      using (true) with check (true);
    create policy notifications_delete on public.notifications for delete to authenticated using (true);
    create policy notifications_update_read_own on public.notifications for update to authenticated
      using (user_id = (select auth.uid()) or recipient_id = (select auth.uid()))
      with check ((user_id = (select auth.uid()) or recipient_id = (select auth.uid())) and is_read is true);
    create function public.protect_notification_fields() returns trigger language plpgsql as $$ begin return new; end $$;
    create trigger tr_protect_notification_fields before update on public.notifications
      for each row execute function public.protect_notification_fields();
    insert into public.profiles (id, role, email, display_name, student_id) values
      ('${organizer}', 'organizer', 'organizer@uth.edu.vn', 'Organizer', '23510001'),
      ('${legacyLecturer}', 'lecturer', 'legacy@uth.edu.vn', 'Legacy account', '23510002'),
      ('${admin}', 'admin', 'admin@uth.edu.vn', 'Admin', '23510003'),
      ('${student}', 'student', 'student@uth.edu.vn', 'Student', '23510004');
    insert into auth.users (id) values ('${organizer}'), ('${legacyLecturer}'), ('${admin}'), ('${student}');
    insert into public.user_roles values ('${legacyLecturer}', 'lecturer');
    create function public.handle_profile_role_sync() returns trigger
      language plpgsql security definer set search_path = '' as $$
      begin
        insert into public.user_roles(user_id, role) values (new.id, new.role)
        on conflict (user_id, role) do nothing;
        update auth.users set raw_app_meta_data = coalesce(raw_app_meta_data, '{}'::jsonb)
          || jsonb_build_object('role', new.role::text) where id = new.id;
        return new;
      end $$;
    create trigger tr_sync_profile_role after update of role on public.profiles
      for each row execute function public.handle_profile_role_sync();
    grant usage on schema auth, storage to authenticated;
    grant execute on function auth.uid() to authenticated;
    grant select on public.profiles to authenticated;
    grant select on public.user_roles to authenticated;
    grant select on auth.users to authenticated;
    grant insert on public.notifications to authenticated;
    grant select, update on public.notifications to authenticated;
    grant insert, delete on storage.objects to authenticated;
    alter table public.notifications enable row level security;
    alter table storage.objects enable row level security;
    create policy media_uploads_owner_insert on storage.objects for insert to authenticated
      with check (
        bucket_id = 'media_uploads'
        and (storage.foldername(name))[1] = (select auth.uid())::text
        and name ~ '^[^/]+/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.webp$'
      );
  `);
  await db.exec(await readFile("supabase/migrations/20261219000000_organizer_activity_announcements.sql", "utf8"));
  await db.exec(await readFile("supabase/migrations/20261219010000_remove_lecturer_role.sql", "utf8"));
  await db.exec(`
    create policy notifications_update on public.notifications for update to authenticated
      using (true) with check (true);
  `);
  await db.exec(await readFile("supabase/migrations/20261219010000_remove_lecturer_role.sql", "utf8"));
  await db.exec("set role authenticated");

  const setActor = async (id) => db.query("select set_config('request.jwt.claim.sub', $1, false)", [id]);
  const insertNotice = async (id, category, recipientId = null, pinned = false) => {
    await setActor(id);
    return db.query(
      "insert into public.notifications (id, user_id, recipient_id, category, is_pinned) values(gen_random_uuid(), null, $1, $2, $3)",
      [recipientId, category, pinned],
    );
  };

  await insertNotice(organizer, "ACTIVITIES");
  await setActor(organizer);
  const organizerUpdate = await db.query("update public.notifications set title = 'Changed' where category = 'ACTIVITIES' returning id");
  assert.equal(organizerUpdate.rows.length, 0, "organizers may publish scoped activity notices but cannot edit them");
  await assert.rejects(insertNotice(organizer, "GENERAL"), /row-level security/i);
  await assert.rejects(insertNotice(organizer, "ACTIVITIES", student), /row-level security/i);
  await assert.rejects(insertNotice(organizer, "ACTIVITIES", null, true), /row-level security/i);
  const legacyUpdatePolicy = await db.query("select count(*)::int as count from pg_policies where schemaname = 'public' and tablename = 'notifications' and policyname = 'notifications_update'");
  assert.equal(legacyUpdatePolicy.rows[0].count, 0, "stale permissive update policy is removed");
  await setActor(organizer);
  await assert.rejects(db.query(
    "insert into public.notifications (id, category, type) values(gen_random_uuid(), 'ACTIVITIES', 'INCIDENT_RESOLVED')",
  ), /row-level security/i);
  await setActor(legacyLecturer);
  await assert.rejects(insertNotice(legacyLecturer, "ACTIVITIES"), /row-level security/i);
  const demoted = await db.query("select role::text as role from public.profiles where id = $1", [legacyLecturer]);
  assert.equal(demoted.rows[0].role, "student");
  const staleAssignments = await db.query("select count(*)::int as count from public.user_roles where user_id = $1", [legacyLecturer]);
  assert.equal(staleAssignments.rows[0].count, 1);
  const syncedLegacyAssignment = await db.query("select role::text as role from public.user_roles where user_id = $1", [legacyLecturer]);
  assert.equal(syncedLegacyAssignment.rows[0].role, "student");
  const syncedLegacyMetadata = await db.query("select raw_app_meta_data ->> 'role' as role from auth.users where id = $1", [legacyLecturer]);
  assert.equal(syncedLegacyMetadata.rows[0].role, "student");
  await setActor(organizer);
  await assert.rejects(db.query("select * from public.find_announcement_recipient('23510004')"), /Không có quyền/i);
  await setActor(admin);
  await assert.rejects(db.query("select public.admin_set_user_role($1, 'lecturer')", [student]), /INVALID_ROLE/);
  await db.query("select public.admin_set_user_role($1, 'organizer')", [legacyLecturer]);
  const updatedRoleSet = await db.query("select role::text as role from public.user_roles where user_id = $1", [legacyLecturer]);
  assert.deepEqual(updatedRoleSet.rows.map((row) => row.role), ["organizer"]);
  const updatedRoleMetadata = await db.query("select raw_app_meta_data ->> 'role' as role from auth.users where id = $1", [legacyLecturer]);
  assert.equal(updatedRoleMetadata.rows[0].role, "organizer");
  const recipient = await db.query("select * from public.find_announcement_recipient('23510004')");
  assert.equal(recipient.rows[0].id, student);
  await insertNotice(admin, "TUITION");
  await assert.rejects(insertNotice(student, "ACTIVITIES"), /row-level security/i);

  await setActor(organizer);
  await db.query("insert into storage.objects values ('media_uploads', $1, $2)", [
    `${organizer}/announcement-10000000-0000-4000-8000-000000000001.webp`, organizer,
  ]);
  await db.query("insert into storage.objects values ('media_uploads', $1, $2)", [
    `${organizer}/10000000-0000-4000-8000-000000000002.webp`, organizer,
  ]);
  await setActor(student);
  await assert.rejects(db.query("insert into storage.objects values ('media_uploads', $1, $2)", [
    `${student}/announcement-10000000-0000-4000-8000-000000000001.webp`, student,
  ]), /row-level security/i);

  await db.exec("reset role");
  await assert.rejects(db.query("update public.profiles set role = 'lecturer' where id = $1", [student]), /check constraint/i);
  await db.exec("set role authenticated");

  await setActor(admin);
  await db.query("insert into public.notifications (id, title, published_at) values (gen_random_uuid(), 'Future notice', now() + interval '1 day')");
  await db.query("insert into public.notifications (id, user_id, recipient_id, title, content) values (gen_random_uuid(), $1, $1, 'Notice', 'Body')", [student]);
  await setActor(student);
  const futureNotice = await db.query("select count(*)::int as count from public.notifications where title = 'Future notice'");
  assert.equal(futureNotice.rows[0].count, 0);
  await db.query("update public.notifications set is_read = true where user_id = $1", [student]);
  await assert.rejects(db.query("update public.notifications set title = 'Changed' where user_id = $1", [student]), /Only administrators may edit/i);
  await assert.rejects(db.query("update public.notifications set is_read = false where user_id = $1", [student]), /Only administrators may clear/i);

  console.log("PASS organizer activity-only notices, staff notices, student denial, and owner-scoped covers (PGlite fixtures)");
} finally {
  await db.close();
}
