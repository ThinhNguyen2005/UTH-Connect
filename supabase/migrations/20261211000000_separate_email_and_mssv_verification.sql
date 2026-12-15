-- Migration: 20261211000000_separate_email_and_mssv_verification.sql
-- Separates .edu.vn email verification from MSSV (student_id) verification.
-- Confirming a .edu.vn email proves mailbox ownership only; without an official
-- university roster to cross-check against, submitted MSSVs stay PENDING admin review.

-- 1. Remove trigger/function that auto-verified student_id on email confirmation
drop trigger if exists on_auth_user_email_confirmed on auth.users;
drop function if exists public.handle_auth_user_email_confirmed();

-- 2. Enforce uniqueness only on verified profiles and PENDING requests (allow re-submitting rejected/mistyped MSSVs)
alter table public.profiles drop constraint if exists profiles_student_id_key;
create unique index if not exists idx_student_verif_pending_student_id_unique
  on public.student_verification_requests (upper(btrim(student_id)))
  where status = 'PENDING';

-- 3. Keep profiles.student_id_verified = false at signup and enqueue PENDING request when MSSV is provided
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_role public.user_role := 'student';
  v_raw_sid text := nullif(btrim(coalesce(
    new.raw_user_meta_data->>'student_id',
    new.raw_user_meta_data->>'studentId',
    ''
  )), '');
  v_student_id text := null;
  v_req_id uuid := null;
begin
  if v_raw_sid ~ '^[0-9]{8,12}$'
     and not exists (
       select 1
       from public.profiles p
       where p.id <> new.id
         and p.student_id_verified = true
         and p.student_id is not null
         and upper(btrim(p.student_id)) = upper(v_raw_sid)
     )
     and not exists (
       select 1
       from public.student_verification_requests r
       where r.user_id <> new.id
         and r.status = 'PENDING'
         and upper(btrim(r.student_id)) = upper(v_raw_sid)
     ) then
    v_student_id := v_raw_sid;
  end if;

  insert into public.profiles(
    id, email, display_name, avatar_url, role,
    student_id, student_id_verified, faculty, major, class_name, phone_number
  )
  values (
    new.id,
    coalesce(new.email, ''),
    coalesce(
      new.raw_user_meta_data->>'displayName',
      new.raw_user_meta_data->>'full_name',
      new.raw_user_meta_data->>'display_name',
      split_part(coalesce(new.email, ''), '@', 1)
    ),
    coalesce(new.raw_user_meta_data->>'avatarUrl', new.raw_user_meta_data->>'avatar_url'),
    v_role,
    v_student_id,
    false,
    new.raw_user_meta_data->>'faculty',
    new.raw_user_meta_data->>'major',
    coalesce(new.raw_user_meta_data->>'class_name', new.raw_user_meta_data->>'className'),
    coalesce(new.raw_user_meta_data->>'phone_number', new.raw_user_meta_data->>'phoneNumber')
  )
  on conflict (id) do update set
    email = excluded.email,
    display_name = coalesce(nullif(excluded.display_name, ''), public.profiles.display_name),
    avatar_url = coalesce(excluded.avatar_url, public.profiles.avatar_url),
    student_id = coalesce(public.profiles.student_id, excluded.student_id),
    student_id_verified = public.profiles.student_id_verified,
    faculty = coalesce(excluded.faculty, public.profiles.faculty),
    major = coalesce(excluded.major, public.profiles.major),
    class_name = coalesce(excluded.class_name, public.profiles.class_name),
    phone_number = coalesce(excluded.phone_number, public.profiles.phone_number);

  insert into public.user_roles(user_id, role)
  values (new.id, v_role)
  on conflict (user_id, role) do nothing;

  if v_student_id is not null then
    insert into public.student_verification_requests(user_id, student_id, status)
    values (new.id, v_student_id, 'PENDING')
    on conflict do nothing
    returning id into v_req_id;

    if v_req_id is null and not exists (
      select 1
      from public.student_verification_requests r
      where r.user_id = new.id
        and r.status = 'PENDING'
        and upper(btrim(r.student_id)) = upper(v_student_id)
    ) then
      update public.profiles
      set student_id = null
      where id = new.id
        and not student_id_verified;
    end if;
  end if;

  return new;
end;
$$;

revoke all on function public.handle_new_user() from public, anon, authenticated;

-- 4. Submit student_id as PENDING admin approval instead of self-approving
create or replace function public.submit_student_verification_request(p_student_id text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := (select auth.uid());
  v_student_id text := btrim(p_student_id);
  v_email text;
  v_confirmed_at timestamptz;
  v_is_verified boolean;
  v_req_id uuid;
  v_constraint text;
begin
  if v_uid is null then
    raise exception 'AUTH_REQUIRED' using errcode = '42501';
  end if;

  if v_student_id is null or v_student_id !~ '^[0-9]{8,12}$' then
    raise exception 'INVALID_STUDENT_ID' using errcode = '22023';
  end if;

  select u.email, u.email_confirmed_at
  into v_email, v_confirmed_at
  from auth.users u
  where u.id = v_uid;

  if v_confirmed_at is null then
    raise exception 'EMAIL_NOT_CONFIRMED' using errcode = '42501';
  end if;

  if not public.is_edu_vn_email(v_email) then
    raise exception 'DOMAIN_RESTRICTION' using errcode = '42501';
  end if;

  select p.student_id_verified
  into v_is_verified
  from public.profiles p
  where p.id = v_uid;

  if coalesce(v_is_verified, false) then
    raise exception 'STUDENT_ALREADY_VERIFIED' using errcode = '42501';
  end if;

  if exists (
    select 1
    from public.profiles p
    where p.id <> v_uid
      and p.student_id_verified = true
      and p.student_id is not null
      and upper(btrim(p.student_id)) = upper(v_student_id)
  ) or exists (
    select 1
    from public.student_verification_requests r
    where r.user_id <> v_uid
      and r.status = 'PENDING'
      and upper(btrim(r.student_id)) = upper(v_student_id)
  ) then
    raise exception 'STUDENT_ID_ALREADY_TAKEN' using errcode = '23505';
  end if;

  update public.profiles
  set student_id = v_student_id,
      student_id_verified = false,
      updated_at = now()
  where id = v_uid;

  begin
    update public.student_verification_requests
    set student_id = v_student_id,
        created_at = now(),
        rejection_reason = null
    where user_id = v_uid
      and status = 'PENDING'
    returning id into v_req_id;

    if v_req_id is null then
      insert into public.student_verification_requests(user_id, student_id, status)
      values (v_uid, v_student_id, 'PENDING')
      returning id into v_req_id;
    end if;
  exception
    when unique_violation then
      get stacked diagnostics v_constraint = constraint_name;
      if v_constraint = 'idx_student_verif_pending_student_id_unique' then
        raise exception 'STUDENT_ID_ALREADY_TAKEN' using errcode = '23505';
      end if;
      raise;
  end;

  return jsonb_build_object('request_id', v_req_id, 'status', 'PENDING');
end;
$$;

revoke all on function public.submit_student_verification_request(text) from public, anon;
grant execute on function public.submit_student_verification_request(text) to authenticated;

-- 5. Keep direct admin_verify_student approvals synchronized and reject competing PENDING requests
create or replace function public.admin_verify_student(p_user_id uuid, p_student_id text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_student_id text := btrim(p_student_id);
  v_admin_uid uuid := (select auth.uid());
begin
  if v_admin_uid is null or not public.is_admin() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  if v_student_id is null or length(v_student_id) not between 5 and 32 then
    raise exception 'INVALID_STUDENT_ID' using errcode = '22023';
  end if;

  if exists (
    select 1
    from public.profiles
    where id = p_user_id
      and student_id_verified
      and student_id is distinct from v_student_id
  ) then
    raise exception 'STUDENT_ID_ALREADY_VERIFIED' using errcode = '42501';
  end if;

  update public.student_verification_requests
  set status = 'REJECTED',
      rejection_reason = 'MSSV đã được xác minh cho tài khoản khác',
      reviewed_at = now(),
      reviewed_by = v_admin_uid
  where user_id <> p_user_id
    and status = 'PENDING'
    and upper(btrim(student_id)) = upper(v_student_id);

  update public.profiles
  set student_id = null,
      updated_at = now()
  where id <> p_user_id
    and not student_id_verified
    and student_id is not null
    and upper(btrim(student_id)) = upper(v_student_id);

  update public.profiles
  set student_id = v_student_id,
      student_id_verified = true,
      updated_at = now()
  where id = p_user_id;

  if not found then
    raise exception 'USER_NOT_FOUND';
  end if;

  update public.student_verification_requests
  set student_id = v_student_id,
      status = 'APPROVED',
      reviewed_at = now(),
      reviewed_by = v_admin_uid,
      rejection_reason = null
  where user_id = p_user_id
    and status = 'PENDING';
end;
$$;

revoke all on function public.admin_verify_student(uuid, text) from public, anon;
grant execute on function public.admin_verify_student(uuid, text) to authenticated;

-- 6. Clear unverified profiles.student_id when an admin rejects a verification request
create or replace function public.admin_review_student_verification(
  p_request_id uuid,
  p_decision text,
  p_reason text default null
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_req record;
  v_admin_uid uuid := (select auth.uid());
begin
  if v_admin_uid is null or not public.is_admin() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  select * into v_req from public.student_verification_requests where id = p_request_id for update;
  if not found then
    raise exception 'REQUEST_NOT_FOUND' using errcode = 'P0002';
  end if;

  if v_req.status is distinct from 'PENDING' then
    raise exception 'REQUEST_ALREADY_RESOLVED' using errcode = '42501';
  end if;

  if p_decision = 'APPROVED' then
    perform public.admin_verify_student(v_req.user_id, v_req.student_id);
    update public.student_verification_requests
    set status = 'APPROVED',
        reviewed_at = now(),
        reviewed_by = v_admin_uid,
        rejection_reason = null
    where id = p_request_id;
  elsif p_decision = 'REJECTED' then
    update public.student_verification_requests
    set status = 'REJECTED',
        rejection_reason = p_reason,
        reviewed_at = now(),
        reviewed_by = v_admin_uid
    where id = p_request_id;

    update public.profiles
    set student_id = null,
        updated_at = now()
    where id = v_req.user_id
      and not student_id_verified
      and student_id is not null
      and upper(btrim(student_id)) = upper(btrim(v_req.student_id));
  else
    raise exception 'INVALID_DECISION' using errcode = '22023';
  end if;
end;
$$;

revoke all on function public.admin_review_student_verification(uuid, text, text) from public, anon;
grant execute on function public.admin_review_student_verification(uuid, text, text) to authenticated;
