begin;

create table public.student_assistant_request_windows (
  actor_hash bytea primary key,
  window_started_at timestamptz not null,
  request_count integer not null check (request_count between 1 and 10)
);

create table public.student_assistant_ai_daily_usage (
  actor_hash bytea not null,
  quota_day date not null,
  reserved_count integer not null default 0 check (reserved_count between 0 and 30),
  active_reservation_id uuid,
  primary key (actor_hash, quota_day)
);

create table public.student_assistant_ai_global_daily_usage (
  quota_day date primary key,
  reserved_count integer not null default 0 check (reserved_count >= 0)
);

create table public.student_assistant_ai_circuit (
  singleton boolean primary key default true check (singleton),
  breaker_state text not null default 'closed' check (breaker_state in ('closed', 'open', 'half_open', 'locked')),
  failure_timestamps timestamptz[] not null default array[]::timestamptz[]
    check (pg_catalog.cardinality(failure_timestamps) between 0 and 4),
  breaker_open_until timestamptz,
  half_open_reservation_id uuid
);

create table public.student_assistant_ai_reservations (
  reservation_id uuid primary key default pg_catalog.gen_random_uuid(),
  actor_hash bytea not null,
  quota_day date not null,
  request_id uuid not null,
  used_after_reserve integer not null check (used_after_reserve >= 1),
  outcome text not null default 'pending' check (outcome in ('pending', 'success', 'failure', 'locked', 'exhausted')),
  created_at timestamptz not null default pg_catalog.clock_timestamp(),
  finished_at timestamptz,
  unique (actor_hash, request_id)
);

create index student_assistant_ai_reservations_created_at_idx
  on public.student_assistant_ai_reservations (created_at);

alter table public.student_assistant_request_windows enable row level security;
alter table public.student_assistant_ai_daily_usage enable row level security;
alter table public.student_assistant_ai_global_daily_usage enable row level security;
alter table public.student_assistant_ai_circuit enable row level security;
alter table public.student_assistant_ai_reservations enable row level security;
revoke all on public.student_assistant_request_windows,
  public.student_assistant_ai_daily_usage,
  public.student_assistant_ai_global_daily_usage,
  public.student_assistant_ai_circuit,
  public.student_assistant_ai_reservations from public, anon, authenticated, service_role;

create or replace function public.consume_student_assistant_request(p_actor uuid)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_now timestamptz := pg_catalog.clock_timestamp();
  v_actor_hash bytea;
  v_allowed boolean := false;
begin
  if p_actor is null then return false; end if;
  v_actor_hash := pg_catalog.sha256(pg_catalog.convert_to(p_actor::text, 'UTF8'));
  delete from public.student_assistant_request_windows where window_started_at < v_now - interval '2 minutes';
  insert into public.student_assistant_request_windows (actor_hash, window_started_at, request_count)
  values (v_actor_hash, v_now, 1)
  on conflict (actor_hash) do update set
    window_started_at = case when public.student_assistant_request_windows.window_started_at <= v_now - interval '1 minute' then v_now else public.student_assistant_request_windows.window_started_at end,
    request_count = case when public.student_assistant_request_windows.window_started_at <= v_now - interval '1 minute' then 1 else public.student_assistant_request_windows.request_count + 1 end
  where public.student_assistant_request_windows.window_started_at <= v_now - interval '1 minute'
     or public.student_assistant_request_windows.request_count < 10
  returning true into v_allowed;
  return coalesce(v_allowed, false);
end;
$$;

create or replace function public.reserve_student_assistant_ai_quota(
  p_actor uuid,
  p_request_id uuid,
  p_cap integer
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_now timestamptz := pg_catalog.clock_timestamp();
  v_day date := (v_now at time zone 'UTC')::date;
  v_actor_hash bytea;
  v_actor_count integer;
  v_global_count integer;
  v_active uuid;
  v_probe uuid;
  v_state text;
  v_reservation uuid;
begin
  if p_actor is null or p_request_id is null or p_cap is null or p_cap < 1 then return null; end if;
  perform pg_catalog.pg_advisory_xact_lock(1936028787);
  v_actor_hash := pg_catalog.sha256(pg_catalog.convert_to(p_actor::text, 'UTF8'));

  delete from public.student_assistant_ai_reservations where created_at < v_now - interval '7 days';
  delete from public.student_assistant_ai_daily_usage where quota_day < v_day - 7;
  delete from public.student_assistant_ai_global_daily_usage where quota_day < v_day - 7;

  if exists (select 1 from public.student_assistant_ai_reservations where actor_hash = v_actor_hash and request_id = p_request_id) then
    return null;
  end if;

  insert into public.student_assistant_ai_circuit (singleton) values (true) on conflict (singleton) do nothing;
  select breaker_state, half_open_reservation_id into v_state, v_probe
    from public.student_assistant_ai_circuit where singleton for update;
  if v_state = 'locked' then return null; end if;
  if v_state = 'open' then
    if (select breaker_open_until from public.student_assistant_ai_circuit where singleton) > v_now then return null; end if;
    update public.student_assistant_ai_circuit set breaker_state = 'half_open', half_open_reservation_id = null where singleton;
    v_state := 'half_open';
    v_probe := null;
  end if;
  if v_state = 'half_open' and v_probe is not null and exists (
    select 1 from public.student_assistant_ai_reservations
    where reservation_id = v_probe and outcome = 'pending' and created_at >= v_now - interval '8 seconds'
  ) then return null; end if;

  insert into public.student_assistant_ai_global_daily_usage (quota_day, reserved_count)
    values (v_day, 0) on conflict (quota_day) do nothing;
  select reserved_count into v_global_count from public.student_assistant_ai_global_daily_usage where quota_day = v_day for update;
  if v_global_count >= pg_catalog.floor(p_cap * 0.8)::integer then return null; end if;

  insert into public.student_assistant_ai_daily_usage (actor_hash, quota_day)
    values (v_actor_hash, v_day) on conflict (actor_hash, quota_day) do nothing;
  select reserved_count, active_reservation_id into v_actor_count, v_active
    from public.student_assistant_ai_daily_usage where actor_hash = v_actor_hash and quota_day = v_day for update;
  if v_actor_count >= 30 then return null; end if;
  if v_active is not null and exists (
    select 1 from public.student_assistant_ai_reservations
    where reservation_id = v_active and outcome = 'pending' and created_at >= v_now - interval '8 seconds'
  ) then return null; end if;

  v_reservation := pg_catalog.gen_random_uuid();
  v_actor_count := v_actor_count + 1;
  v_global_count := v_global_count + 1;
  insert into public.student_assistant_ai_reservations (reservation_id, actor_hash, quota_day, request_id, used_after_reserve)
    values (v_reservation, v_actor_hash, v_day, p_request_id, v_global_count);
  update public.student_assistant_ai_daily_usage set reserved_count = v_actor_count, active_reservation_id = v_reservation
    where actor_hash = v_actor_hash and quota_day = v_day;
  update public.student_assistant_ai_global_daily_usage set reserved_count = v_global_count where quota_day = v_day;
  if v_state = 'half_open' then
    update public.student_assistant_ai_circuit set half_open_reservation_id = v_reservation where singleton;
  end if;
  return pg_catalog.jsonb_build_object('reservation_id', v_reservation, 'used_after_reserve', v_global_count);
end;
$$;

create or replace function public.finish_student_assistant_ai_quota(p_reservation_id uuid, p_outcome text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_now timestamptz := pg_catalog.clock_timestamp();
  v_reservation public.student_assistant_ai_reservations%rowtype;
  v_state text;
  v_probe uuid;
  v_failures timestamptz[];
begin
  if p_reservation_id is null or p_outcome not in ('success', 'failure', 'locked', 'exhausted') then
    raise exception 'STUDENT_ASSISTANT_INVALID_QUOTA_OUTCOME';
  end if;
  perform pg_catalog.pg_advisory_xact_lock(1936028787);
  select * into v_reservation from public.student_assistant_ai_reservations where reservation_id = p_reservation_id for update;
  if not found or v_reservation.outcome <> 'pending' then return; end if;
  update public.student_assistant_ai_reservations set outcome = p_outcome, finished_at = v_now where reservation_id = p_reservation_id;
  update public.student_assistant_ai_daily_usage set active_reservation_id = null
    where actor_hash = v_reservation.actor_hash and quota_day = v_reservation.quota_day
      and active_reservation_id = p_reservation_id;

  if p_outcome = 'exhausted' then
    update public.student_assistant_ai_circuit set half_open_reservation_id = null
      where singleton and half_open_reservation_id = p_reservation_id;
    return;
  end if;

  select breaker_state, half_open_reservation_id, failure_timestamps into v_state, v_probe, v_failures
    from public.student_assistant_ai_circuit where singleton for update;
  if not found then return; end if;
  if p_outcome = 'locked' then
    update public.student_assistant_ai_circuit set breaker_state = 'locked', breaker_open_until = null,
      half_open_reservation_id = null, failure_timestamps = array[]::timestamptz[] where singleton;
    return;
  end if;
  if v_state = 'locked' or v_state = 'open' then return; end if;
  if v_state = 'half_open' then
    if v_probe <> p_reservation_id then return; end if;
    if p_outcome = 'success' then
      update public.student_assistant_ai_circuit set breaker_state = 'closed', breaker_open_until = null,
        half_open_reservation_id = null, failure_timestamps = array[]::timestamptz[] where singleton;
    else
      update public.student_assistant_ai_circuit set breaker_state = 'open', breaker_open_until = v_now + interval '5 minutes',
        half_open_reservation_id = null, failure_timestamps = array[]::timestamptz[] where singleton;
    end if;
    return;
  end if;
  if p_outcome = 'success' then
    update public.student_assistant_ai_circuit set failure_timestamps = array[]::timestamptz[] where singleton;
    return;
  end if;

  select coalesce(pg_catalog.array_agg(failure_at order by failure_at), array[]::timestamptz[]) into v_failures
    from pg_catalog.unnest(v_failures) as failure_at where failure_at >= v_now - interval '60 seconds';
  v_failures := pg_catalog.array_append(v_failures, v_now);
  if pg_catalog.cardinality(v_failures) >= 5 then
    update public.student_assistant_ai_circuit set breaker_state = 'open', breaker_open_until = v_now + interval '5 minutes',
      half_open_reservation_id = null, failure_timestamps = array[]::timestamptz[] where singleton;
  else
    update public.student_assistant_ai_circuit set failure_timestamps = v_failures where singleton;
  end if;
end;
$$;

create or replace function public.reset_student_assistant_ai_breaker(p_actor uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if p_actor is null then return; end if;
  perform pg_catalog.pg_advisory_xact_lock(1936028787);
  update public.student_assistant_ai_circuit set breaker_state = 'closed', breaker_open_until = null,
    half_open_reservation_id = null, failure_timestamps = array[]::timestamptz[] where singleton;
end;
$$;

revoke all on function public.consume_student_assistant_request(uuid) from public, anon, authenticated;
revoke all on function public.reserve_student_assistant_ai_quota(uuid, uuid, integer) from public, anon, authenticated;
revoke all on function public.finish_student_assistant_ai_quota(uuid, text) from public, anon, authenticated;
revoke all on function public.reset_student_assistant_ai_breaker(uuid) from public, anon, authenticated;
grant execute on function public.consume_student_assistant_request(uuid) to service_role;
grant execute on function public.reserve_student_assistant_ai_quota(uuid, uuid, integer) to service_role;
grant execute on function public.finish_student_assistant_ai_quota(uuid, text) to service_role;
grant execute on function public.reset_student_assistant_ai_breaker(uuid) to service_role;

commit;
