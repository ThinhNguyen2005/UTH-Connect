-- Migration: 20261204220000_edu_vn_auth_and_self_student_id.sql
-- Broadens allowed student email domain to any *.edu.vn address, keeps admin exception,
-- syncs email confirmation with pre-submitted student_id, and turns
-- submit_student_verification_request into instant self-activation once .edu.vn email is verified.

-- 1. Helper to validate .edu.vn email addresses (case-insensitive)
create or replace function public.is_edu_vn_email(p_email text)
returns boolean
language sql
immutable
security invoker
set search_path = ''
as $$
  select coalesce(lower(btrim(p_email)) ~ '^[a-z0-9._%+-]+@([a-z0-9-]+\.)+edu\.vn$', false);
$$;

revoke execute on function public.is_edu_vn_email(text) from public;
grant execute on function public.is_edu_vn_email(text) to authenticated, anon, service_role, supabase_auth_admin;

-- 2. Server-side Domain Enforcement Trigger on auth.users
create or replace function public.check_user_email_domain()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if new.email is null or (
    not public.is_edu_vn_email(new.email)
    and lower(btrim(new.email)) <> 'nguyenthinhk52005@gmail.com'
  ) then
    raise exception 'DOMAIN_RESTRICTION: Only .edu.vn addresses are allowed'
      using errcode = '23514';
  end if;
  return new;
end;
$$;

revoke execute on function public.check_user_email_domain() from public, anon, authenticated;

-- 3. Update handle_new_user() to remove hardcoded admin email escalation and validate optional student_id safely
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
  v_verified boolean := false;
begin
  if v_raw_sid ~ '^[0-9]{8,12}$'
     and not exists (
       select 1
       from public.profiles p
       where p.id <> new.id
         and p.student_id is not null
         and upper(btrim(p.student_id)) = upper(v_raw_sid)
     ) then
    v_student_id := v_raw_sid;
  end if;

  v_verified := (
    new.email_confirmed_at is not null
    and public.is_edu_vn_email(new.email)
    and v_student_id is not null
  );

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
    v_verified,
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
    student_id_verified = public.profiles.student_id_verified
      or (excluded.student_id_verified and coalesce(public.profiles.student_id, excluded.student_id) is not null),
    faculty = coalesce(excluded.faculty, public.profiles.faculty),
    major = coalesce(excluded.major, public.profiles.major),
    class_name = coalesce(excluded.class_name, public.profiles.class_name),
    phone_number = coalesce(excluded.phone_number, public.profiles.phone_number);

  insert into public.user_roles(user_id, role)
  values (new.id, v_role)
  on conflict (user_id, role) do nothing;

  return new;
end;
$$;

revoke execute on function public.handle_new_user() from public, anon, authenticated;

-- 4. Auto-verify pre-entered student_id when .edu.vn email becomes confirmed
create or replace function public.handle_auth_user_email_confirmed()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if old.email_confirmed_at is null
     and new.email_confirmed_at is not null
     and public.is_edu_vn_email(new.email) then
    update public.profiles
    set student_id_verified = true,
        updated_at = now()
    where id = new.id
      and not student_id_verified
      and student_id is not null
      and btrim(student_id) ~ '^[0-9]{8,12}$';
  end if;
  return new;
end;
$$;

drop trigger if exists on_auth_user_email_confirmed on auth.users;
create trigger on_auth_user_email_confirmed
  after update of email_confirmed_at on auth.users
  for each row
  execute function public.handle_auth_user_email_confirmed();

revoke execute on function public.handle_auth_user_email_confirmed() from public, anon, authenticated;

-- 5. Instant self-service MSSV activation once .edu.vn email is verified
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
  v_existing_sid text;
  v_req_id uuid;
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

  select p.student_id_verified, p.student_id
  into v_is_verified, v_existing_sid
  from public.profiles p
  where p.id = v_uid;

  if v_is_verified and nullif(btrim(v_existing_sid), '') is not null then
    raise exception 'STUDENT_ALREADY_VERIFIED' using errcode = '42501';
  end if;

  if exists (
    select 1
    from public.profiles p
    where p.id <> v_uid
      and p.student_id is not null
      and upper(btrim(p.student_id)) = upper(v_student_id)
  ) then
    raise exception 'STUDENT_ID_ALREADY_TAKEN' using errcode = '23505';
  end if;

  update public.profiles
  set student_id = v_student_id,
      student_id_verified = true,
      updated_at = now()
  where id = v_uid;

  update public.student_verification_requests
  set student_id = v_student_id,
      status = 'APPROVED',
      reviewed_at = now(),
      rejection_reason = null
  where user_id = v_uid
    and status = 'PENDING'
  returning id into v_req_id;

  if v_req_id is null then
    insert into public.student_verification_requests(user_id, student_id, status, reviewed_at)
    values (v_uid, v_student_id, 'APPROVED', now())
    returning id into v_req_id;
  end if;

  return jsonb_build_object('request_id', v_req_id, 'status', 'APPROVED');
end;
$$;

revoke execute on function public.submit_student_verification_request(text) from public, anon;
grant execute on function public.submit_student_verification_request(text) to authenticated;
