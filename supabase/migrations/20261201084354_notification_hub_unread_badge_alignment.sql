-- Keep the notification badge consistent with rows visible in the personal inbox.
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
        and not (
          inbox.source_table = 'notifications'
          and exists (
            select 1
            from public.notification_dismissals as dismissal
            where dismissal.user_id = (select auth.uid())
              and dismissal.source_table = 'notifications'
              and dismissal.source_id = inbox.source_id
          )
        )
    )
    +
    (
      select count(*)
      from public.notifications as notification
      where notification.is_read is false
        and (
          notification.user_id = (select auth.uid())
          or notification.recipient_id = (select auth.uid())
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
