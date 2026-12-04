-- Hạn đăng ký riêng cho sự kiện. null = giữ hành vi cũ (đăng ký đến khi sự kiện bắt đầu).
-- Thay các overload cũ để tránh PostgREST nhập nhằng khi gọi bằng named args.

drop function if exists public.create_event(text,text,text,text,timestamptz,timestamptz,integer);
drop function if exists public.create_event(text,text,text,text,timestamptz,timestamptz,integer,text);
drop function if exists public.edit_event(uuid,text,text,text,text,timestamptz,timestamptz,integer);
drop function if exists public.edit_event(uuid,text,text,text,text,timestamptz,timestamptz,integer,text);

create or replace function public.create_event(
  p_title text, p_description text, p_location text, p_campus text,
  p_start_at timestamptz, p_end_at timestamptz, p_max_participants integer,
  p_banner_url text default null,
  p_registration_deadline timestamptz default null
) returns uuid language plpgsql security definer set search_path = '' as $$
declare
  v_actor uuid := (select auth.uid());
  v_id uuid;
  v_name text;
  v_banner text := nullif(btrim(coalesce(p_banner_url, '')), '');
begin
  if v_actor is null or not public.is_organizer() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;
  if length(btrim(coalesce(p_title, ''))) < 3
    or length(p_title) > 180
    or length(btrim(coalesce(p_location, ''))) = 0
    or length(btrim(coalesce(p_campus, ''))) = 0
    or p_start_at is null or p_end_at is null
    or p_start_at <= now() or p_end_at <= p_start_at
    or p_max_participants is null or p_max_participants < 0
    or (p_registration_deadline is not null and p_registration_deadline >= p_start_at) then
    raise exception 'INVALID_EVENT' using errcode = '22023';
  end if;
  if v_banner is not null and (length(v_banner) > 2048 or v_banner !~ '^https://') then
    raise exception 'INVALID_EVENT' using errcode = '22023';
  end if;
  select display_name into v_name from public.profiles where id = v_actor;
  insert into public.events(
    title,description,banner_url,location,campus,start_at,end_at,registration_deadline,max_participants,
    organizer_id,organizer_name,status
  ) values (
    btrim(p_title),coalesce(p_description,''),v_banner,btrim(p_location),btrim(p_campus),
    p_start_at,p_end_at,p_registration_deadline,p_max_participants,v_actor,v_name,'DRAFT'
  ) returning id into v_id;
  return v_id;
end;
$$;

create or replace function public.edit_event(
  p_event_id uuid, p_title text, p_description text, p_location text,
  p_campus text, p_start_at timestamptz, p_end_at timestamptz,
  p_max_participants integer, p_banner_url text default null,
  p_registration_deadline timestamptz default null
) returns void language plpgsql security definer set search_path = '' as $$
declare
  v_actor uuid := (select auth.uid());
  v_event public.events%rowtype;
  v_banner text := nullif(btrim(coalesce(p_banner_url, '')), '');
begin
  if v_actor is null or not public.is_organizer() then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;
  select * into v_event from public.events where id = p_event_id for update;
  if not found then raise exception 'EVENT_NOT_FOUND'; end if;
  if not public.is_admin() and v_event.organizer_id is distinct from v_actor then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;
  if v_event.status in ('COMPLETED','CANCELLED') then
    raise exception 'EVENT_LOCKED';
  end if;
  if length(btrim(coalesce(p_title, ''))) < 3
    or length(p_title) > 180
    or length(btrim(coalesce(p_location, ''))) = 0
    or length(btrim(coalesce(p_campus, ''))) = 0
    or p_start_at is null or p_end_at is null
    or p_end_at <= p_start_at
    or p_max_participants is null or p_max_participants < 0
    or (p_max_participants > 0 and p_max_participants < v_event.current_registered)
    or (p_registration_deadline is not null and p_registration_deadline >= p_start_at) then
    raise exception 'INVALID_EVENT' using errcode = '22023';
  end if;
  if v_banner is not null and (length(v_banner) > 2048 or v_banner !~ '^https://') then
    raise exception 'INVALID_EVENT' using errcode = '22023';
  end if;
  update public.events set title = btrim(p_title),
    description = coalesce(p_description,''), location = btrim(p_location),
    campus = btrim(p_campus), start_at = p_start_at, end_at = p_end_at,
    registration_deadline = p_registration_deadline,
    max_participants = p_max_participants,
    banner_url = coalesce(v_banner, v_event.banner_url)
  where id = p_event_id;
end;
$$;

revoke all on function public.create_event(text,text,text,text,timestamptz,timestamptz,integer,text,timestamptz),
  public.edit_event(uuid,text,text,text,text,timestamptz,timestamptz,integer,text,timestamptz)
  from public, anon, authenticated;
grant execute on function public.create_event(text,text,text,text,timestamptz,timestamptz,integer,text,timestamptz),
  public.edit_event(uuid,text,text,text,text,timestamptz,timestamptz,integer,text,timestamptz)
  to authenticated;
