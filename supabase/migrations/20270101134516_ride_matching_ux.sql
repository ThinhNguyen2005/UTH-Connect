-- Serialize posting and pairing per student, including weekly posts and invited riders.
begin;

create function private.ride_busy(person uuid, same_vehicle uuid default null)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from private.ride_pairs p
        where p.status = 'CONFIRMED' and (
            p.rider = person or
            (p.driver = person and (same_vehicle is null or p.car is distinct from same_vehicle))
        )
    );
$$;

create function private.guard_ride_creation()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    perform 1 from public.profiles where id = new.author_id for no key update;
    if private.ride_busy(new.author_id) then
        raise exception 'RIDE_ALREADY_MATCHED';
    end if;
    return new;
end;
$$;

create trigger guard_ride_creation before insert on public.ride_posts
for each row execute function private.guard_ride_creation();

create function private.guard_ride_connection()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
    driver_id uuid;
    rider_id uuid;
    vehicle_id uuid;
begin
    if new.status not in ('PENDING', 'CONFIRMED') then
        new.chat_closes_at := now();
        return new;
    end if;
    select case when p.role = 'DRIVER' then p.author_id else new.requester_id end,
           case when p.role = 'DRIVER' then new.requester_id else p.author_id end,
           case when p.role = 'DRIVER' then p.id else new.requester_post_id end
    into driver_id, rider_id, vehicle_id
    from public.ride_posts p where p.id = new.target_post_id;

    -- One journey, potentially several confirmed seats on the very same car.
    perform 1 from public.profiles where id in (driver_id, rider_id) order by id for no key update;
    if private.ride_busy(rider_id) or private.ride_busy(driver_id, vehicle_id) then
        raise exception 'RIDE_ALREADY_MATCHED';
    end if;
    return new;
end;
$$;

create trigger guard_ride_connection before insert or update of status on public.ride_matches
for each row execute function private.guard_ride_connection();

-- Covers both the chat RPC and the legacy optional intro on a request.
create function private.guard_ride_message()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    perform 1 from public.ride_matches where id = new.match_id and status = 'CONFIRMED'
        and (chat_closes_at is null or chat_closes_at > now()) for update;
    if not found then raise exception 'RIDE_CHAT_CLOSED'; end if;
    return new;
end;
$$;

create trigger guard_ride_message before insert on public.ride_messages
for each row execute function private.guard_ride_message();

revoke all on function private.ride_busy(uuid,uuid), private.guard_ride_creation(),
    private.guard_ride_connection(), private.guard_ride_message() from public, anon, authenticated;

-- Keep the public RPC contracts. Reject backtracking before limiting results.
create or replace function public.find_ride_candidates(p_post_id uuid)
returns table(
    post_id uuid,
    author_id uuid,
    display_name text,
    avatar_url text,
    student_verified boolean,
    role public.ride_role,
    public_lat double precision,
    public_lng double precision,
    area_label text,
    departure_at timestamptz,
    seats_left smallint,
    cost public.ride_cost,
    vehicle public.ride_vehicle,
    has_spare_helmet boolean,
    gender_preference text,
    note text,
    cross_track_m integer,
    time_gap_min integer
)
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_uid uuid;
    v_my public.ride_posts%rowtype;
    v_my_lat double precision;
    v_my_lng double precision;
    v_campus_lat double precision;
    v_campus_lng double precision;
    v_now timestamptz := now();
begin
    v_uid := private.require_verified_student();

    select * into v_my
    from public.ride_posts
    where id = p_post_id;

    if not found or v_my.author_id <> v_uid then
        raise exception 'RIDE_MATCH_FORBIDDEN' using errcode = 'P0001';
    end if;
    if v_my.status <> 'OPEN' or v_my.expires_at <= v_now then
        raise exception 'RIDE_POST_NOT_OPEN' using errcode = 'P0001';
    end if;

    select pd.exact_lat, pd.exact_lng
    into v_my_lat, v_my_lng
    from public.ride_post_private_details pd
    where pd.post_id = p_post_id;

    if v_my.direction = 'TO_CAMPUS' then
        select c.lat, c.lng into v_campus_lat, v_campus_lng
        from private.ride_campus_coords(v_my.destination_campus) c;
    elsif v_my.direction = 'FROM_CAMPUS' then
        select c.lat, c.lng into v_campus_lat, v_campus_lng
        from private.ride_campus_coords(v_my.origin_campus) c;
    end if;

    return query
    with scored as (
        select
            c.id as post_id,
            c.author_id,
            p.display_name,
            p.avatar_url,
            p.student_id_verified as student_verified,
            c.role,
            c.public_lat,
            c.public_lng,
            c.area_label,
            c.departure_at,
            (c.seats_total - c.seats_filled)::smallint as seats_left,
            c.cost,
            c.vehicle,
            c.has_spare_helmet,
            c.gender_preference,
            c.note,
            case
                when v_my.direction = 'CAMPUS_TO_CAMPUS' then 0.0::double precision
                else ct.cross_m
            end as cross_m,
            case
                when v_my.direction = 'CAMPUS_TO_CAMPUS' then 0.0::double precision
                else ct.t
            end as seg_t,
            abs(extract(epoch from (c.departure_at - v_my.departure_at))) / 60.0 as gap_min
        from public.ride_posts c
        join public.ride_post_private_details cpd on cpd.post_id = c.id
        join public.profiles p on p.id = c.author_id
        left join lateral (
            select r.cross_m, r.t
            from private.ride_cross_track(
                case
                    when v_my.direction = 'TO_CAMPUS' and v_my.role = 'DRIVER' then v_my_lat
                    when v_my.direction = 'TO_CAMPUS' then cpd.exact_lat
                    else v_campus_lat
                end,
                case
                    when v_my.direction = 'TO_CAMPUS' and v_my.role = 'DRIVER' then v_my_lng
                    when v_my.direction = 'TO_CAMPUS' then cpd.exact_lng
                    else v_campus_lng
                end,
                case
                    when v_my.direction = 'TO_CAMPUS' then v_campus_lat
                    when v_my.role = 'DRIVER' then v_my_lat
                    else cpd.exact_lat
                end,
                case
                    when v_my.direction = 'TO_CAMPUS' then v_campus_lng
                    when v_my.role = 'DRIVER' then v_my_lng
                    else cpd.exact_lng
                end,
                case when v_my.role = 'DRIVER' then cpd.exact_lat else v_my_lat end,
                case when v_my.role = 'DRIVER' then cpd.exact_lng else v_my_lng end
            ) r
            where v_my.direction <> 'CAMPUS_TO_CAMPUS'
        ) ct on true
        where c.status = 'OPEN'
          and c.expires_at > v_now
          and c.seats_filled < c.seats_total
          and c.author_id <> v_uid
          and not private.ride_busy(c.author_id, case when c.role = 'DRIVER' then c.id end)
          and c.role <> v_my.role
          and c.direction = v_my.direction
          and c.origin_campus is not distinct from v_my.origin_campus
          and c.destination_campus is not distinct from v_my.destination_campus
          and not private.is_ride_blocked(v_uid, c.author_id)
          and private.gender_compatible(v_my.author_gender, v_my.gender_preference, c.author_gender, c.gender_preference)
          and abs(extract(epoch from (c.departure_at - v_my.departure_at))) <= 45 * 60
          and (
              v_my.direction = 'CAMPUS_TO_CAMPUS'
              or (
                  v_my.role = 'DRIVER'
                  and cpd.exact_lat between least(v_my_lat, v_campus_lat) - 0.03 and greatest(v_my_lat, v_campus_lat) + 0.03
                  and cpd.exact_lng between least(v_my_lng, v_campus_lng) - 0.03 and greatest(v_my_lng, v_campus_lng) + 0.03
              )
              or (
                  v_my.role = 'PASSENGER'
                  and v_my_lat between least(cpd.exact_lat, v_campus_lat) - 0.03 and greatest(cpd.exact_lat, v_campus_lat) + 0.03
                  and v_my_lng between least(cpd.exact_lng, v_campus_lng) - 0.03 and greatest(cpd.exact_lng, v_campus_lng) + 0.03
              )
          )
    )
    select
        s.post_id,
        s.author_id,
        s.display_name,
        s.avatar_url,
        s.student_verified,
        s.role,
        s.public_lat,
        s.public_lng,
        s.area_label,
        s.departure_at,
        s.seats_left,
        s.cost,
        s.vehicle,
        s.has_spare_helmet,
        s.gender_preference,
        s.note,
        round(s.cross_m)::integer as cross_track_m,
        round(s.gap_min)::integer as time_gap_min
    from scored s
    where s.cross_m <= 1500
      and s.seg_t between 0.0 and 1.0
    order by case when v_my.role = 'DRIVER' then
        power((s.public_lat - v_my.public_lat), 2)
        + power((s.public_lng - v_my.public_lng) * cos(radians(v_my.public_lat)), 2)
    end, (s.cross_m + 30.0 * s.gap_min) asc, s.departure_at asc, s.post_id asc
    limit 12;
end;
$$;

create or replace function public.browse_ride_posts(
    p_direction public.ride_direction,
    p_campus text,
    p_role public.ride_role default null
)
returns table(
    post_id uuid,
    author_id uuid,
    display_name text,
    avatar_url text,
    student_verified boolean,
    role public.ride_role,
    public_lat double precision,
    public_lng double precision,
    area_label text,
    departure_at timestamptz,
    seats_left smallint,
    cost public.ride_cost,
    vehicle public.ride_vehicle,
    has_spare_helmet boolean,
    gender_preference text,
    note text,
    cross_track_m integer,
    time_gap_min integer
)
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_now timestamptz := now();
begin
    if v_uid is null then
        raise exception 'AUTH_REQUIRED' using errcode = '42501';
    end if;

    return query
    select
        rp.id as post_id,
        rp.author_id,
        p.display_name,
        p.avatar_url,
        p.student_id_verified as student_verified,
        rp.role,
        rp.public_lat,
        rp.public_lng,
        rp.area_label,
        rp.departure_at,
        (rp.seats_total - rp.seats_filled)::smallint as seats_left,
        rp.cost,
        rp.vehicle,
        rp.has_spare_helmet,
        rp.gender_preference,
        rp.note,
        null::integer as cross_track_m,
        null::integer as time_gap_min
    from public.ride_posts rp
    join public.profiles p on p.id = rp.author_id
    where rp.status = 'OPEN'
      and rp.expires_at > v_now
      and rp.seats_filled < rp.seats_total
      and rp.direction = p_direction
      and (rp.origin_campus = p_campus or rp.destination_campus = p_campus)
      and (p_role is null or rp.role = p_role)
      and rp.author_id <> v_uid
      and not private.ride_busy(rp.author_id, case when rp.role = 'DRIVER' then rp.id end)
      and not private.is_ride_blocked(v_uid, rp.author_id)
    order by rp.departure_at asc, rp.created_at desc
    limit 50;
end;
$$;

-- Cars with unused seats are still OPEN. Close the post only after the final rider finishes.
create or replace function private.finish_leg(l private.ride_legs, outcome text) returns void
language plpgsql set search_path = '' as $$
declare
    pair public.ride_matches;
begin
    update private.ride_legs set ended = now(), phase = outcome where id = l.id and ended is null;
    if not found then return; end if;
    update public.ride_matches set status = 'COMPLETED', completed_at = now(), chat_closes_at = now(),
        updated_at = now() where id = l.id and status = 'CONFIRMED' returning * into pair;
    if not found then return; end if;

    perform 1 from public.ride_posts where id in (pair.target_post_id, pair.requester_post_id)
        order by id for update;
    with closed as (
        update public.ride_posts p set status = 'COMPLETED', updated_at = now()
        where p.id in (pair.target_post_id, pair.requester_post_id) and p.status in ('OPEN','MATCHED')
          and not exists (
              select from public.ride_matches active where active.status = 'CONFIRMED'
                  and p.id in (active.target_post_id, active.requester_post_id)
          )
        returning p.id
    )
    update public.ride_matches m set status = 'REJECTED', updated_at = now()
        where m.status = 'PENDING' and exists (
            select from closed where closed.id in (m.target_post_id, m.requester_post_id)
        );
    perform private.notify_ride_event(l.driver,l.id,'Kết thúc lượt đi','Xem lại trạng thái chuyến.');
    perform private.notify_ride_event(l.rider,l.id,'Kết thúc lượt đi','Xem lại trạng thái chuyến.');
end $$;

commit;
