-- Advance event statuses without waiting for an organizer click:
--   PUBLISHED -> HAPPENING at start_at
--   HAPPENING -> COMPLETED once the check-in grace window closes
--     (end_at + 30 minutes), so the last 30 minutes stay scannable.
-- Apply on staging via Supabase dashboard/CLI; agents do not execute this file.

create extension if not exists pg_cron;

create or replace function public.advance_event_statuses()
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  update public.events
  set status = 'HAPPENING'
  where status = 'PUBLISHED'
    and start_at <= now();

  update public.events
  set status = 'COMPLETED'
  where status = 'HAPPENING'
    and now() > end_at + interval '30 minutes';
end;
$$;

revoke all on function public.advance_event_statuses() from public, anon, authenticated;
grant execute on function public.advance_event_statuses() to service_role;

select cron.unschedule(jobid)
from cron.job
where jobname = 'advance-event-statuses';

select cron.schedule(
  'advance-event-statuses',
  '* * * * *',
  $$select public.advance_event_statuses();$$
);
