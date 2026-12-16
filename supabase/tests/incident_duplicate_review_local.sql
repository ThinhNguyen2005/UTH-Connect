-- Run only in a fresh, isolated local PostgreSQL database.
\set ON_ERROR_STOP on
create schema auth;
create function auth.uid() returns uuid language sql stable as $$ select 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'::uuid $$;
create function auth.jwt() returns jsonb language sql stable as $$ select '{}'::jsonb $$;
create function public.is_admin() returns boolean language sql stable as $$ select true $$;
create table public.incident_reports (
  id uuid primary key, code text, reporter_id uuid not null, status text not null,
  row_version integer not null default 1, updated_at timestamptz default now(),
  resolved_at timestamptz, closed_at timestamptz, resolution_note text,
  rejection_reason text, duplicate_of_id uuid references public.incident_reports(id)
);
create table public.incident_status_logs (incident_id uuid, from_status text, to_status text, actor_id uuid, note text);
create table public.notifications (recipient_id uuid, title text, content text, type text);
insert into public.incident_reports(id, code, reporter_id, status) values
 ('11111111-1111-1111-1111-111111111111', 'A', auth.uid(), 'SUBMITTED'),
 ('22222222-2222-2222-2222-222222222222', 'B', auth.uid(), 'SUBMITTED'),
 ('33333333-3333-3333-3333-333333333333', 'C', auth.uid(), 'SUBMITTED'),
 ('44444444-4444-4444-4444-444444444444', 'D', auth.uid(), 'SUBMITTED');
\ir ../migrations/20261212130000_incident_duplicate_original.sql
select public.transition_incident_report('22222222-2222-2222-2222-222222222222', 1, 'DUPLICATE', 'duplicate B', '11111111-1111-1111-1111-111111111111');
do $$ begin
  begin
    perform public.transition_incident_report('33333333-3333-3333-3333-333333333333', 1, 'DUPLICATE', 'duplicate C', '22222222-2222-2222-2222-222222222222');
    raise exception 'duplicate target accepted';
  exception when invalid_parameter_value then null; end;
  begin
    perform public.transition_incident_report('11111111-1111-1111-1111-111111111111', 1, 'DUPLICATE', 'duplicate A', '44444444-4444-4444-4444-444444444444');
    raise exception 'referenced original accepted as duplicate';
  exception when invalid_parameter_value then null; end;
  if (select status from public.incident_reports where code = 'C') <> 'SUBMITTED' then raise exception 'rejected source changed'; end if;
  if (select count(*) from public.incident_status_logs) <> 1 then raise exception 'rejected action logged'; end if;
end $$;
select public.transition_incident_report('33333333-3333-3333-3333-333333333333', 1, 'DUPLICATE', 'duplicate C', '11111111-1111-1111-1111-111111111111');
