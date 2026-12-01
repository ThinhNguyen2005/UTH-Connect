-- Track read state for campus-wide notices per authenticated recipient.
create table if not exists public.notification_read_states (
  user_id uuid not null references public.profiles(id) on delete cascade,
  notification_id uuid not null references public.notifications(id) on delete cascade,
  read_at timestamptz not null default now(),
  primary key (user_id, notification_id)
);

alter table public.notification_read_states enable row level security;
revoke all on public.notification_read_states from public, anon;
grant select, insert on public.notification_read_states to authenticated;

create policy notification_read_states_select_own on public.notification_read_states
  for select to authenticated
  using ((select auth.uid()) = user_id);

create policy notification_read_states_insert_own on public.notification_read_states
  for insert to authenticated
  with check (
    (select auth.uid()) = user_id
    and exists (
      select 1
      from public.notifications as notification
      where notification.id = notification_id
        and notification.user_id is null
        and notification.recipient_id is null
    )
  );

create or replace function public.mark_campus_notifications_read(p_notification_ids uuid[])
returns void
language sql
security invoker
set search_path = ''
as $$
  insert into public.notification_read_states (user_id, notification_id)
  select (select auth.uid()), notification.id
  from public.notifications as notification
  where (p_notification_ids is null or notification.id = any(p_notification_ids))
    and notification.user_id is null
    and notification.recipient_id is null
    and (select auth.uid()) is not null
  on conflict (user_id, notification_id) do nothing;
$$;

revoke all on function public.mark_campus_notifications_read(uuid[]) from public, anon;
grant execute on function public.mark_campus_notifications_read(uuid[]) to authenticated;

-- Keep badge semantics identical to the inbox for personal and campus-wide notices.
create or replace function public.count_unread_user_notifications()
returns bigint
language sql
stable
security invoker
set search_path = ''
as $$
  select
    (
      select count(*)
      from public.notification_inbox as inbox
      where inbox.recipient_id = (select auth.uid())
        and inbox.read_at is null
        and not exists (
          select 1
          from public.notification_dismissals as dismissal
          where dismissal.user_id = (select auth.uid())
            and dismissal.source_table = 'notification_inbox'
            and dismissal.source_id = inbox.id
        )
        and not exists (
          select 1
          from public.notification_dismissals as dismissal
          where inbox.source_table = 'notifications'
            and dismissal.user_id = (select auth.uid())
            and dismissal.source_table = 'notifications'
            and dismissal.source_id = inbox.source_id
        )
        and not exists (
          select 1
          from public.notifications as source
          where inbox.source_table = 'notifications'
            and source.id = inbox.source_id
            and (
              (
                (source.user_id = (select auth.uid()) or source.recipient_id = (select auth.uid()))
                and source.is_read is true
              )
              or exists (
                select 1
                from public.notification_read_states as read_state
                where read_state.user_id = (select auth.uid())
                  and read_state.notification_id = source.id
              )
            )
        )
    )
    +
    (
      select count(*)
      from public.notifications as notification
      where (
          (
            (notification.user_id = (select auth.uid()) or notification.recipient_id = (select auth.uid()))
            and notification.is_read is false
          )
          or (
            notification.user_id is null
            and notification.recipient_id is null
            and not exists (
              select 1
              from public.notification_read_states as read_state
              where read_state.user_id = (select auth.uid())
                and read_state.notification_id = notification.id
            )
          )
        )
        and not exists (
          select 1
          from public.notification_dismissals as dismissal
          where dismissal.user_id = (select auth.uid())
            and dismissal.source_table = 'notifications'
            and dismissal.source_id = notification.id
        )
        and not exists (
          select 1
          from public.notification_inbox as inbox
          where inbox.recipient_id = (select auth.uid())
            and inbox.source_table = 'notifications'
            and inbox.source_id = notification.id
        )
    );
$$;

revoke all on function public.count_unread_user_notifications() from public, anon;
grant execute on function public.count_unread_user_notifications() to authenticated;
