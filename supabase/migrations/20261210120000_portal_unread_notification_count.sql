-- Count the same published source notices and deliveries shown in the Web portal.
create or replace function public.count_unread_portal_notifications()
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
        and (
          inbox.source_table <> 'notifications'
          or exists (
            select 1
            from public.notifications as source
            where source.id = inbox.source_id
              and source.published_at <= now()
          )
        )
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
      where notification.published_at <= now()
        and (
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

revoke all on function public.count_unread_portal_notifications() from public, anon;
grant execute on function public.count_unread_portal_notifications() to authenticated;
