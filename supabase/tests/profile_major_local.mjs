// Run with PGLITE_ROOT pointing to the @electric-sql/pglite package directory.
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import { pathToFileURL } from 'node:url'

const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, 'dist/index.js')).href)
const db = new PGlite()
const migration = name => readFile(new URL('../migrations/' + name, import.meta.url), 'utf8')
const core = await migration('20261103010000_secure_core_workflows.sql')
const contacts = await migration('20261104000000_auth_security_expansion.sql')
const major = await migration('20261221090327_edit_profile_major.sql')

await db.exec(`
  create role authenticated;
  create schema auth;
  create function auth.uid() returns int language sql as 'select 1';
  create table public.profiles (
    id int primary key, student_id text, student_id_verified boolean, role text, class_name text,
    faculty text, major text, display_name text, avatar_url text, phone_number text
  );
  insert into public.profiles (id) values (1), (2);
  grant select on public.profiles to authenticated;
  alter table public.profiles enable row level security;
  create policy profiles_select on public.profiles for select using (true);
  ${core.match(/create policy profiles_update[^;]+;/)[0]}
  ${contacts.match(/alter table public.profiles\s+add column if not exists personal_email[^;]+;/)[0]}
  ${contacts.match(/grant update \(display_name[^;]+;/)[0]}
  ${major}
  set role authenticated;
`)

await db.exec("update profiles set phone_number = '0912345678', major = 'Kỹ thuật phần mềm'")
const { rows } = await db.query('select major, phone_number from profiles order by id')
assert.deepEqual(rows, [
  { major: 'Kỹ thuật phần mềm', phone_number: '0912345678' },
  { major: null, phone_number: null },
])
for (const field of ['student_id', 'student_id_verified', 'role', 'class_name', 'faculty']) {
  await assert.rejects(db.exec(`update profiles set ${field} = null`), { code: '42501' })
}
for (const invalid of ['a'.repeat(201), 'two\nlines']) {
  await assert.rejects(db.query("update profiles set major = $1, phone_number = '0900000000'", [invalid]), { code: '23514' })
}
assert.deepEqual((await db.query('select major, phone_number from profiles order by id')).rows, rows)
await db.exec("update profiles set major = ''")
assert.equal((await db.query('select major from profiles where id = 1')).rows[0].major, null)
await db.close()
