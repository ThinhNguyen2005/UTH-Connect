-- Check-in closes 30 minutes after the event starts instead of 30 minutes
-- after it ends: many events never record a reliable end time, so the window
-- must not depend on end_at. Opening stays 30 minutes before start.
-- Affected functions: organizer QR issue, organizer ticket scan, student
-- self check-in. Legacy public.check_in/issue_checkin_token are unused by
-- current clients and keep their old window.

create or replace function public.issue_event_checkin_qr(p_event_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := (select auth.uid());
  v_event public.events%rowtype;
  v_secret bytea;
  v_expires_at timestamptz;
  v_exp bigint;
  v_nonce text;
  v_payload text;
  v_token text;
begin
  if v_actor is null then
    raise exception 'AUTH_REQUIRED' using errcode = '42501';
  end if;

  select * into v_event from public.events where id = p_event_id;
  if not found then
    raise exception 'EVENT_NOT_FOUND';
  end if;

  if not (public.is_admin() or (public.is_organizer() and v_event.organizer_id = v_actor)) then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  if v_event.status = 'DRAFT' then
    raise exception 'EVENT_NOT_PUBLISHED';
  elsif v_event.status = 'CANCELLED' then
    raise exception 'EVENT_CANCELLED';
  elsif v_event.status = 'COMPLETED' then
    raise exception 'EVENT_COMPLETED';
  elsif v_event.status not in ('PUBLISHED', 'HAPPENING') then
    raise exception 'CHECKIN_NOT_OPEN';
  end if;

  if now() < v_event.start_at - interval '30 minutes' then
    raise exception 'CHECKIN_NOT_STARTED';
  end if;
  if now() > v_event.start_at + interval '30 minutes' then
    raise exception 'CHECKIN_CLOSED';
  end if;

  select secret into strict v_secret from app.qr_signing_keys where singleton;
  v_expires_at := clock_timestamp() + interval '120 seconds';
  v_exp := extract(epoch from v_expires_at)::bigint;
  v_nonce := encode(extensions.gen_random_bytes(16), 'hex');
  v_payload := 'EVQR.' || p_event_id::text || '.' || v_exp::text || '.' || v_nonce;
  v_token := v_payload || '.' || encode(
    extensions.hmac(convert_to(v_payload, 'UTF8'), v_secret, 'sha256'),
    'hex'
  );

  return jsonb_build_object(
    'token', v_token,
    'event_id', v_event.id,
    'event_title', v_event.title,
    'expires_at', v_expires_at,
    'ttl_seconds', 120
  );
end;
$$;

create or replace function public.self_check_in_event_qr(p_token text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := (select auth.uid());
  v_clean text;
  v_parts text[];
  v_event_id uuid;
  v_exp bigint;
  v_secret bytea;
  v_expected text;
  v_event public.events%rowtype;
  v_reg_status public.registration_status;
  v_checked_in_at timestamptz;
begin
  if v_actor is null then
    raise exception 'AUTH_REQUIRED' using errcode = '42501';
  end if;

  v_clean := btrim(coalesce(p_token, ''));
  if length(v_clean) = 0 or length(v_clean) > 350 then
    raise exception 'INVALID_QR';
  end if;

  v_parts := string_to_array(v_clean, '.');
  if coalesce(array_length(v_parts, 1), 0) <> 5
    or v_parts[1] <> 'EVQR'
    or v_parts[2] !~ '^[0-9a-f-]{36}$'
    or v_parts[3] !~ '^[0-9]{10,11}$'
    or v_parts[4] !~ '^[0-9a-f]{32}$'
    or v_parts[5] !~ '^[0-9a-f]{64}$' then
    raise exception 'INVALID_QR';
  end if;

  v_event_id := v_parts[2]::uuid;
  v_exp := v_parts[3]::bigint;

  select secret into strict v_secret from app.qr_signing_keys where singleton;
  v_expected := encode(
    extensions.hmac(convert_to(array_to_string(v_parts[1:4], '.'), 'UTF8'), v_secret, 'sha256'),
    'hex'
  );
  if v_expected <> v_parts[5] then
    raise exception 'INVALID_QR';
  end if;

  if clock_timestamp() > to_timestamp(v_exp)
    or clock_timestamp() < to_timestamp(v_exp) - interval '130 seconds' then
    raise exception 'EVENT_QR_EXPIRED';
  end if;

  if not exists (
    select 1 from public.profiles p
    where p.id = v_actor
      and p.student_id_verified
      and p.student_id is not null
      and length(btrim(p.student_id)) between 5 and 32
  ) then
    raise exception 'STUDENT_NOT_VERIFIED' using errcode = '42501';
  end if;

  select * into v_event from public.events where id = v_event_id for update;
  if not found then
    raise exception 'EVENT_NOT_FOUND';
  end if;

  if v_event.status = 'DRAFT' then
    raise exception 'EVENT_NOT_PUBLISHED';
  elsif v_event.status = 'CANCELLED' then
    raise exception 'EVENT_CANCELLED';
  elsif v_event.status = 'COMPLETED' then
    raise exception 'EVENT_COMPLETED';
  elsif v_event.status not in ('PUBLISHED', 'HAPPENING') then
    raise exception 'CHECKIN_NOT_OPEN';
  end if;

  if now() < v_event.start_at - interval '30 minutes' then
    raise exception 'CHECKIN_NOT_STARTED';
  end if;
  if now() > v_event.start_at + interval '30 minutes' then
    raise exception 'CHECKIN_CLOSED';
  end if;

  select r.status into v_reg_status
  from public.registrations r
  where r.event_id = v_event_id and r.user_id = v_actor;

  if not found then
    raise exception 'NOT_REGISTERED';
  elsif v_reg_status = 'CANCELLED' then
    raise exception 'REGISTRATION_CANCELLED';
  elsif v_reg_status <> 'REGISTERED' then
    raise exception 'NOT_REGISTERED';
  end if;

  select a.checked_in_at into v_checked_in_at
  from public.attendance a
  where a.event_id = v_event_id and a.user_id = v_actor;

  if found then
    return jsonb_build_object(
      'status', 'ALREADY_CHECKED_IN',
      'checked_in_at', v_checked_in_at,
      'event_id', v_event.id,
      'event_title', v_event.title
    );
  end if;

  insert into public.attendance(event_id, user_id, checked_in_by, status)
  values (v_event_id, v_actor, v_actor, 'PRESENT')
  returning checked_in_at into v_checked_in_at;

  return jsonb_build_object(
    'status', 'CHECKED_IN',
    'checked_in_at', v_checked_in_at,
    'event_id', v_event.id,
    'event_title', v_event.title
  );
end;
$$;

create or replace function public.check_in_ticket_qr_with_result(p_token text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := (select auth.uid());
  v_parts text[];
  v_event_id uuid;
  v_student uuid;
  v_secret bytea;
  v_expected text;
  v_event public.events%rowtype;
  v_checked_in_at timestamptz;
begin
  if v_actor is null then raise exception 'AUTH_REQUIRED' using errcode = '42501'; end if;
  if p_token is null or length(p_token) > 220 then raise exception 'INVALID_QR'; end if;
  v_parts := string_to_array(p_token, '.');
  if coalesce(array_length(v_parts, 1), 0) <> 3
    or v_parts[1] !~ '^[0-9a-f-]{36}$'
    or v_parts[2] !~ '^[0-9a-f-]{36}$'
    or v_parts[3] !~ '^[0-9a-f]{64}$' then
    raise exception 'INVALID_QR';
  end if;

  v_event_id := v_parts[1]::uuid;
  v_student := v_parts[2]::uuid;
  select secret into strict v_secret from app.qr_signing_keys where singleton;
  v_expected := encode(
    extensions.hmac(convert_to(v_parts[1] || '.' || v_parts[2], 'UTF8'), v_secret, 'sha256'),
    'hex'
  );
  if v_expected <> v_parts[3] then raise exception 'INVALID_QR'; end if;
  if not exists (
    select 1 from public.profiles p
    where p.id = v_student and p.student_id_verified and p.student_id is not null
      and length(btrim(p.student_id)) between 5 and 32
  ) then
    raise exception 'STUDENT_NOT_VERIFIED' using errcode = '42501';
  end if;

  select * into v_event from public.events where id = v_event_id for update;
  if not found then raise exception 'EVENT_NOT_FOUND'; end if;
  if not (public.is_admin() or (public.is_organizer() and v_event.organizer_id = v_actor)) then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;
  if v_event.status not in ('PUBLISHED', 'HAPPENING')
    or now() < v_event.start_at - interval '30 minutes'
    or now() > v_event.start_at + interval '30 minutes' then
    raise exception 'CHECKIN_NOT_OPEN';
  end if;
  if not exists (
    select 1 from public.registrations r
    where r.event_id = v_event_id and r.user_id = v_student and r.status = 'REGISTERED'
  ) then
    raise exception 'NOT_REGISTERED';
  end if;

  select checked_in_at into v_checked_in_at
  from public.attendance
  where event_id = v_event_id and user_id = v_student;
  if found then
    return jsonb_build_object('status', 'ALREADY_CHECKED_IN', 'checked_in_at', v_checked_in_at);
  end if;

  insert into public.attendance(event_id, user_id, checked_in_by, status)
  values (v_event_id, v_student, v_actor, 'PRESENT')
  returning checked_in_at into v_checked_in_at;
  return jsonb_build_object('status', 'CHECKED_IN', 'checked_in_at', v_checked_in_at);
end;
$$;

revoke all on function public.issue_event_checkin_qr(uuid), public.self_check_in_event_qr(text) from public, anon, authenticated;
grant execute on function public.issue_event_checkin_qr(uuid), public.self_check_in_event_qr(text) to authenticated;

revoke all on function public.check_in_ticket_qr_with_result(text) from public, anon, authenticated;
grant execute on function public.check_in_ticket_qr_with_result(text) to authenticated;
