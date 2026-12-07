-- Bring the existing notification table in line with the Android personal hub.
alter table public.notifications
  add column if not exists user_id uuid references public.profiles(id) on delete cascade,
  add column if not exists type text not null default 'SYSTEM',
  add column if not exists is_read boolean not null default false;

update public.notifications
set user_id = recipient_id
where user_id is null and recipient_id is not null;

create index if not exists notifications_user_id_unread_idx
  on public.notifications (user_id, is_read, created_at desc);

drop policy if exists notifications_select on public.notifications;
create policy notifications_select on public.notifications
  for select to authenticated
  using (
    (select public.is_admin())
    or (
      published_at <= statement_timestamp()
      and (
        user_id = (select auth.uid())
        or recipient_id = (select auth.uid())
        or (user_id is null and recipient_id is null)
      )
    )
  );

drop policy if exists notifications_update on public.notifications;
drop policy if exists notifications_update_own_read on public.notifications;
create policy notifications_update_own_read on public.notifications
  for update to authenticated
  using (
    user_id = (select auth.uid())
    or recipient_id = (select auth.uid())
  )
  with check (
    (user_id = (select auth.uid()) or recipient_id = (select auth.uid()))
    and is_read is true
  );

drop policy if exists notifications_update_staff on public.notifications;
create policy notifications_update_staff on public.notifications
  for update to authenticated
  using ((select public.is_admin()) or (select public.is_organizer()))
  with check ((select public.is_admin()) or (select public.is_organizer()));

create or replace function public.protect_notification_fields()
returns trigger
language plpgsql
as $$
begin
  if not (select public.is_admin() or public.is_organizer()) then
    if (to_jsonb(new) - 'is_read') is distinct from (to_jsonb(old) - 'is_read') then
      raise exception 'Students may only update notification read state'
        using errcode = '42501';
    end if;
    if new.is_read is not true then
      raise exception 'Students may only mark notifications as read'
        using errcode = '42501';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists tr_protect_notification_fields on public.notifications;
create trigger tr_protect_notification_fields
  before update on public.notifications
  for each row execute function public.protect_notification_fields();

create or replace function public.count_unread_user_notifications()
returns bigint
language sql
stable
security invoker
set search_path = ''
as $$
  select count(*)
  from public.notifications
  where is_read is false
    and (
      user_id = (select auth.uid())
      or recipient_id = (select auth.uid())
    );
$$;

revoke all on function public.count_unread_user_notifications() from public, anon;
grant execute on function public.count_unread_user_notifications() to authenticated;
