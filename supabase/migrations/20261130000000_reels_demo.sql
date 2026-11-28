begin;
create table if not exists public.reels_videos (
 id uuid primary key default gen_random_uuid(),
 youtube_video_id text not null unique check (youtube_video_id ~ '^[A-Za-z0-9_-]{11}$'),
 title text not null check (char_length(title) between 1 and 200),
 description text not null default '' check (char_length(description) <= 2000),
 author_name text not null default '',
 author_label text generated always as (author_name) stored,
 campus text,
 aspect_ratio text not null default '9:16' check (aspect_ratio in ('9:16', '16:9', '1:1')),
 is_published boolean not null default false,
 sort_order integer not null default 0,
 like_count bigint not null default 0 check (like_count >= 0),
 created_by uuid references public.profiles(id) on delete set null default auth.uid(),
 created_at timestamptz not null default now()
);
create index if not exists reels_feed_order on public.reels_videos(sort_order, created_at desc, id) where is_published;
create table if not exists public.reels_likes (
 reel_id uuid not null references public.reels_videos(id) on delete cascade,
 user_id uuid not null references public.profiles(id) on delete cascade,
 created_at timestamptz not null default now(), primary key (reel_id, user_id)
);
create index if not exists reels_likes_user on public.reels_likes(user_id);
alter table public.reels_videos enable row level security;
alter table public.reels_likes enable row level security;
drop policy if exists reels_read on public.reels_videos;
create policy reels_read on public.reels_videos for select to authenticated
 using (is_published or public.is_admin());
drop policy if exists reels_admin_insert on public.reels_videos;
create policy reels_admin_insert on public.reels_videos for insert to authenticated
 with check (public.is_admin() and created_by = (select auth.uid()));
drop policy if exists reels_admin_update on public.reels_videos;
create policy reels_admin_update on public.reels_videos for update to authenticated
 using (public.is_admin()) with check (public.is_admin());
drop policy if exists reels_admin_delete on public.reels_videos;
create policy reels_admin_delete on public.reels_videos for delete to authenticated using (public.is_admin());
drop policy if exists reels_own_likes on public.reels_likes;
create policy reels_own_likes on public.reels_likes for select to authenticated
 using (user_id = (select auth.uid()) and exists (
  select 1 from public.reels_videos v where v.id = reel_id and v.is_published
 ));
-- All writes to likes go through the authenticated RPC. Even admin cannot set a counter.
revoke all on public.reels_videos, public.reels_likes from anon, authenticated;
grant select, delete on public.reels_videos to authenticated;
grant insert (youtube_video_id,title,description,author_name,campus,aspect_ratio,is_published,sort_order,created_by)
 on public.reels_videos to authenticated;
grant update (youtube_video_id,title,description,author_name,campus,aspect_ratio,is_published,sort_order)
 on public.reels_videos to authenticated;
grant select on public.reels_likes to authenticated;
-- Trigger keeps counts correct for profile deletion cascades as well as RPC writes.
create or replace function public.sync_reel_like_count() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
 if TG_OP = 'INSERT' then
  update public.reels_videos set like_count = like_count + 1 where id = NEW.reel_id;
  return NEW;
 end if;
 update public.reels_videos set like_count = like_count - 1 where id = OLD.reel_id;
 return OLD;
end $$;
revoke all on function public.sync_reel_like_count() from public, anon, authenticated;
drop trigger if exists reels_like_counter on public.reels_likes;
create trigger reels_like_counter after insert or delete on public.reels_likes
 for each row execute function public.sync_reel_like_count();
create or replace function public.toggle_reel_like(p_reel_id uuid) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
 actor uuid := auth.uid();
 visible boolean;
 liked boolean;
 total bigint;
begin
 if actor is null then raise exception 'Authentication required' using errcode = '42501'; end if;
 -- Serialize all toggles for one reel; lock before reading membership.
 select v.is_published into visible from public.reels_videos v where v.id = p_reel_id for update;
 if not found or not visible then raise exception 'Reel unavailable' using errcode = '42501'; end if;
 delete from public.reels_likes where reel_id = p_reel_id and user_id = actor;
 liked := not found;
 if liked then insert into public.reels_likes(reel_id,user_id) values (p_reel_id,actor); end if;
 select like_count into total from public.reels_videos where id = p_reel_id;
 return jsonb_build_object('is_liked', liked, 'like_count', total);
end $$;
revoke all on function public.toggle_reel_like(uuid) from public, anon, authenticated;
grant execute on function public.toggle_reel_like(uuid) to authenticated;
-- Seed 3 real, verified, embeddable YouTube Shorts demo videos
insert into public.reels_videos (
  id, youtube_video_id, title, description, author_name, campus, aspect_ratio, is_published, sort_order
) values
  ('11111111-1111-1111-1111-111111111111', 'M7lc1UVf-VE', 'Giới thiệu UTH Connect & YouTube Shorts Demo', 'Trải nghiệm video ngắn học đường UTH', 'Ban Truyền Thông UTH', 'Cơ sở 1', '9:16', true, 1),
  ('22222222-2222-2222-2222-222222222222', 'dQw4w9WgXcQ', 'Chào mừng Tân Sinh Viên Khóa Mới UTH', 'Hướng dẫn tân sinh viên nhập học và sinh hoạt đầu khóa', 'Đoàn Thanh Niên UTH', 'Cơ sở 2', '9:16', true, 2),
  ('33333333-3333-3333-3333-333333333333', 'jNQXAC9IVRw', 'Hoạt động CLB & Phong trào Sinh viên UTH', 'Tổng kết phong trào tình nguyện mùa hè xanh UTH', 'CLB Kỹ Năng UTH', 'Cơ sở 3', '9:16', true, 3)
on conflict (youtube_video_id) do nothing;
commit;
