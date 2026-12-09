import assert from "node:assert/strict";
import { readFile, writeFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";

if (!process.env.PGLITE_ROOT) throw new Error("Set PGLITE_ROOT to the @electric-sql/pglite package directory.");
const { PGlite } = await import(pathToFileURL(resolve(process.env.PGLITE_ROOT, "dist/index.js")).href);
const db = new PGlite();
const seed = await readFile(new URL("../seeds/issue_151_demo.sql", import.meta.url), "utf8");
const fixturePath = new URL("../../app/src/androidTest/assets/issue151-reels.json", import.meta.url);

try {
  await db.exec(`
    begin;
    create schema auth;
    create role anon;
    create role authenticated;
    create function auth.uid() returns uuid language sql stable
      as $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
    create function public.is_admin() returns boolean language sql stable
      as $$ select false $$;
    create function public.is_lecturer() returns boolean language sql stable
      as $$ select false $$;
    grant usage on schema auth to authenticated;

    create type public.notification_category as enum ('ACADEMIC', 'EXAMINATION', 'TUITION', 'ACTIVITIES', 'GENERAL');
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
      recipient_id uuid,
      user_id uuid,
      type text not null default 'SYSTEM',
      is_read boolean not null default false,
      target_id uuid
    );
    alter table public.notifications enable row level security;
    grant select on public.notifications to authenticated;
    create policy notifications_select on public.notifications for select to authenticated
    using (
      (select public.is_admin())
      or ((select public.is_lecturer()) and user_id is null and recipient_id is null)
      or (published_at <= statement_timestamp() and
        (user_id = (select auth.uid()) or recipient_id = (select auth.uid()) or (user_id is null and recipient_id is null)))
    );

    create table public.reels_videos (
      id uuid primary key default gen_random_uuid(),
      youtube_video_id text not null unique check (youtube_video_id ~ '^[A-Za-z0-9_-]{11}$'),
      title text not null default '' check (char_length(title) <= 200),
      description text not null default '' check (char_length(description) <= 2000),
      author_name text not null default '',
      author_label text generated always as (author_name) stored,
      campus text,
      aspect_ratio text not null default '9:16' check (aspect_ratio in ('9:16', '16:9', '1:1')),
      is_published boolean not null default false,
      sort_order integer not null default 0,
      like_count bigint not null default 0 check (like_count >= 0),
      created_by uuid default auth.uid(),
      created_at timestamptz not null default now(),
      direct_video_url text
    );
    alter table public.reels_videos enable row level security;
    grant select on public.reels_videos to authenticated;
    create policy reels_read on public.reels_videos for select to authenticated using (is_published or public.is_admin());

    insert into public.notifications (title) values
      ('Khám sk toàn server'), ('Test 3'), ('T'), ('Test'), ('Test'), ('Test chung #1'),
      ('Thì giữa kỳ môn GT1'), ('Hoi nghi chuyen de'), ('Thay doi lop hoc qua H999'), ('Giao lưu thần tượng');
    insert into public.notifications (title, recipient_id)
      values ('Test', '15100000-0000-4000-8000-100000000001');
    insert into public.notifications (title, published_at)
      values ('Phiên hỗ trợ học tập theo lịch hẹn', now() + interval '2 days');
    insert into public.reels_videos (youtube_video_id, sort_order, is_published)
      values ('naeaYcV18wc', 1, true), ('wb8-3c1F57A', 2, true), ('AzbOuE8u090', 3, true), ('wh4Mn3fpJrE', 4, true);
    commit;
  `);

  await assert.rejects(db.exec(seed), /local QA verifier/);
  await db.exec(`
    rollback;
    create schema issue151_qa;
    create table issue151_qa.local_fixture (id int primary key);
    create function issue151_qa.reject_dispatch() returns trigger language plpgsql
      as $$ begin raise exception 'Unexpected notification dispatch'; end $$;
    create trigger issue151_qa_dispatch after insert on public.notifications
      for each row execute function issue151_qa.reject_dispatch();
  `);
  await assert.rejects(db.exec(seed), /notification dispatch enabled/);
  await db.exec("rollback; drop trigger issue151_qa_dispatch on public.notifications");

  const original = await db.query("select id, created_at from public.reels_videos order by sort_order");
  // Two runs prove that the data seed can be reapplied without duplicates.
  await db.exec(seed);
  await db.exec(seed);
  const loaded = await db.query("select * from public.reels_videos order by sort_order");
  assert.deepEqual(loaded.rows.map(({ id, created_at }) => ({ id, created_at })), original.rows);
  await db.exec("delete from public.reels_videos");
  await db.exec(seed);
  const fromEmpty = await db.query("select * from public.reels_videos order by sort_order");
  const catalogue = ({ id, created_at, ...metadata }) => metadata;
  assert.deepEqual(fromEmpty.rows.map(catalogue), loaded.rows.map(catalogue));
  const privateRows = await db.query("select id from public.notifications where title = 'Test' and recipient_id is not null");
  assert.equal(privateRows.rows.length, 1, "simulated personal row must survive campus cleanup");

  await db.exec("set role authenticated; set request.jwt.claim.sub = '15100000-0000-4000-8000-200000000001';");
  const news = await db.query("select title, category, is_pinned, author, summary, content from public.notifications order by is_pinned desc, published_at desc");
  assert.equal(news.rows.length, 10, "student feed contains only the ten published announcements");
  const categories = Object.fromEntries(news.rows.reduce((counts, row) => {
    assert.ok(row.author.trim() && row.summary.trim() && row.content.includes("dữ liệu minh họa"));
    counts.set(row.category, (counts.get(row.category) ?? 0) + 1);
    return counts;
  }, new Map()));
  assert.deepEqual(categories, { ACADEMIC: 2, EXAMINATION: 2, TUITION: 2, ACTIVITIES: 2, GENERAL: 2 });
  assert.equal(news.rows.filter((row) => row.is_pinned).length, 2);

  const videos = await db.query("select * from public.reels_videos order by sort_order");
  assert.equal(videos.rows.length, 4);
  for (const row of videos.rows) {
    assert.ok(row.title.trim() && row.description.trim() && row.campus.trim() && row.author_name.trim());
    assert.equal(row.author_label, row.author_name);
    assert.equal(row.aspect_ratio, "9:16");
    assert.equal(row.is_published, true);
  }
  assert.deepEqual(videos.rows.map((row) => row.sort_order), [1, 2, 3, 4]);
  await db.exec("reset role; set role anon;");
  await assert.rejects(db.query("select id from public.notifications"), { code: "42501" });
  await assert.rejects(db.query("select id from public.reels_videos"), { code: "42501" });

  const reelsFixture = videos.rows.map((row) => ({
    id: row.id, youtube_video_id: row.youtube_video_id, title: row.title,
    description: row.description, author_name: row.author_name, campus: row.campus,
    aspect_ratio: row.aspect_ratio, sort_order: row.sort_order, created_at: new Date(row.created_at).toISOString(),
  }));
  if (process.argv.includes("--write-fixture")) {
    await writeFile(fixturePath, JSON.stringify(reelsFixture, null, 2) + "\n", "utf8");
  } else {
    assert.deepEqual(JSON.parse(await readFile(fixturePath, "utf8")), reelsFixture);
  }
  console.log(JSON.stringify({ publicNotices: news.rows.length, categories, pinned: 2, completeReels: 4,
    campusCleanup: "passed", studentVisibility: "passed", guestDenied: "passed", idempotence: "passed" }, null, 2));
} finally {
  await db.close();
}
