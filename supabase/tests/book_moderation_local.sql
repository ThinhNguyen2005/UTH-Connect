-- Run only in a disposable local PostgreSQL database, not against a Supabase project.
\set ON_ERROR_STOP on
create role anon;
create role authenticated;
create schema auth;
create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('test.uid', true), '')::uuid $$;
grant usage on schema auth to authenticated;
grant execute on function auth.uid() to authenticated;
create function public.is_admin() returns boolean language sql stable as $$ select coalesce(current_setting('test.admin', true), '') = 'true' $$;
create table public.book_listings (id uuid primary key, owner_user_id uuid not null, status text not null, updated_at timestamptz default now());
alter table public.book_listings enable row level security;
grant select on public.book_listings to authenticated;
insert into public.book_listings (id, owner_user_id, status) values ('11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222222', 'AVAILABLE');
\ir ../migrations/20261212120000_book_moderation.sql
set role authenticated;
set test.uid = '22222222-2222-2222-2222-222222222222';
set test.admin = 'false';
do $$ begin
  if (select count(*) from public.book_listings) <> 1 then raise exception 'visible listing missing'; end if;
  begin
    perform public.admin_moderate_book('11111111-1111-1111-1111-111111111111', 'HIDE');
    raise exception 'non-admin unexpectedly allowed';
  exception when insufficient_privilege then null; end;
end $$;
set test.admin = 'true';
select public.admin_moderate_book('11111111-1111-1111-1111-111111111111', 'HIDE');
do $$ begin
  if (select count(*) from public.book_moderation_log where action = 'HIDE') <> 1 then raise exception 'audit missing'; end if;
  begin
    perform public.admin_moderate_book('11111111-1111-1111-1111-111111111111', 'HIDE');
    raise exception 'stale operation unexpectedly allowed';
  exception when serialization_failure then null; end;
end $$;
set test.admin = 'false';
do $$ begin
  if (select count(*) from public.book_listings) <> 0 then raise exception 'hidden listing visible to student'; end if;
  if (select count(*) from public.book_moderation_log) <> 0 then raise exception 'audit visible to student'; end if;
end $$;
set test.admin = 'true';
select public.admin_moderate_book('11111111-1111-1111-1111-111111111111', 'RESTORE');
select public.admin_moderate_book('11111111-1111-1111-1111-111111111111', 'MARK_SOLD');
do $$ begin
  if (select status from public.book_listings) <> 'SOLD' then raise exception 'status unchanged'; end if;
  if (select count(*) from public.book_moderation_log) <> 3 then raise exception 'audit count incorrect'; end if;
end $$;
