-- Allow each student to dismiss rows from a shared feed without deleting the source.
begin;
create table if not exists public.notification_dismissals (
  user_id uuid not null references public.profiles(id) on delete cascade,
  source_table text not null check (source_table in ('notifications', 'notification_inbox')),
  source_id uuid not null,
  dismissed_at timestamptz not null default now(),
  primary key (user_id, source_table, source_id)
);

alter table public.notification_dismissals enable row level security;
revoke all on public.notification_dismissals from anon;
grant select, insert, update, delete on public.notification_dismissals to authenticated;

drop policy if exists notification_dismissals_select_own on public.notification_dismissals;
create policy notification_dismissals_select_own on public.notification_dismissals
  for select to authenticated using (user_id = (select auth.uid()));

drop policy if exists notification_dismissals_insert_own on public.notification_dismissals;
create policy notification_dismissals_insert_own on public.notification_dismissals
  for insert to authenticated with check (user_id = (select auth.uid()));

drop policy if exists notification_dismissals_update_own on public.notification_dismissals;
create policy notification_dismissals_update_own on public.notification_dismissals
  for update to authenticated using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

drop policy if exists notification_dismissals_delete_own on public.notification_dismissals;
create policy notification_dismissals_delete_own on public.notification_dismissals
  for delete to authenticated using (user_id = (select auth.uid()));

commit;
